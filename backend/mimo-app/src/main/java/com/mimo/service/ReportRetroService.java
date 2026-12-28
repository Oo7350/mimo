package com.mimo.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mimo.ai.AiService;
import com.mimo.ai.dto.AiChatRequest;
import com.mimo.ai.prompt.PromptRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
public class ReportRetroService {
    private final AiService ai;
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    public record Topic(String code, String label, List<Long> issueIds, String question) {}
    public record Retro(String mode, String message, String model, String promptRef, List<Topic> topics) {}

    private enum Group {
        REOPENED("期间完成后期末未完成", "重开后需要补充哪些验收条件？"),
        BUG("期末未完成的缺陷", "哪些缺陷需要优先安排回归验证？"),
        NO_REVIEW("期间完成时无验收通过记录", "哪些工作项需要补充验收依据？"),
        ACTIVE("期末仍在进行", "团队能帮忙解除哪些交付障碍？"),
        ACCEPTED("期间完成前有验收通过记录", "哪些验收做法值得在下次迭代复用？"),
        TODO("期末待办", "哪些任务需要先明确下一步？"),
        DONE("期末已完成", "哪些交付经验值得保留？");

        final String label;
        final String question;
        Group(String label, String question) {
            this.label = label;
            this.question = question;
        }
    }

    private Map<Group, List<Long>> groupSources(JsonNode rows) {
        Map<Group, List<Long>> sources = new EnumMap<>(Group.class);
        if (rows != null && rows.isArray()) for (JsonNode row : rows) {
            if (!row.path("id").isIntegralNumber()) continue;
            String status = row.path("status").asText();
            boolean done = "DONE".equals(status);
            var groups = EnumSet.noneOf(Group.class);
            if (row.hasNonNull("completedAt")) {
                if (!done) groups.add(Group.REOPENED);
                groups.add(row.hasNonNull("approvedRound") ? Group.ACCEPTED : Group.NO_REVIEW);
            }
            if (!done && "BUG".equals(row.path("type").asText())) groups.add(Group.BUG);
            if ("IN_PROGRESS".equals(status)) groups.add(Group.ACTIVE);
            if ("TODO".equals(status)) groups.add(Group.TODO);
            if (done) groups.add(Group.DONE);
            for (Group g : groups) sources.computeIfAbsent(g, k -> new ArrayList<>()).add(row.get("id").asLong());
        }
        return sources;
    }

    Map<String, Topic> topics(JsonNode rows) {
        Map<String, Topic> topics = new LinkedHashMap<>();
        groupSources(rows).forEach((g, ids) -> topics.put(g.name(), new Topic(g.name(), g.label, ids, g.question)));
        return topics;
    }

    public Retro generate(JsonNode rows, Long userId) {
        Map<Group, List<Long>> sources = groupSources(rows);
        if (sources.isEmpty()) return new Retro("EMPTY", "没有可核对的报告快照", null, null, List.of());

        // 不发送报告正文、标题、编号、用户信息或其他自由文本。
        var stats = JSON.createArrayNode();
        sources.forEach((g, ids) -> stats.addObject().put("code", g.name()).put("label", g.label).put("count", ids.size()));
        var prompt = PromptRegistry.REPORT_RETRO;
        var response = ai.chatWithQuota(userId, AiChatRequest.builder()
                .systemMessage(prompt.getSystemMessage()).userMessage(stats.toString())
                .temperature(prompt.getTemperature()).maxTokens(prompt.getMaxTokens()).promptRef(prompt.ref()).build());
        if (response.hasError()) return fallback(sources, response.getContent());
        List<Topic> topics = parse(response.getContent(), sources);
        if (topics.isEmpty()) return fallback(sources, "模型返回的议题未通过格式或来源校验");
        return new Retro("AI", null, response.getModel(), prompt.ref(), topics);
    }

    private List<Topic> parse(String content, Map<Group, List<Long>> sources) {
        if (content == null || content.length() > 4096) return List.of();
        try {
            JsonNode result = JSON.readTree(content);
            if (!result.isArray() || result.isEmpty() || result.size() > 3) return List.of();
            var topics = new ArrayList<Topic>();
            var used = EnumSet.noneOf(Group.class);
            for (JsonNode item : result) {
                Group g = Group.valueOf(item.path("code").asText());
                String question = item.path("question").asText("").strip();
                if (!sources.containsKey(g) || !used.add(g) || item.size() != 2
                        || !question.matches("[一-鿿，、；“”《》（） ]{4,59}？")) return List.of();
                topics.add(new Topic(g.name(), g.label, sources.get(g), question));
            }
            return topics;
        } catch (JsonProcessingException | IllegalArgumentException invalid) {
            return List.of();
        }
    }

    private Retro fallback(Map<Group, List<Long>> sources, String reason) {
        var topics = sources.keySet().stream().limit(3)
                .map(g -> new Topic(g.name(), g.label, sources.get(g), g.question)).toList();
        return new Retro("RULES", reason, null, null, topics);
    }
}
