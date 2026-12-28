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
        when(sprintMapper.lockById(4L)).thenReturn(sprint("PLANNING"));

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
        when(sprintMapper.lockById(4L)).thenReturn(sprint("PLANNING"));

        assertThatThrownBy(() -> service().updateSprint(4L,
                req(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 3))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("开始日期不能晚于结束日期");

        verify(sprintMapper, never()).updateById(any(Sprint.class));
    }

    @Test
    void shouldRejectCompletedSprint() {
        when(sprintMapper.lockById(4L)).thenReturn(sprint("COMPLETED"));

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
        when(sprintMapper.lockById(4L)).thenReturn(active);

        assertThatThrownBy(() -> service().deleteSprint(4L, true, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("正在进行中")
                .hasMessageContaining("完成");

        verify(sprintMapper, never()).deleteById(any(Long.class));
        verify(sprintMapper, never()).update(any(), any());
        verify(issueMapper, never()).update(any(), any());
    }

    @Test
    void 里面还有工作项时删除被拒绝_并说清有几个() {
        when(sprintMapper.lockById(4L)).thenReturn(sprint("PLANNING"));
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
    void 强制删除会把工作项退回Backlog_迭代只打墓碑快照留着() {
        when(sprintMapper.lockById(4L)).thenReturn(sprint("PLANNING"));
        when(issueMapper.selectCount(any())).thenReturn(3L);
        when(issueMapper.update(any(), any())).thenReturn(3);
        when(userMapper.selectById(9L)).thenReturn(null);

        SprintService.DeleteSprintResult result = service().deleteSprint(4L, true, 9L);

        assertThat(result.getIssueCount()).isEqualTo(3);
        assertThat(result.getDetachedIssueCount()).isEqualTo(3);
        assertThat(result.getSprintName()).isEqualTo("Sprint 1");
        verify(issueMapper).update(any(), any());              // 工作项退回 Backlog（sprint_id = NULL）
        verify(sprintMapper).update(any(), any());             // 迭代：打墓碑（deleted / deleted_at / deleted_by）
        // v2.22.41：删迭代以前会连燃尽快照、交付日快照一起砍，删错了没有任何退路。
        // 现在只软删，快照留着 —— 回收站恢复回来还得是原来那个迭代。
        verify(snapshotMapper, never()).delete(any());
        verify(deliveryDailySnapshotMapper, never()).delete(any());
        verify(sprintMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void 空迭代可以直接删_日志里写着退回了几个() {
        when(sprintMapper.lockById(4L)).thenReturn(sprint("COMPLETED"));
        when(issueMapper.selectCount(any())).thenReturn(0L);
        when(userMapper.selectById(9L)).thenReturn(null);

        SprintService.DeleteSprintResult result = service().deleteSprint(4L, false, 9L);

        assertThat(result.getDetachedIssueCount()).isZero();
        verify(issueMapper, never()).update(any(), any());
        verify(sprintMapper, never()).deleteById(any(Long.class));
        verify(sprintMapper).update(any(), any());             // 只打墓碑

        org.mockito.ArgumentCaptor<com.mimo.entity.ActivityLog> log =
                org.mockito.ArgumentCaptor.forClass(com.mimo.entity.ActivityLog.class);
        verify(activityLogService).save(log.capture());
        assertThat(log.getValue().getAction()).isEqualTo("DELETE");
        assertThat(log.getValue().getTargetType()).isEqualTo("SPRINT");
        // 审计里要写清"还能找回来"，否则用户以为删没了
        assertThat(log.getValue().getDetail()).contains("可在回收站恢复");
        assertThat(log.getValue().getDetail()).contains("退回 Backlog 0 个");
    }

    // ═══════════════ v2.22.40：完成迭代必须有着落（BUG-234 / BUG-235） ═══════════════
    //
    // 这一组守的是"收场那一步不能什么都不做"：以前 complete 只翻两行状态位，
    // 未完成的卡永远留在 COMPLETED 的迭代里，而界面写着"会退回 Backlog"。
    //
    // 注意这里的桩：不是"未完成 N 个"这种单列 SQL，而是 **Issue 列表 + 列对象** ——
    // 因为"什么算做完"的判定只允许有一处（BoardColumnRules），第一版抄成 SQL 就抄反了
    // （模板建的列 is_terminal 是 NULL，于是「已完成」被当成没做完，探针当场量出 open=3/done=0）。

    private SprintDTO.CompleteRequest move(String to, Long targetId) {
        SprintDTO.CompleteRequest r = new SprintDTO.CompleteRequest();
        r.setMoveTo(to);
        r.setTargetSprintId(targetId);
        return r;
    }

    private Sprint activeSprint() {
        Sprint s = sprint("ACTIVE");
        s.setIsActive(1);
        s.setStartDate(LocalDate.of(2026, 11, 1));
        s.setEndDate(LocalDate.of(2026, 11, 14));
        return s;
    }

    @SuppressWarnings("unused")
    private com.mimo.entity.Issue issue(Long id, Long columnId) {
        com.mimo.entity.Issue i = new com.mimo.entity.Issue();
        i.setId(id);
        i.setProjectId(1L);
        i.setSprintId(4L);
        i.setColumnId(columnId);
        return i;
    }

    @SuppressWarnings("unused")
    private com.mimo.entity.BoardColumn column(Long id, String name, Integer terminal) {
        com.mimo.entity.BoardColumn c = new com.mimo.entity.BoardColumn();
        c.setId(id);
        c.setProjectId(1L);
        c.setName(name);
        c.setIsTerminal(terminal);
        return c;
    }

    /** 两张进行中的卡 + 一张已完成的卡（终态列 200），列对象一起给。 */
    private void sprintHasTwoOpenOneDone() {
        when(issueMapper.openIssueIdsOfSprint(4L)).thenReturn(java.util.List.of(11L, 12L));
        when(issueMapper.countDoneIssuesOfSprint(4L)).thenReturn(1);
    }

    @Test
    void 完成迭代时未完成的卡退回Backlog并回报真实条数() {
        when(sprintMapper.lockById(4L)).thenReturn(activeSprint());
        sprintHasTwoOpenOneDone();
        when(issueMapper.update(any(), any())).thenReturn(2);
        when(snapshotMapper.selectOne(any())).thenReturn(null);

        SprintDTO.CompleteResult r = service().complete(4L, null, 9L);

        assertThat(r.getOpenIssueCount()).isEqualTo(2);
        assertThat(r.getDoneIssueCount()).isEqualTo(1);
        assertThat(r.getMovedIssueCount()).isEqualTo(2);
        assertThat(r.getKeptIssueCount()).isZero();
        assertThat(r.getMovedTo()).isEqualTo("BACKLOG");
        assertThat(r.getSprintName()).isEqualTo("Sprint 1");
        verify(sprintMapper).updateById(any(Sprint.class));
    }

    @Test
    void 完成迭代可以选择留在本迭代_此时一个都不动但要说清留下几个() {
        when(sprintMapper.lockById(4L)).thenReturn(activeSprint());
        when(issueMapper.openIssueIdsOfSprint(4L)).thenReturn(java.util.List.of(11L, 12L, 13L));
        when(issueMapper.countDoneIssuesOfSprint(4L)).thenReturn(0);
        when(snapshotMapper.selectOne(any())).thenReturn(null);

        SprintDTO.CompleteResult r = service().complete(4L, move("KEEP", null), 9L);

        assertThat(r.getKeptIssueCount()).isEqualTo(3);
        assertThat(r.getMovedIssueCount()).isZero();
        assertThat(r.getMovedTo()).isEqualTo("KEPT");
        verify(issueMapper, never()).update(any(), any());
    }

    @Test
    void 选移到下个迭代但后面没有迭代时_拒绝并让他先建一个() {
        when(sprintMapper.lockById(4L)).thenReturn(activeSprint());
        when(issueMapper.openIssueIdsOfSprint(4L)).thenReturn(java.util.List.of(11L));
        when(sprintMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service().complete(4L, move("NEXT", null), 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还没有别的迭代")
                .hasMessageContaining("退回 Backlog");
        verify(issueMapper, never()).update(any(), any());
    }

    @Test
    void 移到别的项目的迭代被拒_工作项不能跨项目搬() {
        when(sprintMapper.lockById(4L)).thenReturn(activeSprint());
        when(issueMapper.openIssueIdsOfSprint(4L)).thenReturn(java.util.List.of(11L));
        Sprint other = sprint("PLANNING");
        other.setId(8L);
        other.setProjectId(999L);
        other.setName("别人的迭代");
        when(sprintMapper.selectById(8L)).thenReturn(other);

        assertThatThrownBy(() -> service().complete(4L, move("TARGET", 8L), 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不是这个项目里的迭代");
    }

    @Test
    void 已完成的迭代再完成一次被拒_不静默成功() {
        when(sprintMapper.lockById(4L)).thenReturn(sprint("COMPLETED"));

        assertThatThrownBy(() -> service().complete(4L, null, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已经完成过了");
        verify(issueMapper, never()).openIssueIdsOfSprint(any());
    }

    @Test
    void 非法去向被拒并列出可选值() {
        when(sprintMapper.lockById(4L)).thenReturn(activeSprint());
        when(issueMapper.openIssueIdsOfSprint(4L)).thenReturn(java.util.List.of(11L));

        assertThatThrownBy(() -> service().complete(4L, move("SOMEWHERE", null), 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不是合法的去向")
                .hasMessageContaining("BACKLOG");
    }

    @Test
    void 完成前的预检说出真实数字和下一个迭代() {
        when(sprintMapper.selectById(4L)).thenReturn(activeSprint());
        when(issueMapper.openIssueIdsOfSprint(4L)).thenReturn(java.util.List.of(11L, 12L));
        when(issueMapper.countDoneIssuesOfSprint(4L)).thenReturn(5);
        Sprint next = sprint("PLANNING");
        next.setId(7L);
        next.setName("Sprint 2");
        when(sprintMapper.selectOne(any())).thenReturn(next);

        SprintDTO.ClosingPreviewVO vo = service().closingPreview(4L);

        assertThat(vo.getOpenIssueCount()).isEqualTo(2);
        assertThat(vo.getDoneIssueCount()).isEqualTo(5);
        assertThat(vo.getNextSprintId()).isEqualTo(7L);
        assertThat(vo.getNextSprintName()).isEqualTo("Sprint 2");
    }

    @Test
    void shouldRejectMissingSprint() {
        when(sprintMapper.lockById(404L)).thenReturn(null);

        assertThatThrownBy(() -> service().updateSprint(404L,
                req(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 20))))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void cannotStartOverLegacyActiveSprint() {
        when(sprintMapper.selectById(4L)).thenReturn(sprint("PLANNING"));
        when(projectMapper.lockForSprintStart(1L)).thenReturn(1L);
        Sprint existing = sprint("ACTIVE");
        existing.setId(7L);
        when(sprintMapper.lockCurrent(1L)).thenReturn(existing);
        assertThatThrownBy(() -> service().startSprint(4L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Sprint 1");
        verify(sprintMapper, never()).updateById(any(Sprint.class));
    }

    @Test
    void quickStartChecksBeforeInserting() {
        when(projectMapper.lockForSprintStart(1L)).thenReturn(1L);
        when(sprintMapper.lockCurrent(1L)).thenReturn(activeSprint());
        assertThatThrownBy(() -> service().createQuickSprint(1L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("请先完成");
        verify(sprintMapper, never()).insert(any(Sprint.class));
    }

    @Test
    void completedSprintCannotBeReopened() {
        when(sprintMapper.selectById(4L)).thenReturn(sprint("COMPLETED"));
        when(projectMapper.lockForSprintStart(1L)).thenReturn(1L);
        when(sprintMapper.lockById(4L)).thenReturn(sprint("COMPLETED"));
        assertThatThrownBy(() -> service().startSprint(4L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("规划中");
        verify(sprintMapper, never()).updateById(any(Sprint.class));
    }
}
