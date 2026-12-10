package com.mimo.service;

import com.mimo.common.BusinessException;
import com.mimo.entity.Issue;
import com.mimo.entity.Project;
import com.mimo.entity.User;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.ProjectMemberMapper;
import com.mimo.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProjectAccessServiceTest {

    @Mock private ProjectMemberMapper projectMemberMapper;
    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private IssueMapper issueMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private TeamService teamService;
    @Mock
    private RoleService roleService;
    @Mock
    private com.mimo.mapper.TeamMemberMapper teamMemberMapper;

    /** 默认：都是普通成员、都不在成员表里 —— 各测试再按需覆盖 */
    @BeforeEach
    void baseStubs() {
        when(projectMapper.selectById(7L)).thenReturn(project());
        when(userMapper.selectById(any())).thenReturn(user("ROLE_MEMBER"));
        when(teamService.isTeamMember(anyLong(), anyLong())).thenReturn(false);
        when(teamService.isTeamAdmin(anyLong(), anyLong())).thenReturn(false);
    }

    @Test
    void shouldRejectUserOutsideProjectTeam() {
        when(projectMapper.selectById(7L)).thenReturn(project());
        when(userMapper.selectById(9L)).thenReturn(user("ROLE_MEMBER"));
        when(teamService.isTeamMember(3L, 9L)).thenReturn(false);
        when(teamService.isTeamAdmin(3L, 9L)).thenReturn(false);

        assertThatThrownBy(() -> service().requireProject(7L, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("无权");
    }

    @Test
    void shouldAllowSystemAdminOutsideTeam() {
        when(projectMapper.selectById(7L)).thenReturn(project());
        when(userMapper.selectById(9L)).thenReturn(user("ROLE_ADMIN"));

        Project result = service().requireProject(7L, 9L);

        assertThat(result.getId()).isEqualTo(7L);
    }

    @Test
    void shouldCheckIssueProjectAccess() {
        Issue issue = new Issue();
        issue.setId(42L);
        issue.setProjectId(7L);
        when(issueMapper.selectById(42L)).thenReturn(issue);
        when(projectMapper.selectById(7L)).thenReturn(project());
        when(userMapper.selectById(9L)).thenReturn(user("ROLE_MEMBER"));
        when(teamService.isTeamMember(3L, 9L)).thenReturn(true);
        // v2.22.37：光在团队里不够了 —— 还得是这个项目的成员（口径见 ProjectVisibilityTest）
        when(projectMemberMapper.selectCount(any())).thenReturn(1L);

        assertThat(service().requireIssue(42L, 9L).getId()).isEqualTo(42L);
    }

    /**
     * v2.22.37 的反向用例：在团队里、但**不在**项目成员表 —— 也就是"被移出项目"之后的状态。
     * 以前这里能进（因为口径是团队成员），于是「移除成员」毫无效果。
     */
    @Test
    void shouldRejectTeamMemberWhoIsNotProjectMember() {
        when(projectMapper.selectById(7L)).thenReturn(project());
        when(userMapper.selectById(9L)).thenReturn(user("ROLE_MEMBER"));
        when(teamService.isTeamMember(3L, 9L)).thenReturn(true);
        when(projectMemberMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service().requireProject(7L, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还不是这个项目的成员");
        assertThat(service().canAccessProject(7L, 9L)).isFalse();
    }

    /**
     * BUG-115 / BUG-117：各 Controller/Service 以前自己写 teamService.isTeamMember(...)，
     * 把管理员挡在门外。这三个判定方法是唯一口径，下面几条锁住它们。
     */
    @Test
    void canAccessProjectAllowsSystemAdminOutsideTeam() {
        when(projectMapper.selectById(7L)).thenReturn(project());
        when(userMapper.selectById(9L)).thenReturn(user("ROLE_ADMIN"));
        when(teamService.isTeamMember(3L, 9L)).thenReturn(false);
        when(teamService.isTeamAdmin(3L, 9L)).thenReturn(false);

        assertThat(service().canAccessProject(7L, 9L)).isTrue();
    }

    @Test
    void canAccessProjectAllowsTeamAdminWhoIsNotMember() {
        when(projectMapper.selectById(7L)).thenReturn(project());
        when(userMapper.selectById(9L)).thenReturn(user("ROLE_MEMBER"));
        when(teamService.isTeamMember(3L, 9L)).thenReturn(false);
        when(teamService.isTeamAdmin(3L, 9L)).thenReturn(true);

        assertThat(service().canAccessProject(7L, 9L)).isTrue();
    }

    @Test
    void canAccessProjectRejectsOutsider() {
        when(projectMapper.selectById(7L)).thenReturn(project());
        when(userMapper.selectById(9L)).thenReturn(user("ROLE_MEMBER"));
        when(teamService.isTeamMember(3L, 9L)).thenReturn(false);
        when(teamService.isTeamAdmin(3L, 9L)).thenReturn(false);

        assertThat(service().canAccessProject(7L, 9L)).isFalse();
    }

    @Test
    void canAccessProjectIsFalseWhenProjectMissing() {
        when(projectMapper.selectById(7L)).thenReturn(null);

        assertThat(service().canAccessProject(7L, 9L)).isFalse();
    }

    @Test
    void canAccessTeamFollowsSameRule() {
        when(userMapper.selectById(9L)).thenReturn(user("ROLE_MEMBER"));
        when(teamService.isTeamMember(3L, 9L)).thenReturn(false);
        when(teamService.isTeamAdmin(3L, 9L)).thenReturn(false);
        assertThat(service().canAccessTeam(3L, 9L)).isFalse();

        when(teamService.isTeamMember(3L, 9L)).thenReturn(true);
        assertThat(service().canAccessTeam(3L, 9L)).isTrue();
    }

    @Test
    void canManageProjectRequiresManagementLevel() {
        Project owned = project();
        owned.setOwnerId(9L);
        when(projectMapper.selectById(7L)).thenReturn(owned);
        when(userMapper.selectById(9L)).thenReturn(user("ROLE_MEMBER"));
        when(teamService.isTeamMember(3L, 9L)).thenReturn(true);
        when(teamService.isTeamAdmin(3L, 9L)).thenReturn(false);
        // 项目负责人能管，但只是普通成员时不能管别人的项目
        assertThat(service().canManageProject(7L, 9L)).isTrue();

        when(userMapper.selectById(10L)).thenReturn(user("ROLE_MEMBER"));
        when(teamService.isTeamMember(3L, 10L)).thenReturn(true);
        assertThat(service().canManageProject(7L, 10L)).isFalse();

        when(userMapper.selectById(11L)).thenReturn(user("ROLE_MEMBER"));
        when(teamService.isTeamAdmin(3L, 11L)).thenReturn(true);
        assertThat(service().canManageProject(7L, 11L)).isTrue();
    }

    /**
     * BUG-217：`DELETE /issues/{id}` 以前只要求"能进这个项目"，团队里任何人都能删别人的卡，
     * 而审批页的说明还写着"删任务不会直接生效"。下面四条锁住新口径：
     * 负责人 / 创建人 / 项目负责人 / 团队管理员可删，别的普通成员不行。
     */
    @Test
    void canDeleteIssueAllowsAssignee() {
        when(projectMemberMapper.selectCount(any())).thenReturn(1L);
        Issue issue = issue(100L, 900L);
        when(projectMapper.selectById(7L)).thenReturn(project());
        when(teamService.isTeamMember(3L, 100L)).thenReturn(true);

        service().requireCanDeleteIssue(issue, 100L);
    }

    @Test
    void canDeleteIssueAllowsReporter() {
        // v2.22.37：能进项目这件事现在看 project_members
        when(projectMemberMapper.selectCount(any())).thenReturn(1L);
        Issue issue = issue(900L, 100L);
        when(projectMapper.selectById(7L)).thenReturn(project());
        when(teamService.isTeamMember(3L, 100L)).thenReturn(true);

        service().requireCanDeleteIssue(issue, 100L);
    }

    @Test
    void canDeleteIssueAllowsProjectOwnerWhoIsNotAssignee() {
        Project owned = project();
        owned.setOwnerId(100L);
        when(projectMapper.selectById(7L)).thenReturn(owned);
        when(teamService.isTeamMember(3L, 100L)).thenReturn(true);
        when(teamService.isTeamAdmin(3L, 100L)).thenReturn(false);

        service().requireCanDeleteIssue(issue(900L, 901L), 100L);
    }

    @Test
    void canDeleteIssueRejectsPlainTeammate() {
        when(projectMapper.selectById(7L)).thenReturn(project());
        when(teamService.isTeamMember(3L, 100L)).thenReturn(true);
        when(teamService.isTeamAdmin(3L, 100L)).thenReturn(false);
        // 他能进这个项目（是项目成员），但既不是负责人/创建人也不是管理员 —— 才是这条用例要测的
        when(projectMemberMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service().requireCanDeleteIssue(issue(900L, 901L), 100L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("负责人、创建人或管理员");
    }

    private Issue issue(Long assigneeId, Long reporterId) {
        Issue issue = new Issue();
        issue.setId(42L);
        issue.setProjectId(7L);
        issue.setAssigneeId(assigneeId);
        issue.setReporterId(reporterId);
        return issue;
    }

    private ProjectAccessService service() {
        return new ProjectAccessService(projectMapper, projectMemberMapper, issueMapper, userMapper, teamService,
                new AccessControlService(roleService, userMapper, teamMemberMapper));
    }

    private Project project() {
        Project project = new Project();
        project.setId(7L);
        project.setTeamId(3L);
        return project;
    }

    private User user(String role) {
        User user = new User();
        user.setId(9L);
        user.setRole(role);
        return user;
    }
}
