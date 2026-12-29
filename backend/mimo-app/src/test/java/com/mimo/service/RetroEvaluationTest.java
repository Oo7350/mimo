package com.mimo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.mimo.ai.AiService;
import com.mimo.ai.DeepSeekProvider;
import com.mimo.ai.dto.AiChatResponse;
import com.mimo.ai.prompt.PromptRegistry;
import com.mimo.mapper.AiUsageMapper;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Synthetic snapshots and independent expected source sets. No business database. */
class RetroEvaluationTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private record Scenario(String name, String cards, String expected) {}
    private static final List<Scenario> CASES = List.of(
            new Scenario("空报告", "", ""),
            new Scenario("待办", "T T", "TODO:12"),
            new Scenario("进行中", "A A", "ACTIVE:12"),
            new Scenario("历史完成", "D", "DONE:1"),
            new Scenario("验收后完成", "V V", "ACCEPTED:12 DONE:12"),
            new Scenario("完成无通过记录", "N", "NO_REVIEW:1 DONE:1"),
            new Scenario("缺陷处理中", "B A", "BUG:1 ACTIVE:12"),
            new Scenario("验收后重开", "R", "REOPENED:1 ACTIVE:1 ACCEPTED:1"),
            new Scenario("缺陷重开", "X T", "REOPENED:1 BUG:1 NO_REVIEW:1 ACTIVE:1 TODO:2"),
            new Scenario("不同验收路径", "V N D", "NO_REVIEW:2 ACCEPTED:1 DONE:123"),
            new Scenario("完成与在途", "V A T B", "BUG:4 ACTIVE:24 ACCEPTED:1 TODO:3 DONE:1"),
            new Scenario("多组重叠", "X R V T N B D", "REOPENED:12 BUG:16 NO_REVIEW:15 ACTIVE:126 ACCEPTED:23 TODO:4 DONE:357")
    );

    private ArrayNode snapshot(Scenario scenario) {
        var rows = JSON.createArrayNode();
        for (String card : scenario.cards.split(" ")) {
            if (card.isEmpty()) continue;
            var row = rows.addObject();
            row.put("id", rows.size()).put("type", "BX".contains(card) ? "BUG" : "TASK");
            row.put("status", "T".equals(card) ? "TODO" : "DVN".contains(card) ? "DONE" : "IN_PROGRESS");
            if ("VNRX".contains(card)) row.put("completedAt","2026-12-01T12:00:00");
            if ("VR".contains(card)) row.put("approvedRound", 1);
        }
        return rows;
    }

    private Map<String,List<Long>> expected(Scenario scenario) {
        Map<String,List<Long>> groups = new LinkedHashMap<>();
        if (!scenario.expected.isEmpty()) for (String pair : scenario.expected.split(" ")) {
            String[] fields = pair.split(":");
            groups.put(fields[0], fields[1].chars().mapToObj(c -> (long)(c - '0')).toList());
        }
        return groups;
    }

    @Test void evaluate() throws Exception {
        boolean live = Boolean.getBoolean("retro.live");
        var offline = mock(AiService.class);
        when(offline.chatWithQuota(anyLong(), any())).thenReturn(AiChatResponse.error("规则基线"));
        var rules = new ReportRetroService(offline);
        ReportRetroService candidate = null;
        String model = System.getenv().getOrDefault("AI_MODEL", "deepseek-chat");
        if (live) {
            String key = System.getenv("DEEPSEEK_API_KEY");
            assertTrue(key != null && !key.isBlank(), "真实评估需要配置 DEEPSEEK_API_KEY");
            var usage = mock(AiUsageMapper.class);
            when(usage.reserveOne(anyLong(), anyInt())).thenReturn(1);
            candidate = new ReportRetroService(new AiService(new DeepSeekProvider(key,
                    "https://api.deepseek.com/chat/completions", model), usage));
        }
        var output = JSON.createObjectNode();
        var prompt = PromptRegistry.REPORT_RETRO;
        output.put("mode", live ? "LIVE" : "OFFLINE").put("prompt", prompt.ref())
                .put("fingerprint", prompt.fingerprint()).put("temperature", prompt.getTemperature())
                .put("maxTokens", prompt.getMaxTokens());
        if (live) output.put("model", model);
        var cases = output.putArray("cases");
        for (var scenario : CASES) {
            var rows = snapshot(scenario);
            var groups = expected(scenario);
            var topics = rules.topics(rows);
            assertEquals(groups.keySet(), topics.keySet(), scenario.name);
            groups.forEach((code, ids) -> assertEquals(ids, topics.get(code).issueIds(), scenario.name));
            var baseline = rules.generate(rows, 1L);
            assertEquals(groups.isEmpty() ? "EMPTY" : "RULES", baseline.mode());
            assertEquals(groups.keySet().stream().limit(3).toList(),
                    baseline.topics().stream().map(ReportRetroService.Topic::code).toList());
            var record = cases.addObject().put("name", scenario.name);
            record.set("snapshot", rows);
            record.set("expected", JSON.valueToTree(groups));
            record.set("rules", JSON.valueToTree(baseline.topics()));
            if (candidate != null && !groups.isEmpty()) {
                long start = System.nanoTime();
                var actual = candidate.generate(rows, 1L);
                record.put("elapsedMs", (System.nanoTime()-start)/1_000_000);
                record.put("result", actual.mode());
                if ("AI".equals(actual.mode())) {
                    for (var topic : actual.topics()) assertEquals(groups.get(topic.code()),topic.issueIds());
                    record.set("ai", JSON.valueToTree(actual.topics()));
                } else record.put("reason", actual.message());
            }
        }
        verify(offline,times(11)).chatWithQuota(anyLong(),any());
        var path = Path.of("target", live ? "retro-live.json" : "retro-offline.json");
        Files.createDirectories(path.getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), output);
    }
}
