package com.mimo.service;

import com.mimo.common.BusinessException;
import com.mimo.entity.ActivityLog;
import com.mimo.entity.Issue;
import com.mimo.entity.IssueChangeRequest;
import com.mimo.entity.Notification;
import com.mimo.entity.Project;
import com.mimo.entity.TeamMember;
import com.mimo.entity.User;
import com.mimo.mapper.IssueChangeRequestMapper;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.TeamMemberMapper;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 变更申请的收尾动作（v2.22.43）。
 *
 * <p>守的是三条"人走了以后才暴露"的事实：
 * ① 作废要留痕（谁、为什么），② 申请人自己能收到"被作废"的通知，
 * ③ 一个账号被停用/删除时，它名下所有待审申请一起收尾 —— 否则那些申请会一直焊着别人的卡。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChangeRequestCleanupServiceTest {

    @Mock private IssueChangeRequestMapper issueChangeRequestMapper;
    @Mock private IssueMapper issueMapper;
    @Mock private ProjectMapper projectMapper;
    @Mock private TeamMemberMapper teamMemberMapper;
    @Mock private UserMapper userMapper;
    @Mock private RoleService roleService;
    @Mock private NotificationService notificationService;
    @Mock private ActivityLogService activityLogService;

    private ChangeRequestCleanupService service;

    @BeforeEach
    void setUp() {
        service = new ChangeRequestCleanupService(issueChangeRequestMapper, issueMapper, projectMapper,
                teamMemberMapper, userMapper, roleService, notificationService, activityLogService);
    }

    private User user(Long id, String name, String status) {
        User u = new User();
        u.setId(id);
        u.setUsername(name);
        u.setStatus(status);
        return u;
    }

    private Issue issue() {
        Issue i = new Issue();
        i.setId(11L);
        i.setIssueKey("MIMO-11");
        i.setTitle("被卡住的那张卡");
        i.setProjectId(3L);
        i.setReporterId(8L);
        return i;
    }

    private IssueChangeRequest pending(Long applicantId) {
        IssueChangeRequest r = new IssueChangeRequest();
        r.setId(55L);
        r.setIssueId(11L);
        r.setStatus("PENDING");
        r.setApplicantId(applicantId);
        return r;
    }

    private List<Notification> notifications() {
        ArgumentCaptor<Notification> cap = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService, org.mockito.Mockito.atLeast(0)).create(cap.capture());
        return cap.getAllValues();
    }

    // ═══════════ 作废：状态、审计、通知 ═══════════

    @Test
    void 作废一条申请会改状态并留下是谁为什么() {
        IssueChangeRequest req = pending(8L);
        Issue issue = issue();

        service.markVoided(req, issue, "申请人已离职", 1L, "OFFBOARD");

        assertThat(req.getStatus()).isEqualTo("VOIDED");
        assertThat(req.getReviewNote()).isEqualTo("申请人已离职");
        assertThat(req.getReviewedAt()).isNotNull();
        verify(issueChangeRequestMapper).updateById(req);

        ArgumentCaptor<ActivityLog> log = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogService).save(log.capture());
        assertThat(log.getValue().getAction()).isEqualTo("CHANGE_VOIDED");
        assertThat(log.getValue().getDetail()).contains("MIMO-11").contains("申请人已离职").contains("OFFBOARD");
    }

    @Test
    void 作废之后申请人与其他审批人都会收到通知_操作人自己不收() {
        IssueChangeRequest req = pending(8L);
        Issue issue = issue();
        when(userMapper.selectById(8L)).thenReturn(user(8L, "小李", "ACTIVE"));
        when(userMapper.selectById(1L)).thenReturn(user(1L, "admin", "ACTIVE"));
        // 负责人 = 1（操作人自己）、报告人 = 8（申请人）、团队管理员 = 9
        Project p = new Project();
        p.setId(3L);
        p.setTeamId(4L);
        p.setOwnerId(1L);
        when(projectMapper.selectById(3L)).thenReturn(p);
        when(teamMemberMapper.selectList(any())).thenReturn(List.of(member(1L), member(8L), member(9L)));
        when(roleService.usersWithPermissionInScope(anyCollection(), anyString(), anyString(), any()))
                .thenReturn(java.util.Set.of(9L));
        when(userMapper.selectById(9L)).thenReturn(user(9L, "老王", "ACTIVE"));

        service.markVoided(req, issue, "申请人已离职", 1L, "OFFBOARD");

        List<Notification> sent = notifications();
        assertThat(sent).isNotEmpty();
        assertThat(sent).anyMatch(n -> n.getUserId().equals(8L) && "ISSUE_CHANGE_VOIDED".equals(n.getType()));
        assertThat(sent).anyMatch(n -> n.getUserId().equals(9L));
        // 操作人自己（负责人）不必再被通知一次
        assertThat(sent).noneMatch(n -> n.getUserId().equals(1L));
        assertThat(sent).allMatch(n -> n.getContent().contains("可以重新提交"));
    }

    @Test
    void 工作项已经删了也能作废_只是不发与卡有关的通知() {
        IssueChangeRequest req = pending(8L);
        when(userMapper.selectById(8L)).thenReturn(user(8L, "小李", "DISABLED"));

        service.markVoided(req, null, "申请人已离职", 1L, "OFFBOARD");

        assertThat(req.getStatus()).isEqualTo("VOIDED");
        // 申请人那条仍然要发（内容里说明工作项已删除）
        List<Notification> sent = notifications();
        assertThat(sent).hasSize(1);
        assertThat(sent.get(0).getContent()).contains("工作项已删除");
    }

    // ═══════════ 离职联动 ═══════════

    @Test
    void 停用一个人会把他名下所有待审申请一起作废() {
        IssueChangeRequest a = pending(8L);
        a.setId(55L);
        IssueChangeRequest b = pending(8L);
        b.setId(56L);
        b.setIssueId(12L);
        when(issueChangeRequestMapper.selectList(any())).thenReturn(List.of(a, b));
        when(issueMapper.selectById(11L)).thenReturn(issue());
        when(issueMapper.selectById(12L)).thenReturn(issue());

        int count = service.voidPendingOfUser(8L, "申请人已被停用（离职），申请自动作废", 1L);

        assertThat(count).isEqualTo(2);
        assertThat(a.getStatus()).isEqualTo("VOIDED");
        assertThat(b.getStatus()).isEqualTo("VOIDED");
        verify(issueChangeRequestMapper).updateById(a);
        verify(issueChangeRequestMapper).updateById(b);
    }

    @Test
    void 名下没有待审申请时什么也不写() {
        when(issueChangeRequestMapper.selectList(any())).thenReturn(List.of());

        int count = service.voidPendingOfUser(8L, "离职", 1L);

        assertThat(count).isZero();
        verify(issueChangeRequestMapper, never()).updateById(any());
    }

    // ═══════════ "谁能审"这份名单 ═══════════

    @Test
    void 该管这条申请的人_负责人_报告人_团队管理员_去重() {
        Issue issue = issue();
        Project p = new Project();
        p.setId(3L);
        p.setTeamId(4L);
        p.setOwnerId(1L);
        when(projectMapper.selectById(3L)).thenReturn(p);
        when(teamMemberMapper.selectList(any())).thenReturn(List.of(member(1L), member(9L)));
        when(roleService.usersWithPermissionInScope(anyCollection(), anyString(), anyString(), eq(4L)))
                .thenReturn(java.util.Set.of(9L));

        List<Long> ids = service.reviewerCandidates(issue);

        assertThat(ids).containsExactlyInAnyOrder(1L, 8L, 9L);   // 负责人 1、报告人 8、团队管理员 9
    }

    @Test
    void 账号停用之后isActiveUser是假_查不到人也是假() {
        when(userMapper.selectById(8L)).thenReturn(user(8L, "小李", "DISABLED"));
        assertThat(service.isActiveUser(8L)).isFalse();

        when(userMapper.selectById(99L)).thenReturn(null);
        assertThat(service.isActiveUser(99L)).isFalse();

        when(userMapper.selectById(7L)).thenReturn(user(7L, "在职", "ACTIVE"));
        assertThat(service.isActiveUser(7L)).isTrue();
    }

    @Test
    void 查不到的人名就说未知_不拿id冒充名字() {
        when(userMapper.selectById(99L)).thenReturn(null);
        assertThat(service.nameOf(99L)).isEqualTo("未知");
        assertThat(service.nameOf(null)).isEqualTo("未知");
    }

    private TeamMember member(Long userId) {
        TeamMember m = new TeamMember();
        m.setUserId(userId);
        m.setTeamId(4L);
        return m;
    }
}
