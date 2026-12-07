package com.mimo.ai;

import com.mimo.ai.dto.AiChatRequest;
import com.mimo.mapper.AiUsageMapper;
import com.mimo.ai.dto.AiChatResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 无 Key / 上游失败时的降级契约：
 * 1) 不能把错误说明当成模型输出返回（否则前端会把"服务未配置"写进任务描述）；
 * 2) 失败的调用不计入当日用量；
 * 3) 流式对话把说明作为最后一个 chunk 推给前端，而不是静默断开。
 */
@ExtendWith(MockitoExtension.class)
class AiServiceTest {

    @Mock
    private AiProvider aiProvider;

    /** 每日用量现在记在库里（V31），所以这里换成 mapper 的桩 */
    @Mock
    private AiUsageMapper aiUsageMapper;

    private AiService aiService;

    private static AiChatRequest req() {
        return AiChatRequest.builder().systemMessage("sys").userMessage("hi").build();
    }

    @BeforeEach
    void setUp() {
        aiService = new AiService(aiProvider, aiUsageMapper);
        ReflectionTestUtils.setField(aiService, "dailyLimitPerUser", 100);
        // 默认"还有额度"（v2.22.19）：几乎每个用例都只是顺路走一遍配额，
        // 只有专门测配额的用例才覆盖这一条；lenient 是因为不涉及配额的用例用不上它
        lenient().when(aiUsageMapper.reserveOne(anyLong(), anyInt())).thenReturn(1);
    }

    @Test
    void chatWithQuotaFlagsErrorAndDoesNotConsumeQuotaWhenProviderUnavailable() {
        when(aiProvider.isConfigured()).thenReturn(false);

        AiChatResponse response = aiService.chatWithQuota(1L, req());

        assertThat(response.hasError()).isTrue();
        assertThat(response.getContent()).isEqualTo(AiService.MSG_NOT_CONFIGURED);
        // 失败的调用不扣配额：占都不占
        assertThat(aiService.getRemainingQuota(1L)).isEqualTo(100);
        verify(aiUsageMapper, never()).reserveOne(anyLong(), anyInt());
    }

    @Test
    void chatWithQuotaFlagsErrorWhenProviderFailsMidCall() {
        when(aiProvider.isConfigured()).thenReturn(true);
        when(aiUsageMapper.reserveOne(4L, 100)).thenReturn(1);
        when(aiProvider.chat(anyString(), anyString(), anyDouble(), anyInt()))
                .thenThrow(new AiUnavailableException("AI 服务暂时不可用，请稍后重试"));

        AiChatResponse response = aiService.chatWithQuota(4L, req());

        assertThat(response.hasError()).isTrue();
        assertThat(response.getContent()).contains("不可用");
        assertThat(aiService.getRemainingQuota(4L)).isEqualTo(100);
        // v2.22.19：先占后退——占到了但调用失败，必须把这一次还回去
        verify(aiUsageMapper, times(1)).releaseOne(4L);
    }

    @Test
    void chatWithQuotaConsumesQuotaOnlyOnSuccess() {
        when(aiProvider.isConfigured()).thenReturn(true);
        when(aiProvider.chat(anyString(), anyString(), anyDouble(), anyInt())).thenReturn("润色后的描述");
        when(aiUsageMapper.reserveOne(2L, 100)).thenReturn(1);

        AiChatResponse response = aiService.chatWithQuota(2L, req());

        assertThat(response.hasError()).isFalse();
        assertThat(response.getContent()).isEqualTo("润色后的描述");
        // 用量写库：恰好占一次额度，且不用还
        verify(aiUsageMapper, times(1)).reserveOne(2L, 100);
        verify(aiUsageMapper, never()).releaseOne(anyLong());
    }

    /**
     * 限额只有一份账（v2.22.15）。
     *
     * 为什么这条要单独钉：以前用量记在 `AiService` 的 `ConcurrentHashMap` 里，
     * 两台实例各算一份 —— 用户实际能用 2 倍额度，界面上「剩余次数」还随"问到哪个实例"变。
     * 现在两个 AiService（= 两个进程）读的是同一个 mapper，看到的一定是同一个数。
     */
    @Test
    void quotaIsSharedBetweenInstances() {
        when(aiUsageMapper.usedToday(7L)).thenReturn(42);

        AiService instanceB = new AiService(aiProvider, aiUsageMapper);
        // 两个进程读同一份配置（限额），只是各自跑在自己的 JVM 里
        ReflectionTestUtils.setField(instanceB, "dailyLimitPerUser", 100);

        assertThat(aiService.getRemainingQuota(7L)).isEqualTo(58);
        assertThat(instanceB.getRemainingQuota(7L)).isEqualTo(58);
    }

    @Test
    void quotaExhaustedRefusesWithoutRecordingAnotherUse() {
        when(aiProvider.isConfigured()).thenReturn(true);
        // reserveOne 返回 0 = 这一条 INSERT..ON DUPLICATE 没占到（已经到上限）
        when(aiUsageMapper.reserveOne(8L, 100)).thenReturn(0);

        AiChatResponse response = aiService.chatWithQuota(8L, req());

        assertThat(response.hasError()).isTrue();
        assertThat(response.getContent()).contains("已达上限");
        // 没占到就一次模型调用都不该发生，也不该反过来再退一次
        verify(aiProvider, never()).chat(anyString(), anyString(), anyDouble(), anyInt());
        verify(aiUsageMapper, never()).releaseOne(anyLong());
    }

    /**
     * 硬上限靠"一条语句"而不是"先查后写"（v2.22.19）。
     *
     * <p>这条用例盯的是**形状**：放行路径上只能有一次 {@code reserveOne}，不能再出现
     * 「先 usedToday 再 addOne」那种两趟写法——那正是并发下超额的原因。
     */
    @Test
    void chatWithQuotaReservesAtomicallyInsteadOfReadThenWrite() {
        when(aiProvider.isConfigured()).thenReturn(true);
        when(aiProvider.chat(anyString(), anyString(), anyDouble(), anyInt())).thenReturn("ok");
        when(aiUsageMapper.reserveOne(9L, 100)).thenReturn(2); // 2 = 更新且真的 +1 了

        AiChatResponse response = aiService.chatWithQuota(9L, req());

        assertThat(response.hasError()).isFalse();
        verify(aiUsageMapper).reserveOne(9L, 100);
        verify(aiUsageMapper, never()).usedToday(anyLong()); // 不再先读一遍
    }

    @Test
    void chatJsonThrowsFriendlyErrorAndKeepsRawTextOutOfMessage() {
        when(aiProvider.chat(anyString(), anyString(), anyDouble(), anyInt()))
                .thenReturn("AI 服务未配置，请设置环境变量 DEEPSEEK_API_KEY");

        assertThatThrownBy(() -> aiService.chatJson(req(), Object.class))
                .isInstanceOf(AiUnavailableException.class)
                // 面向用户的消息不含上游原文
                .hasMessageNotContaining("DEEPSEEK_API_KEY")
                .hasMessageContaining("无法解析");
    }

    @Test
    void chatStreamWithQuotaPushesMessageWhenProviderUnavailable() {
        when(aiProvider.isConfigured()).thenReturn(false);

        List<String> chunks = new ArrayList<>();
        boolean ok = aiService.chatStreamWithQuota(3L, req(), (text, done) -> {
            chunks.add(text + "|" + done);
            return !done;
        });

        assertThat(ok).isFalse();
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0)).isEqualTo(AiService.MSG_NOT_CONFIGURED + "|true");
        assertThat(aiService.getRemainingQuota(3L)).isEqualTo(100);
    }

    @Test
    void isConfiguredDelegatesToProvider() {
        when(aiProvider.isConfigured()).thenReturn(false);
        assertThat(aiService.isConfigured()).isFalse();
    }

    @Test
    void deepSeekProviderReportsUnconfiguredAndRefusesToAnswer() {
        DeepSeekProvider provider = new DeepSeekProvider("", "https://example.invalid", "deepseek-chat");

        assertThat(provider.isConfigured()).isFalse();
        assertThat(provider.getModel()).isEqualTo("deepseek-chat");
        assertThatThrownBy(() -> provider.chat("sys", "hi"))
                .isInstanceOf(AiUnavailableException.class)
                .hasMessage(DeepSeekProvider.MSG_NOT_CONFIGURED);
    }

    // ==================== 采样参数与可追溯信息（计划书 §七：AI 输出不可复现） ====================

    @Test
    void chatShouldForwardSamplingParametersToProvider() {
        when(aiProvider.isConfigured()).thenReturn(true);
        when(aiProvider.getModel()).thenReturn("deepseek-chat");
        when(aiProvider.chat(anyString(), anyString(), anyDouble(), anyInt())).thenReturn("估算完成");

        AiChatRequest request = AiChatRequest.builder()
                .systemMessage("sys")
                .userMessage("hi")
                .temperature(0.2)
                .maxTokens(512)
                .promptRef("STORY_POINTS@v1")
                .build();

        AiChatResponse response = aiService.chatWithQuota(5L, request);

        // 温度/maxTokens 必须真的下发到 Provider —— 改造前这两个字段被整段丢弃，每次都按 0.7 采样
        verify(aiProvider).chat("sys", "hi", 0.2, 512);
        // 响应里带上可追溯信息
        assertThat(response.getModel()).isEqualTo("deepseek-chat");
        assertThat(response.getTemperature()).isEqualTo(0.2);
        assertThat(response.getPromptRef()).isEqualTo("STORY_POINTS@v1");
        assertThat(response.hasError()).isFalse();
    }

    @Test
    void chatShouldFallBackToDefaultsAndMarkInlinePrompt() {
        when(aiProvider.isConfigured()).thenReturn(true);
        when(aiProvider.chat(anyString(), anyString(), anyDouble(), anyInt())).thenReturn("ok");

        AiChatResponse response = aiService.chatWithQuota(6L, req());

        // 调用方没指定采样参数 → 用 Provider 接口上的默认值（保持改造前行为）
        verify(aiProvider).chat("sys", "hi",
                AiProvider.DEFAULT_TEMPERATURE, AiProvider.DEFAULT_MAX_TOKENS);
        // 没走 PromptRegistry 的调用标成 INLINE@v0，复盘时能区分开
        assertThat(response.getPromptRef()).isEqualTo("INLINE@v0");
        assertThat(response.getTemperature()).isEqualTo(AiProvider.DEFAULT_TEMPERATURE);
    }

    @Test
    void chatJsonShouldAlsoCarryPromptProvenance() {
        when(aiProvider.getModel()).thenReturn("deepseek-chat");
        when(aiProvider.chat(anyString(), anyString(), anyDouble(), anyInt())).thenReturn("{\"ok\":true}");

        AiChatRequest request = AiChatRequest.builder()
                .systemMessage("sys").userMessage("hi")
                .temperature(0.3).maxTokens(2048).promptRef("ISSUE_DRAFT@v1")
                .build();

        java.util.Map<?, ?> parsed = aiService.chatJson(request, java.util.Map.class);

        assertThat(parsed.get("ok")).isEqualTo(true);
        // JSON 分支同样下发了 0.3 而不是默认 0.7
        verify(aiProvider).chat("sys", "hi", 0.3, 2048);
    }
}
