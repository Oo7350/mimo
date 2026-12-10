package com.mimo.service;

import com.mimo.common.BusinessException;
import com.mimo.dto.SprintDTO;
import com.mimo.dto.SprintDTO.UpdateRequest;
import com.mimo.entity.Sprint;
import com.mimo.mapper.BoardColumnMapper;
import com.mimo.mapper.BurndownSnapshotMapper;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.SprintMapper;
import com.mimo.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * KNOWN-009：Sprint 以前建完只能启动/完成，名字和起止日期都改不了。
 * 补更新端点时守住两条底线：日期不能倒挂，已结束的 Sprint 不许改。
 */
@ExtendWith(MockitoExtension.class)
class SprintServiceTest {

    @Mock private SprintMapper sprintMapper;
    @Mock private IssueMapper issueMapper;
    @Mock private BurndownSnapshotMapper snapshotMapper;
    @Mock private ProjectMapper projectMapper;
    @Mock private BoardColumnMapper boardColumnMapper;
    @Mock private UserMapper userMapper;
    @Mock private com.mimo.mapper.DeliveryDailySnapshotMapper deliveryDailySnapshotMapper;
    @Mock private ActivityLogService activityLogService;

    private SprintService service() {
        return new SprintService(sprintMapper, issueMapper, snapshotMapper,
                projectMapper, boardColumnMapper, userMapper,
                deliveryDailySnapshotMapper, activityLogService);
    }

    private Sprint sprint(String status) {
        Sprint s = new Sprint();
        s.setId(4L);
        s.setProjectId(1L);
        s.setName("Sprint 1");
        s.setGoal("旧目标");
        s.setStartDate(LocalDate.of(2026, 11, 1));
        s.setEndDate(LocalDate.of(2026, 11, 14));
        s.setIsActive(0);
        s.setStatus(status);
        return s;
    }

    private UpdateRequest req(LocalDate start, LocalDate end) {
        UpdateRequest r = new UpdateRequest();
        r.setName("Sprint 1 改名");
        r.setGoal("新目标");
        r.setStartDate(start);
        r.setEndDate(end);
        return r;
    }

    @Test
    void shouldUpdateNameGoalAndDates() {
        when(sprintMapper.selectById(4L)).thenReturn(sprint("PLANNING"));

        SprintDTO.SprintVO vo = service().updateSprint(4L,
                req(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 20)));

        assertThat(vo.getName()).isEqualTo("Sprint 1 改名");
        assertThat(vo.getGoal()).isEqualTo("新目标");
        assertThat(vo.getStartDate()).isEqualTo(LocalDate.of(2026, 11, 3));
        assertThat(vo.getEndDate()).isEqualTo(LocalDate.of(2026, 11, 20));
        verify(sprintMapper).updateById(any(Sprint.class));
    }

    @Test
    void shouldRejectReversedDates() {
        when(sprintMapper.selectById(4L)).thenReturn(sprint("PLANNING"));

        assertThatThrownBy(() -> service().updateSprint(4L,
                req(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 3))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("开始日期不能晚于结束日期");

        verify(sprintMapper, never()).updateById(any(Sprint.class));
    }

    @Test
    void shouldRejectCompletedSprint() {
        when(sprintMapper.selectById(4L)).thenReturn(sprint("COMPLETED"));

        assertThatThrownBy(() -> service().updateSprint(4L,
                req(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 20))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已结束");

        verify(sprintMapper, never()).updateById(any(Sprint.class));
    }

    // ═══════════════════════════════════════════════════════════════════
    // 删除迭代（v2.22.36）
    // 以前 sprints 只有建/改/开始/完成，没有删除 —— 建错了的迭代只能永远挂在页面上。
    // 这里守住四条：进行中不许删、有活要 force、force 真的退回 Backlog 且清干净快照、审计留痕。
    // ═══════════════════════════════════════════════════════════════════

    @Test
    void 进行中的迭代不能删除_并告诉他先完成再删() {
        Sprint active = sprint("ACTIVE");
        active.setIsActive(1);
        when(sprintMapper.selectById(4L)).thenReturn(active);

        assertThatThrownBy(() -> service().deleteSprint(4L, true, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("正在进行中")
                .hasMessageContaining("完成");

        verify(sprintMapper, never()).deleteById(any(Long.class));
        verify(issueMapper, never()).update(any(), any());
    }

    @Test
    void 里面还有工作项时删除被拒绝_并说清有几个() {
        when(sprintMapper.selectById(4L)).thenReturn(sprint("PLANNING"));
        when(issueMapper.selectCount(any())).thenReturn(3L);

        assertThatThrownBy(() -> service().deleteSprint(4L, false, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还有 3 个工作项");

        // 拒绝时一行都不许动
        verify(sprintMapper, never()).deleteById(any(Long.class));
        verify(issueMapper, never()).update(any(), any());
        verify(snapshotMapper, never()).delete(any());
    }

    @Test
    void 强制删除会把工作项退回Backlog_并清掉两份快照() {
        when(sprintMapper.selectById(4L)).thenReturn(sprint("PLANNING"));
        when(issueMapper.selectCount(any())).thenReturn(3L);
        when(issueMapper.update(any(), any())).thenReturn(3);
        when(userMapper.selectById(9L)).thenReturn(null);

        SprintService.DeleteSprintResult result = service().deleteSprint(4L, true, 9L);

        assertThat(result.getIssueCount()).isEqualTo(3);
        assertThat(result.getDetachedIssueCount()).isEqualTo(3);
        assertThat(result.getSprintName()).isEqualTo("Sprint 1");
        verify(issueMapper).update(any(), any());
        verify(snapshotMapper).delete(any());                 // 燃尽快照
        verify(deliveryDailySnapshotMapper).delete(any());     // 交付日快照
        verify(sprintMapper).deleteById(4L);
    }

    @Test
    void 空迭代可以直接删_日志里写着退回了几个() {
        when(sprintMapper.selectById(4L)).thenReturn(sprint("COMPLETED"));
        when(issueMapper.selectCount(any())).thenReturn(0L);
        when(userMapper.selectById(9L)).thenReturn(null);

        SprintService.DeleteSprintResult result = service().deleteSprint(4L, false, 9L);

        assertThat(result.getDetachedIssueCount()).isZero();
        verify(issueMapper, never()).update(any(), any());
        verify(sprintMapper).deleteById(4L);

        org.mockito.ArgumentCaptor<com.mimo.entity.ActivityLog> log =
                org.mockito.ArgumentCaptor.forClass(com.mimo.entity.ActivityLog.class);
        verify(activityLogService).save(log.capture());
        assertThat(log.getValue().getAction()).isEqualTo("DELETE");
        assertThat(log.getValue().getTargetType()).isEqualTo("SPRINT");
        assertThat(log.getValue().getDetail()).contains("退回 Backlog 0 个");
    }

    @Test
    void shouldRejectMissingSprint() {
        when(sprintMapper.selectById(404L)).thenReturn(null);

        assertThatThrownBy(() -> service().updateSprint(404L,
                req(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 20))))
                .isInstanceOf(BusinessException.class);
    }
}
