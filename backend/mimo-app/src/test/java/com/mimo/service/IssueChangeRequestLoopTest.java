package com.mimo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mimo.common.BusinessException;
import com.mimo.dto.IssueGovernanceDTO.ChangeRequestVO;
import com.mimo.entity.Issue;
import com.mimo.entity.IssueChangeRequest;
import com.mimo.entity.Notification;
import com.mimo.entity.Project;
import com.mimo.mapper.IssueChangeRequestMapper;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 变更申请的闭环（v2.22.43）：提交之后有人知道、能做什么由后端说了算、以及"作废"这条中性路。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IssueChangeRequestLoopTest {

    @Mock private IssueChangeRequestMapper issueChangeRequestMapper;
    @Mock private ProjectAccessService projectAccessService;
    @Mock private IssueMapper issueMapper;
    @Mock private ProjectMapper projectMapper;
    @Mock private UserMapper userMapper;
    @Mock private com.mimo.mapper.ActivityLogMapper activityLogMapper;
    @Mock private ActivityLogService activityLogService;
    @Mock private NotificationService notificationService;
    @Mock private IssueVersionService issueVersionService;
    @Mock private IssueService issueService;
    @Mock private TeamService teamService;
    @Mock private IssueImpactService issueImpactService;
    @Mock private AccessControlService accessControlService;
    @Mock private ChangeRequestCleanupService changeRequestCleanupService;

    private IssueChangeRequestService service;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        service = new IssueChangeRequestService(issueChangeRequestMapper, projectAccessService, issueMapper,
                projectMapper, userMapper, activityLogMapper, activityLogService, notificationService,
                issueVersionService, issueService, teamService, issueImpactService, objectMapper,
                accessControlService, changeRequestCleanupService, org.mockito.Mockito.mock(WebSocketService.class));
    }

    private Issue issue() {
        Issue i = new Issue();
        i.setId(11L);
        i.setIssueKey("MIMO-11");
        i.setTitle("那张卡");
        i.setProjectId(3L);
        i.setReporterId(8L);
        return i;
    }

    private IssueChangeRequest request(String status, Long applicantId) {
        IssueChangeRequest r = new IssueChangeRequest();
        r.setId(55L);
        r.setIssueId(11L);
        r.setStatus(status);
        r.setApplicantId(applicantId);
        r.setReviewerId(null);
        r.setProposedChanges("{\"priority\":\"HIGH\"}");
        r.setChangeReason("赶不上就降级");
        r.setBaseVersion(1);
        return r;
    }

    private Project project(Long ownerId) {
        Project p = new Project();
        p.setId(3L);
        p.setTeamId(4L);
        p.setOwnerId(ownerId);
        return p;
    }

    // ═══════════ 提交：有人知道 ═══════════

    @Test
    void 提交之后该管的人各收到一条通知_申请人自己不收() {
        Issue issue = issue();
        when(issueMapper.lockForTransition(11L)).thenReturn(issue);
        when(issueVersionService.latestVersionNo(11L)).thenReturn(1);
        when(issueVersionService.diffWithProposed(any(), any())).thenReturn(List.of());
        when(changeRequestCleanupService.reviewerCandidates(issue)).thenReturn(List.of(8L, 1L));
        when(changeRequestCleanupService.nameOf(8L)).thenReturn("小李");
        when(issueChangeRequestMapper.exists(any())).thenReturn(false);
        when(issueVersionService.snapshot(anyLong(), anyInt())).thenReturn(null);
        // diffWithProposed 返回空会被当成"没变化" → 给一条真实 diff
        var diff = new com.mimo.dto.IssueGovernanceDTO.FieldDiff();
        diff.setField("priority");
        diff.setBefore("LOW");
        diff.setAfter("HIGH");
        when(issueVersionService.diffWithProposed(any(), any())).thenReturn(List.of(diff));

        var req = new com.mimo.dto.IssueGovernanceDTO.CreateChangeRequest();
        req.setBaseVersion(1);
        req.setProposedChanges(Map.of("priority", "HIGH"));
        req.setChangeReason("赶不上就降级");

        service.submit(11L, req, 8L);

        ArgumentCaptor<Notification> cap = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService).create(cap.capture());
        Notification n = cap.getValue();
        // 申请人 8 就是报告人：这条只发给负责人 1
        assertThat(n.getUserId()).isEqualTo(1L);
        assertThat(n.getType()).isEqualTo("ISSUE_CHANGE_REQUESTED");
        assertThat(n.getTitle()).contains("MIMO-11").contains("等你审");
        assertThat(n.getContent()).contains("小李").contains("priority").contains("赶不上就降级");
    }

    @Test
    void 提交完之后界面上会写明谁会审_没人能审时明说() {
        Issue issue = issue();
        when(issueMapper.selectById(11L)).thenReturn(issue);
        when(issueChangeRequestMapper.selectList(any())).thenReturn(List.of(request("PENDING", 8L)));
        when(projectMapper.selectById(3L)).thenReturn(project(1L));
        when(issueVersionService.latestVersionNo(11L)).thenReturn(1);
        when(issueVersionService.snapshot(anyLong(), anyInt())).thenReturn(null);
        when(issueVersionService.diffWithProposed(any(), any())).thenReturn(List.of());
        when(changeRequestCleanupService.reviewerCandidates(issue)).thenReturn(List.of(8L));
        when(changeRequestCleanupService.nameOf(8L)).thenReturn("小李");
        when(changeRequestCleanupService.isActiveUser(8L)).thenReturn(true);

        List<ChangeRequestVO> rows = service.listByIssue(11L, 8L);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getReviewerHint())
                .contains("没有别人能审")
                .contains("作废");
    }

    @Test
    void 有别人能审时提示里点名说是谁() {
        Issue issue = issue();
        when(issueMapper.selectById(11L)).thenReturn(issue);
        when(issueChangeRequestMapper.selectList(any())).thenReturn(List.of(request("PENDING", 8L)));
        when(projectMapper.selectById(3L)).thenReturn(project(1L));
        when(changeRequestCleanupService.reviewerCandidates(issue)).thenReturn(List.of(8L, 1L));
        when(changeRequestCleanupService.nameOf(8L)).thenReturn("小李");
        when(changeRequestCleanupService.nameOf(1L)).thenReturn("admin");
        when(changeRequestCleanupService.isActiveUser(8L)).thenReturn(true);

        ChangeRequestVO vo = service.listByIssue(11L, 1L).get(0);

        assertThat(vo.getReviewerHint()).contains("会收到通知的审批人").contains("admin");
    }

    // ═══════════ "我现在能做什么" ═══════════

    @Test
    void 申请人只能撤回_审批人能通过和作废_无关的人什么都不能做() {
        Issue issue = issue();
        when(issueMapper.selectById(11L)).thenReturn(issue);
        IssueChangeRequest pendingReq = request("PENDING", 8L);
        when(issueChangeRequestMapper.selectList(any())).thenReturn(List.of(pendingReq));
        when(projectMapper.selectById(3L)).thenReturn(project(1L));
        when(accessControlService.isSystemAdmin(anyLong())).thenReturn(false);
        when(changeRequestCleanupService.reviewerCandidates(issue)).thenReturn(List.of(1L));
        when(changeRequestCleanupService.nameOf(1L)).thenReturn("admin");
        when(changeRequestCleanupService.isActiveUser(8L)).thenReturn(true);

        // 申请人自己
        ChangeRequestVO mine = service.listByIssue(11L, 8L).get(0);
        assertThat(mine.getCanWithdraw()).isTrue();
        assertThat(mine.getCanApprove()).isFalse();
        assertThat(mine.getCanVoid()).isFalse();

        // 项目负责人（1）
        ChangeRequestVO owner = service.listByIssue(11L, 1L).get(0);
        assertThat(owner.getCanApprove()).isTrue();
        assertThat(owner.getCanVoid()).isTrue();
        assertThat(owner.getCanWithdraw()).isFalse();

        // 团队管理员（5）也能通过，但不是"管这个项目的人"就不能作废？
        // —— 口径统一：能审的人就能作废（团队管理员算管得着）
        when(teamService.isTeamAdmin(4L, 5L)).thenReturn(true);
        ChangeRequestVO teamAdmin = service.listByIssue(11L, 5L).get(0);
        assertThat(teamAdmin.getCanApprove()).isTrue();
        assertThat(teamAdmin.getCanVoid()).isTrue();

        // 完全无关的人：三个按钮都不给
        ChangeRequestVO stranger = service.listByIssue(11L, 77L).get(0);
        assertThat(stranger.getCanApprove()).isFalse();
        assertThat(stranger.getCanWithdraw()).isFalse();
        assertThat(stranger.getCanVoid()).isFalse();
    }

    @Test
    void 已处理的申请不再给任何操作按钮() {
        Issue issue = issue();
        when(issueMapper.selectById(11L)).thenReturn(issue);
        when(issueChangeRequestMapper.selectList(any())).thenReturn(List.of(request("WITHDRAWN", 8L)));
        when(projectMapper.selectById(3L)).thenReturn(project(1L));
        when(changeRequestCleanupService.isActiveUser(8L)).thenReturn(true);

        ChangeRequestVO vo = service.listByIssue(11L, 8L).get(0);

        assertThat(vo.getCanWithdraw()).isFalse();
        assertThat(vo.getCanApprove()).isFalse();
        assertThat(vo.getCanVoid()).isFalse();
        assertThat(vo.getReviewerHint()).isNull();
    }

    @Test
    void 申请人已停用时界面能看出来() {
        Issue issue = issue();
        when(issueMapper.selectById(11L)).thenReturn(issue);
        when(issueChangeRequestMapper.selectList(any())).thenReturn(List.of(request("PENDING", 8L)));
        when(projectMapper.selectById(3L)).thenReturn(project(1L));
        when(changeRequestCleanupService.isActiveUser(8L)).thenReturn(false);
        when(changeRequestCleanupService.reviewerCandidates(issue)).thenReturn(List.of(1L));
        when(changeRequestCleanupService.nameOf(1L)).thenReturn("admin");

        ChangeRequestVO vo = service.listByIssue(11L, 1L).get(0);

        assertThat(vo.getApplicantActive()).isFalse();
    }

    // ═══════════ 作废这件事本身 ═══════════

    @Test
    void 作废必须写原因() {
        assertThatThrownBy(() -> service.voidRequest(55L, 1L, "  "))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("作废要写清原因");
    }

    @Test
    void 自己的申请用撤回不用作废() {
        when(issueChangeRequestMapper.lockById(55L)).thenReturn(request("PENDING", 8L));

        assertThatThrownBy(() -> service.voidRequest(55L, 8L, "我不想等了"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("撤回");
        verify(changeRequestCleanupService, never()).markVoided(any(), any(), any(), any(), any());
    }

    @Test
    void 管不着这个项目的人不能作废别人的申请() {
        when(issueChangeRequestMapper.lockById(55L)).thenReturn(request("PENDING", 8L));
        when(issueMapper.selectById(11L)).thenReturn(issue());
        when(accessControlService.isSystemAdmin(77L)).thenReturn(false);
        when(projectMapper.selectById(3L)).thenReturn(project(1L));
        when(teamService.isTeamAdmin(4L, 77L)).thenReturn(false);

        assertThatThrownBy(() -> service.voidRequest(55L, 77L, "我看着不顺眼"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("系统管理员");
    }

    @Test
    void 负责人作废成功_并把这件事交给收尾逻辑留痕() {
        IssueChangeRequest req = request("PENDING", 8L);
        when(issueChangeRequestMapper.lockById(55L)).thenReturn(req);
        Issue issue = issue();
        when(issueMapper.selectById(11L)).thenReturn(issue);
        when(accessControlService.isSystemAdmin(1L)).thenReturn(false);
        when(projectMapper.selectById(3L)).thenReturn(project(1L));
        when(issueVersionService.latestVersionNo(11L)).thenReturn(1);
        when(issueVersionService.diffWithProposed(any(), any())).thenReturn(List.of());
        when(changeRequestCleanupService.isActiveUser(8L)).thenReturn(true);

        service.voidRequest(55L, 1L, "申请人已离职，这条不再处理");

        verify(changeRequestCleanupService).markVoided(eq(req), eq(issue),
                eq("申请人已离职，这条不再处理"), eq(1L), eq("MANUAL"));
    }

    @Test
    void 已经处理过的申请不能再作废() {
        when(issueChangeRequestMapper.lockById(55L)).thenReturn(request("APPROVED", 8L));

        assertThatThrownBy(() -> service.voidRequest(55L, 1L, "晚了"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已处理");
    }

    // ═══════════ 我的申请：状态筛选 ═══════════

    // ═══════════ 基于这条重提（v2.22.44）═══════════

    private com.fasterxml.jackson.databind.JsonNode tree(Object value) {
        return objectMapper.valueToTree(value);
    }

    private IssueChangeRequest rejected() {
        IssueChangeRequest r = request("REJECTED", 8L);
        r.setReviewNote("先别改，等这个迭代结束");
        return r;
    }

    @Test
    void 被驳回的申请能拿回一份草稿_并说明现在该基于哪个版本() {
        Issue issue = issue();
        when(issueChangeRequestMapper.selectById(55L)).thenReturn(rejected());
        when(issueMapper.selectById(11L)).thenReturn(issue);
        when(issueVersionService.latestVersionNo(11L)).thenReturn(3);
        // 基线 v1：优先级 LOW；现在 v3：优先级还是 LOW（没人动过）
        when(issueVersionService.snapshot(11L, 1)).thenReturn(tree(Map.of("priority", "LOW", "title", "那张卡")));
        when(issueVersionService.snapshot(11L, 3)).thenReturn(tree(Map.of("priority", "LOW", "title", "那张卡")));
        when(issueChangeRequestMapper.exists(any())).thenReturn(false);

        var draft = service.resubmitDraft(55L, 8L);

        assertThat(draft.getBaseVersion()).isEqualTo(3);
        assertThat(draft.getOriginalBaseVersion()).isEqualTo(1);
        assertThat(draft.getCanResubmit()).isTrue();
        assertThat(draft.getResubmitFields()).containsKey("priority");
        assertThat(draft.getFields()).hasSize(1);
        assertThat(draft.getFields().get(0).getStatus()).isEqualTo("UNCHANGED");
        assertThat(draft.getPreviousReviewNote()).isEqualTo("先别改，等这个迭代结束");
        assertThat(draft.getWhy()).isNull();
    }

    @Test
    void 要改的字段现在已经是目标值就明说不用重提() {
        Issue issue = issue();
        when(issueChangeRequestMapper.selectById(55L)).thenReturn(rejected());
        when(issueMapper.selectById(11L)).thenReturn(issue);
        when(issueVersionService.latestVersionNo(11L)).thenReturn(2);
        when(issueVersionService.snapshot(11L, 1)).thenReturn(tree(Map.of("priority", "LOW")));
        // 别人后来已经把它改成 HIGH —— 正是这条申请当初想改的
        when(issueVersionService.snapshot(11L, 2)).thenReturn(tree(Map.of("priority", "HIGH")));
        when(issueChangeRequestMapper.exists(any())).thenReturn(false);

        var draft = service.resubmitDraft(55L, 8L);

        assertThat(draft.getCanResubmit()).isFalse();
        assertThat(draft.getResubmitFields()).isEmpty();
        assertThat(draft.getFields().get(0).getStatus()).isEqualTo("ALREADY_APPLIED");
        assertThat(draft.getWhy()).contains("已经是那个值");
    }

    @Test
    void 提交之后被人改过就逐项标出来并说清现在的值() {
        Issue issue = issue();
        when(issueChangeRequestMapper.selectById(55L)).thenReturn(rejected());
        when(issueMapper.selectById(11L)).thenReturn(issue);
        when(issueVersionService.latestVersionNo(11L)).thenReturn(2);
        when(issueVersionService.snapshot(11L, 1)).thenReturn(tree(Map.of("priority", "LOW")));
        when(issueVersionService.snapshot(11L, 2)).thenReturn(tree(Map.of("priority", "LOWEST")));
        when(issueChangeRequestMapper.exists(any())).thenReturn(false);

        var draft = service.resubmitDraft(55L, 8L);

        var drift = draft.getFields().get(0);
        assertThat(drift.getStatus()).isEqualTo("DRIFTED");
        assertThat(String.valueOf(drift.getAtBase())).isEqualTo("LOW");
        assertThat(String.valueOf(drift.getAtNow())).isEqualTo("LOWEST");
        assertThat(String.valueOf(drift.getProposed())).isEqualTo("HIGH");
        assertThat(draft.getCanResubmit()).isTrue();
        assertThat(draft.getWhy()).contains("改过").contains("现在");
    }

    @Test
    void 当时那个版本查不到时不替用户断言没人动过() {
        Issue issue = issue();
        when(issueChangeRequestMapper.selectById(55L)).thenReturn(rejected());
        when(issueMapper.selectById(11L)).thenReturn(issue);
        when(issueVersionService.latestVersionNo(11L)).thenReturn(4);
        when(issueVersionService.snapshot(11L, 1)).thenReturn(null);
        when(issueVersionService.snapshot(11L, 4)).thenReturn(tree(Map.of("priority", "LOW")));
        when(issueChangeRequestMapper.exists(any())).thenReturn(false);

        var draft = service.resubmitDraft(55L, 8L);

        assertThat(draft.getFields().get(0).getStatus()).isEqualTo("BASELINE_UNKNOWN");
        assertThat(draft.getCanResubmit()).isTrue();
        assertThat(draft.getWhy()).contains("查不到").contains("核对");
    }

    @Test
    void 这张卡又有待审申请时不给点不动的按钮() {
        Issue issue = issue();
        when(issueChangeRequestMapper.selectById(55L)).thenReturn(rejected());
        when(issueMapper.selectById(11L)).thenReturn(issue);
        when(issueVersionService.latestVersionNo(11L)).thenReturn(1);
        when(issueVersionService.snapshot(11L, 1)).thenReturn(tree(Map.of("priority", "LOW")));
        when(issueChangeRequestMapper.exists(any())).thenReturn(true);

        var draft = service.resubmitDraft(55L, 8L);

        assertThat(draft.getCanResubmit()).isFalse();
        assertThat(draft.getWhy()).contains("待审批");
    }

    @Test
    void 还在等审批或已经通过的申请不谈重提() {
        when(issueChangeRequestMapper.selectById(55L)).thenReturn(request("PENDING", 8L));
        assertThatThrownBy(() -> service.resubmitDraft(55L, 8L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还在等审批");

        when(issueChangeRequestMapper.selectById(55L)).thenReturn(request("APPROVED", 8L));
        assertThatThrownBy(() -> service.resubmitDraft(55L, 8L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已经通过了");
    }

    @Test
    void 工作项已被删除时指路回收站() {
        when(issueChangeRequestMapper.selectById(55L)).thenReturn(rejected());
        when(issueMapper.selectById(11L)).thenReturn(null);

        assertThatThrownBy(() -> service.resubmitDraft(55L, 8L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("回收站");
    }

    @Test
    void 我的申请可以按状态筛_工作项已删的跳过() {
        // v2.22.46：分页下推到了 SQL（count 与 page 共用同一句 JOIN），所以"卡还活着"这个条件
        // 不再靠 Java 过滤 —— 这里挡的是"刚好在 count 之后被删"的那一条：列不出来，但不会崩。
        IssueChangeRequest kept = request("PENDING", 8L);
        IssueChangeRequest orphan = request("PENDING", 8L);
        orphan.setIssueId(12L);
        when(issueChangeRequestMapper.countMine(8L, "PENDING")).thenReturn(2L);
        when(issueChangeRequestMapper.pageMine(8L, "PENDING", 0L, 20)).thenReturn(List.of(kept, orphan));
        when(issueMapper.selectBatchIds(any())).thenReturn(List.of(issue()));
        when(issueMapper.selectById(11L)).thenReturn(issue());
        when(changeRequestCleanupService.isActiveUser(8L)).thenReturn(true);
        when(changeRequestCleanupService.reviewerCandidates(any())).thenReturn(List.of());

        var page = service.listMine(8L, "pending", 1, 20);

        assertThat(page.getTotal()).isEqualTo(2);
        assertThat(page.getRecords()).hasSize(1);
        assertThat(page.getRecords().get(0).getIssueId()).isEqualTo(11L);
        // 状态筛选真的下推了：不是查全部再在内存里挑
        verify(issueChangeRequestMapper).countMine(8L, "PENDING");
        verify(issueChangeRequestMapper).pageMine(8L, "PENDING", 0L, 20);
    }

    @Test
    void 第2页要的是第11到20条_而不是又给第一页() {
        IssueChangeRequest row = request("PENDING", 8L);
        when(issueChangeRequestMapper.countMine(8L, null)).thenReturn(25L);
        when(issueChangeRequestMapper.pageMine(8L, null, 10L, 10)).thenReturn(List.of(row));
        when(issueMapper.selectBatchIds(any())).thenReturn(List.of(issue()));
        when(changeRequestCleanupService.isActiveUser(8L)).thenReturn(true);
        when(changeRequestCleanupService.reviewerCandidates(any())).thenReturn(List.of());

        var page = service.listMine(8L, null, 2, 10);

        assertThat(page.getCurrent()).isEqualTo(2);
        assertThat(page.getSize()).isEqualTo(10);
        assertThat(page.getTotal()).isEqualTo(25);
        assertThat(page.getPages()).isEqualTo(3);
        assertThat(page.getRecords()).hasSize(1);
        // offset 是按"第几页 × 每页几条"算出来的，不是 0
        verify(issueChangeRequestMapper).pageMine(8L, null, 10L, 10);
    }

    @Test
    void 页码越界给空页但总数照给() {
        when(issueChangeRequestMapper.countMine(8L, null)).thenReturn(25L);

        var page = service.listMine(8L, null, 9, 10);

        assertThat(page.getRecords()).isEmpty();
        // 关键：不能因为"这页没有"就说"你没有申请"—— 界面上要还能翻回去
        assertThat(page.getTotal()).isEqualTo(25);
        assertThat(page.getPages()).isEqualTo(3);
        verify(issueChangeRequestMapper, never()).pageMine(any(), any(), anyLong(), anyInt());
    }

    @Test
    void 一条申请都没有时不查列表页() {
        when(issueChangeRequestMapper.countMine(8L, "REJECTED")).thenReturn(0L);

        var page = service.listMine(8L, "rejected", 1, 20);

        assertThat(page.getRecords()).isEmpty();
        assertThat(page.getTotal()).isZero();
        verify(issueChangeRequestMapper, never()).pageMine(any(), any(), anyLong(), anyInt());
    }

    @Test
    void 各状态各几条一次算清_未知状态只进总数() {
        when(issueChangeRequestMapper.countMineByStatus(8L)).thenReturn(List.of(
                Map.of("status", "PENDING", "total", 3L),
                Map.of("status", "APPROVED", "total", 2L),
                Map.of("status", "REJECTED", "total", 1L),
                Map.of("status", "WITHDRAWN", "total", 4L),
                Map.of("status", "VOIDED", "total", 2L),
                Map.of("status", "GARBAGE", "total", 5L)));

        var counts = service.countsMine(8L);

        assertThat(counts.getPending()).isEqualTo(3);
        assertThat(counts.getApproved()).isEqualTo(2);
        assertThat(counts.getRejected()).isEqualTo(1);
        assertThat(counts.getWithdrawn()).isEqualTo(4);
        assertThat(counts.getVoided()).isEqualTo(2);
        // 17 = 3+2+1+4+2+5：脏状态不编格子，但也不能从"全部"里消失
        assertThat(counts.getAll()).isEqualTo(17);
    }
}
