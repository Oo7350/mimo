package com.mimo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mimo.ai.AiService;
import com.mimo.ai.dto.AiChatRequest;
import com.mimo.ai.dto.AiChatResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ReportRetroServiceTest {
    final AiService ai = mock(AiService.class);
    final ReportRetroService service = new ReportRetroService(ai);
    final ObjectMapper json = new ObjectMapper();
    final String rows = """
            [{"id":98765,"title":"内部任务","issueKey":"SECRET-1","assigneeId":76543,
              "completedAt":"2026-12-27","approvedRound":2,"status":"IN_PROGRESS"},
             {"id":9,"status":"DONE"}]
            """;

    @Test void exposesOnlyCountsAndAttachesServerSources() throws Exception {
        when(ai.chatWithQuota(eq(8L), any())).thenReturn(AiChatResponse.of("""
                [{"code":"REOPENED","question":"重开后需要补充哪些测试？"}]
                """));
        var result = service.generate(json.readTree(rows), 8L);
        assertThat(result.mode()).isEqualTo("AI");
        assertThat(result.topics().get(0).issueIds()).containsExactly(98765L);
        var request = ArgumentCaptor.forClass(AiChatRequest.class);
        verify(ai).chatWithQuota(eq(8L), request.capture());
        assertThat(request.getValue().getUserMessage()).contains("ACCEPTED","REOPENED")
                .doesNotContain("内部任务","SECRET","98765","76543","2026","NO_REVIEW");
    }

    @Test void rejectsUnfoundedGroupsAndInvalidResponses() throws Exception {
        for (String text : new String[]{"not json", "[]", """
                [{"code":"BUG","question":"哪些缺陷需要回归？"}]
                """, """
                [{"code":"DONE","question":"任务已延期99天？"}]
                """, """
                [{"code":"DONE","question":"如何复用经验？"},{"code":"DONE","question":"如何复用经验？"}]
                """}) {
            when(ai.chatWithQuota(eq(8L), any())).thenReturn(AiChatResponse.of(text));
            assertThat(service.generate(json.readTree(rows), 8L).mode()).isEqualTo("RULES");
        }
    }

    @Test void missingEvidenceNeverUsesQuota() throws Exception {
        for (String text : new String[]{"null","[]"}) {
            assertThat(service.generate(json.readTree(text), 8L).mode()).isEqualTo("EMPTY");
        }
        verifyNoInteractions(ai);
    }

    @Test void unavailableShowsReasonAndOnlyRealGroups() throws Exception {
        when(ai.chatWithQuota(eq(8L), any())).thenReturn(AiChatResponse.error("额度已用完"));
        var result = service.generate(json.readTree(rows), 8L);
        assertThat(result.mode()).isEqualTo("RULES");
        assertThat(result.message()).isEqualTo("额度已用完");
        assertThat(result.topics()).extracting(ReportRetroService.Topic::code)
                .containsExactly("REOPENED","ACTIVE","ACCEPTED");
    }
}
