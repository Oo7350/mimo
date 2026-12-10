package com.mimo.service;

import com.mimo.common.BusinessException;
import com.mimo.dto.ProjectDTO.ProjectVO;
import com.mimo.entity.Issue;
import com.mimo.entity.Project;
import com.mimo.entity.ProjectMember;
import com.mimo.entity.TeamMember;
import com.mimo.mapper.ActivityLogMapper;
import com.mimo.mapper.BoardColumnMapper;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.ProjectMemberMapper;
import com.mimo.mapper.ReportMapper;
import com.mimo.mapper.SprintMapper;
import com.mimo.mapper.TeamMapper;
import com.mimo.mapper.TeamMemberMapper;
import com.mimo.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * v2.22.37「项目级可见性」：能不能进一个项目，从"团队成员"改成"项目成员"。
 *
 * <p>为什么要改：v2.22.35 补了「移除项目成员」，但访问控制还按团队算 ——
 * 于是**移除这个动作不产生任何实际效果**，被移除的人照样能进项目、照样能被指派。
 * 两套口径里只能留一套，留下 `project_members`（它才是"这个项目里都有谁"的答案）。
 *
 * <p>这三类人必须永远放行，否则会把自己锁在门外：
 * 系统管理员（救火）、项目负责人（`projects.owner_id`）、团队管理员（要管这个团队的所有项目）。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProjectVisibilityTest {

    private static final Long PROJECT_ID = 7L;
    private static final Long TEAM_ID = 3L;
    private static final Long OWNER_ID = 1L;
    private static final Long MEMBER_ID = 9L;

    @Mock private ProjectMapper projectMapper;
    @Mock private ProjectMemberMapper projectMemberMapper;
    @Mock private IssueMapper issueMapper;
    @Mock private UserMapper userMapper;
    @Mock private TeamMemberMapper teamMemberMapper;
    @Mock private BoardColumnMapper boardColumnMapper;
    @Mock private TeamMapper teamMapper;
    @Mock private ActivityLogMapper activityLogMapper;
    @Mock private ActivityLogService activityLogService;
    @Mock private ReportMapper reportMapper;
    @Mock private SprintMapper sprintMapper;
    @Mock private TeamService teamService;
    @Mock private AccessControlService accessControlService;

    private ProjectAccessService access() {
        return new ProjectAccessService(projectMapper, projectMemberMapper, issueMapper,
                userMapper, teamService, accessControlService);
    }

    private ProjectService projectService() {
        return new ProjectService(projectMapper, projectMemberMapper, teamMemberMapper,
                boardColumnMapper, userMapper, teamMapper, activityLogMapper, activityLogService,
                issueMapper, reportMapper, sprintMapper, null, null,
                accessControlService);
    }

    private Project project(Long id, Long ownerId) {
        Project p = new Project();
        p.setId(id);
        p.setName("项目" + id);
        p.setTeamId(TEAM_ID);
        p.setOwnerId(ownerId);
        return p;
    }

    private ProjectMember projectMember(Long projectId, Long userId, String role) {
        ProjectMember pm = new ProjectMember();
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }

    /** 默认场景：他在**团队里**（isTeamMember=true），但**不在**项目成员表 —— 这正是"被移除之后"的状态 */
    private void base() {
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(project(PROJECT_ID, OWNER_ID));
        when(accessControlService.isSystemAdmin(any())).thenReturn(false);
        when(teamService.isTeamAdmin(anyLong(), anyLong())).thenReturn(false);
        when(teamService.isTeamMember(anyLong(), anyLong())).thenReturn(true);
        when(projectMemberMapper.selectCount(any())).thenReturn(0L);
    }

    // ══════════════ 核心：口径确实是 project_members ══════════════

    @Test
    void 团队成员但不在项目成员表里_进不了这个项目() {
        base();

        assertThatThrownBy(() -> access().requireProject(PROJECT_ID, MEMBER_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还不是这个项目的成员");

        assertThat(access().canAccessProject(PROJECT_ID, MEMBER_ID)).isFalse();
        assertThat(access().isProjectMember(PROJECT_ID, MEMBER_ID)).isFalse();
    }

    @Test
    void 在项目成员表里_就能进() {
        base();
        when(projectMemberMapper.selectCount(any())).thenReturn(1L);

        assertThat(access().requireProject(PROJECT_ID, MEMBER_ID).getId()).isEqualTo(PROJECT_ID);
        assertThat(access().canAccessProject(PROJECT_ID, MEMBER_ID)).isTrue();
        assertThat(access().isProjectMember(PROJECT_ID, MEMBER_ID)).isTrue();
    }

    /** 这是上一轮「移除成员」能有意义的**唯一**原因：移除之后他要被挡在外面 */
    @Test
    void 被移出项目之后_连工作项也读不到() {
        base();
        Issue issue = new Issue();
        issue.setId(42L);
        issue.setProjectId(PROJECT_ID);
        when(issueMapper.selectById(42L)).thenReturn(issue);

        assertThatThrownBy(() -> access().requireIssue(42L, MEMBER_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还不是这个项目的成员");
    }

    // ══════════════ 三个必须放行的人 ══════════════

    @Test
    void 系统管理员哪怕不在成员表里也能进() {
        base();
        when(accessControlService.isSystemAdmin(MEMBER_ID)).thenReturn(true);

        assertThat(access().requireProject(PROJECT_ID, MEMBER_ID).getId()).isEqualTo(PROJECT_ID);
    }

    @Test
    void 项目负责人哪怕不在成员表里也能进() {
        base();

        assertThat(access().requireProject(PROJECT_ID, OWNER_ID).getId()).isEqualTo(PROJECT_ID);
        assertThat(access().canAccessProject(PROJECT_ID, OWNER_ID)).isTrue();
    }

    @Test
    void 团队管理员哪怕不在成员表里也能进() {
        base();
        when(teamService.isTeamAdmin(TEAM_ID, MEMBER_ID)).thenReturn(true);

        assertThat(access().requireProject(PROJECT_ID, MEMBER_ID).getId()).isEqualTo(PROJECT_ID);
    }

    @Test
    void 项目不存在时是404而不是403() {
        when(projectMapper.selectById(404L)).thenReturn(null);

        assertThatThrownBy(() -> access().requireProject(404L, MEMBER_ID))
                .isInstanceOf(BusinessException.class);
        assertThat(access().canAccessProject(404L, MEMBER_ID)).isFalse();
    }

    // ══════════════ 项目列表：看得见 = 点得进 ══════════════

    /**
     * 列表口径必须跟上，否则被移出项目的人**在项目列表里还看得见它**、点进去 403 ——
     * 界面在撒谎。这是这一轮最容易被漏掉的一半。
     */
    @Test
    void 项目列表只列出我是成员的项目_团队里别的项目不出现() {
        TeamMember tm = new TeamMember();
        tm.setTeamId(TEAM_ID);
        tm.setUserId(MEMBER_ID);
        when(teamMemberMapper.selectList(any())).thenReturn(List.of(tm));
        when(accessControlService.isSystemAdmin(MEMBER_ID)).thenReturn(false);
        when(teamService.isTeamAdmin(anyLong(), anyLong())).thenReturn(false);

        when(projectMapper.selectList(any())).thenReturn(List.of(
                project(PROJECT_ID, OWNER_ID),
                project(8L, OWNER_ID)));
        when(projectMemberMapper.selectList(any()))
                .thenReturn(List.of(projectMember(PROJECT_ID, MEMBER_ID, "ROLE_MEMBER")));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of());
        when(teamMapper.selectBatchIds(any())).thenReturn(List.of());

        List<ProjectVO> visible = projectService().listByUser(MEMBER_ID);

        assertThat(visible).extracting(ProjectVO::getId).containsExactly(PROJECT_ID);
    }

    /** 团队管理员不该因为不在成员表里就看不到本团队的项目 —— 他要管 */
    @Test
    void 项目列表对团队管理员放行() {
        TeamMember tm = new TeamMember();
        tm.setTeamId(TEAM_ID);
        tm.setUserId(MEMBER_ID);
        when(teamMemberMapper.selectList(any())).thenReturn(List.of(tm));
        when(accessControlService.isSystemAdmin(MEMBER_ID)).thenReturn(false);
        when(accessControlService.isTeamAdmin(any(), any())).thenReturn(true);
        when(projectMapper.selectList(any())).thenReturn(List.of(project(PROJECT_ID, OWNER_ID)));
        when(projectMemberMapper.selectList(any())).thenReturn(List.of());
        when(userMapper.selectBatchIds(any())).thenReturn(List.of());
        when(teamMapper.selectBatchIds(any())).thenReturn(List.of());

        assertThat(projectService().listByUser(MEMBER_ID)).hasSize(1);
    }
}
