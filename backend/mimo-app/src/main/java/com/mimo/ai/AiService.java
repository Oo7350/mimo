package com.mimo.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mimo.ai.dto.AiChatRequest;
import com.mimo.ai.dto.AiChatResponse;
import com.mimo.mapper.AiUsageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * AI 服务层 - 统一入口
 * 负责: Provider路由 / 用量统计 / 缓存 / 配置管理
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiService {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** 未配置模型 Key 时给用户的说明（与具体 Provider 无关，但点明该配哪个环境变量） */
    public static final String MSG_NOT_CONFIGURED = "AI 服务未配置，请联系管理员配置模型密钥（DEEPSEEK_API_KEY）";

    private final AiProvider aiProvider;

    /**
     * 每日用量存在**库里**而不是进程里（v2.22.15）。
     *
     * <p>原来这里是 `ConcurrentHashMap<Long, Integer>`：单进程时够用，一部署两个实例就各算一份——
     * 用户实际能用 2 倍额度，`/api/ai/usage` 给出的「剩余次数」还会随"问到哪个实例"变，
     * 重启更是直接清零。限额这种东西必须只有一份账。
     */
    private final AiUsageMapper aiUsageMapper;

    @Value("${ai.daily-limit-per-user:100}")
    private int dailyLimitPerUser;

    /**
     * 普通对话
     *
     * <p>每次调用都会把 **模型 / 提示词版本 / 温度 / maxTokens** 记进日志与响应体：
     * 同一句需求两次结果不同时，至少能回答"参数一不一样"。
     * 采样参数以前在这里被整段丢弃（Provider 内部硬编码 0.7/1024），
     * 现在原样下发，见 {@link AiProvider#chat(String, String, double, int)}。
     *
     * @throws AiUnavailableException 未配置或调用失败
     */
    public AiChatResponse chat(AiChatRequest request) {
        String sys = request.getSystemMessage() != null ? request.getSystemMessage() : "你是一个有用的助手。";
        double temperature = request.getTemperature() != null
                ? request.getTemperature() : AiProvider.DEFAULT_TEMPERATURE;
        int maxTokens = request.getMaxTokens() != null
                ? request.getMaxTokens() : AiProvider.DEFAULT_MAX_TOKENS;
        String model = aiProvider.getModel() != null ? aiProvider.getModel() : aiProvider.getName();
        // INLINE@v0 = 调用方没走 PromptRegistry（自己拼的 systemMessage），复盘时一眼能看出来
        String promptRef = request.getPromptRef() != null ? request.getPromptRef() : "INLINE@v0";

        log.info("[AI] model={} prompt={} temperature={} maxTokens={} userMessageLength={}",
                model, promptRef, temperature, maxTokens,
                request.getUserMessage() != null ? request.getUserMessage().length() : 0);

        String result = aiProvider.chat(sys, request.getUserMessage(), temperature, maxTokens);
        return AiChatResponse.builder()
                .content(result)
                .model(model)
                .temperature(temperature)
                .promptRef(promptRef)
                .finished(true)
                .error(false)
                .build();
    }

    /**
     * 带用量检查的对话
     * <p>
     * 只有真正拿到模型输出才计一次用量：未配置 / 调用失败返回带 error 标记的响应，不扣配额。
     *
     * @param userId 用户ID (用于限额控制)
     */
    public AiChatResponse chatWithQuota(Long userId, AiChatRequest request) {
        if (!aiProvider.isConfigured()) {
            return AiChatResponse.error(MSG_NOT_CONFIGURED);
        }
        // 先占后退（v2.22.19）：占额度与判断上限是同一条语句，占不到就直接拒
        if (!reserveQuota(userId)) {
            return AiChatResponse.error(overQuotaMessage());
        }
        AiChatResponse response;
        try {
            response = chat(request);
        } catch (AiUnavailableException e) {
            // 调用没成功就把刚占的那一次还回去——"失败不扣配额"是既有承诺，不能因为改了顺序就变
            releaseQuota(userId);
            log.warn("AI 不可用, userId={}: {}", userId, e.getMessage());
            return AiChatResponse.error(e.getMessage());
        }
        return response;
    }

    /**
     * 流式对话 - 返回SSE文本供Controller直接输出
     */
    public void chatStream(AiChatRequest request, AiProvider.StreamCallback callback) {
        String sys = request.getSystemMessage() != null ? request.getSystemMessage() : "你是一个有用的助手。";
        aiProvider.chatStream(sys, request.getUserMessage(), callback);
    }

    /**
     * 带用量检查的流式对话
     */
    public boolean chatStreamWithQuota(Long userId, AiChatRequest request, AiProvider.StreamCallback callback) {
        if (!aiProvider.isConfigured()) {
            callback.onText(MSG_NOT_CONFIGURED, true);
            return false;
        }
        if (!reserveQuota(userId)) {
            callback.onText(overQuotaMessage(), true);
            return false;
        }
        try {
            chatStream(request, callback);
        } catch (AiUnavailableException e) {
            releaseQuota(userId);
            log.warn("AI 流式对话不可用, userId={}: {}", userId, e.getMessage());
            callback.onText(e.getMessage(), true);
            return false;
        }
        return true;
    }

    /**
     * 结构化JSON输出 (自动解析)
     *
     * @throws AiUnavailableException 未配置 / 调用失败 / 模型返回的不是合法 JSON
     */
    public <T> T chatJson(AiChatRequest request, Class<T> type) {
        // 走 chat() 而不是直接打 Provider：JSON 类调用同样要留下 模型/温度/提示词版本 的痕迹
        String result = chat(request).getContent();
        try {
            return JSON.readValue(result, type);
        } catch (Exception e) {
            // 原始内容只进日志，不拼进给用户看的消息里
            log.warn("解析AI JSON响应失败: {} | raw={}", e.getMessage(), abbreviate(result));
            throw new AiUnavailableException("AI 返回的内容无法解析，请重试", e);
        }
    }

    /**
     * 是否已配置可用的 Provider
     */
    public boolean isConfigured() {
        return aiProvider.isConfigured();
    }

    /**
     * 获取当前Provider名称
     */
    public String getProviderName() {
        return aiProvider.getName();
    }

    /**
     * 获取用户剩余用量
     */
    public int getRemainingQuota(Long userId) {
        int used = aiUsageMapper.usedToday(userId);
        return Math.max(0, dailyLimitPerUser - used);
    }

    /**
     * 获取每日限额
     */
    public int getDailyLimitPerUser() {
        return dailyLimitPerUser;
    }

    // --- 内部方法 ---

    private static String abbreviate(String text) {
        if (text == null) return "null";
        return text.length() <= 300 ? text : text.substring(0, 300) + "…";
    }

    /**
     * 占一次额度。占到了 true，今天已经用满返回 false。
     *
     * <p>⚠ 这里**故意**不是"先查再用"：`usedToday() &lt; limit` 之后到 +1 之间是窗口期，
     * 只剩 1 次时 N 个并发能全过（bug-log v2.22.19 有实测数字）。判断和 +1 必须在
     * 同一条 SQL 里，才不会出现"界面上写着还剩 0 次，却还能用"。
     */
    private boolean reserveQuota(Long userId) {
        return aiUsageMapper.reserveOne(userId, dailyLimitPerUser) > 0;
    }

    private void releaseQuota(Long userId) {
        aiUsageMapper.releaseOne(userId);
    }

    private String overQuotaMessage() {
        return "今日 AI 使用次数已达上限 (" + dailyLimitPerUser + "次)";
    }
}
