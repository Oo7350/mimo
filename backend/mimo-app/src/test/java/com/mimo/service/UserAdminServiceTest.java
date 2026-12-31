package com.mimo.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.mimo.common.BusinessException;
import com.mimo.dto.UserAdminDTO.DeleteUserResult;
import com.mimo.entity.Notification;
import com.mimo.entity.Project;
import com.mimo.entity.Team;
import com.mimo.entity.TeamMember;
import com.mimo.entity.User;
import com.mimo.mapper.ActivityLogMapper;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.NotificationMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.ProjectMemberMapper;
import com.mimo.mapper.TeamMapper;
import com.mimo.mapper.TeamMemberMapper;
import com.mimo.mapper.UserEmailAccountMapper;
import com.mimo.mapper.UserLevelMapper;
import com.mimo.mapper.UserMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 账号生命周期（v2.22.38 / BUG-231）。
 *
 * <p>这些用例守的是"人能不能下线"这件事的边界：
 * 不能把自己锁在门外、不能把最后一个管理员停掉、不能把群主/项目负责人删掉、
 * 删除时该清的清、该留的留，而且每一步都要留下说法。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserAdminServiceTest {

    private static final Long OPERATOR = 1L;
    private static final Long TARGET = 9L;

    @Mock private UserMapper userMapper;
    @Mock private TeamMapper teamMapper;
    @Mock private TeamMemberMapper teamMemberMapper;
    @Mock private ProjectMapper projectMapper;
    @Mock private ProjectMemberMapper projectMemberMapper;
    @Mock private IssueMapper issueMapper;
    @Mock private UserLevelMapper userLevelMapper;
    @Mock private UserEmailAccountMapper userEmailAccountMapper;
    @Mock private NotificationMapper notificationMapper;
    @Mock private ActivityLogMapper activityLogMapper;
    @Mock private NotificationService notificationService;
    @Mock private AccessControlService accessControlService;
    // v2.22.43：停用/删号时会联动作废他名下的待审变更申请（这里只用到"查到 0 条"这条路径）
    @Mock private com.mimo.mapper.IssueChangeRequestMapper issueChangeRequestMapper;
    @Mock private com.mimo.service.RoleService roleService;
    @Mock private PasswordEncoder passwordEncoder;

    /**
     * v2.22.39 补的：MyBatis-Plus 的 lambda 缓存（{@code TableInfoHelper}）是**静态**的，
     * 而本类里 `userMapper.update(null, new LambdaUpdateWrapper<User>()...)` 这类写法要用到它。
     * 以前全量跑时是别的测试类顺手把 TableInfo 初始化了，于是
     * `mvn test -Dtest=UserAdminServiceTest` **单独跑这一类会红**
     * （`MybatisPlus can not find lambda cache for this entity`）——
     * 一个"必须和别人一起跑才绿"的用例本身就是条坏尺子（改一行代码时你只会跑这一类）。
     * 这里显式初始化，让这一类单跑也绿。
     */
    @BeforeAll
    static void initTableInfo() {
        org.apache.ibatis.session.Configuration configuration =
                new org.apache.ibatis.session.Configuration();
        for (Class<?> type : List.of(com.mimo.entity.User.class, com.mimo.entity.Team.class,
                com.mimo.entity.TeamMember.class, com.mimo.entity.Project.class,
                com.mimo.entity.ProjectMember.class, com.mimo.entity.Notification.class)) {
            com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                    new org.apache.ibatis.builder.MapperBuilderAssistant(configuration, ""), type);
        }
    }

    private UserAdminService service() {
        return new UserAdminService(userMapper, teamMapper, teamMemberMapper, projectMapper,
                projectMemberMapper, issueMapper, userLevelMapper, userEmailAccountMapper,
                notificationMapper, activityLogMapper, notificationService, accessControlService,
                new ChangeRequestCleanupService(issueChangeRequestMapper, issueMapper, projectMapper,
                        teamMemberMapper, userMapper, roleService, notificationService,
                        new ActivityLogService(activityLogMapper, userMapper)),
                passwordEncoder);
    }

    private User user(Long id, String username, String status) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setEmail(username + "@mimo.dev");
        u.setRole("ROLE_MEMBER");
        u.setStatus(status);
        u.setPassword("$2a$10$hash");
        return u;
    }

    private void base() {
        when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, "张三", "ACTIVE"));
        when(userMapper.selectById(OPERATOR)).thenReturn(user(OPERATOR, "admin", "ACTIVE"));
        when(accessControlService.isSystemAdmin(OPERATOR)).thenReturn(true);
        when(accessControlService.isSystemAdmin(TARGET)).thenReturn(false);
        when(teamMapper.selectList(any())).thenReturn(List.of());
        when(projectMapper.selectList(any())).thenReturn(List.of());
        when(issueMapper.countOpenByAssigneeGlobal(TARGET)).thenReturn(0L);
        when(issueMapper.clearAssigneeOfOpenIssuesGlobal(TARGET)).thenReturn(0);
        when(teamMemberMapper.selectCount(any())).thenReturn(0L);
        when(projectMemberMapper.selectCount(any())).thenReturn(0L);
        when(teamMapper.selectCount(any())).thenReturn(0L);
        when(projectMapper.selectCount(any())).thenReturn(0L);
    }

    // ══════════════ 停用 ══════════════

    @Test
    void 停用要先看是不是自己() {
        base();
        assertThatThrownBy(() -> service().disable(OPERATOR, "手滑", OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不能停用自己");
        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void 停用会写状态_留审计_给当事人发通知() {
        base();
        service().disable(TARGET, "离职交接中", OPERATOR);

        verify(userMapper).update(any(), any());
        ArgumentCaptor<Notification> n = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService).create(n.capture());
        assertThat(n.getValue().getType()).isEqualTo("ACCOUNT_DISABLED");
        assertThat(n.getValue().getContent()).contains("离职交接中");
        verify(activityLogMapper).insert(any());
    }

    @Test
    void 重复停用要说清_不是静默成功() {
        base();
        when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, "张三", "DISABLED"));

        assertThatThrownBy(() -> service().disable(TARGET, null, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已经是停用状态");
    }

    /**
     * 最后一个可用的系统管理员不能被停用：这道门不拦的话，"我把最后一个管理员停了"
     * 之后**没有任何人**能改回来（包括自己），只能进数据库手工改。
     */
    @Test
    void 最后一个系统管理员不能被停用() {
        base();
        when(accessControlService.isSystemAdmin(TARGET)).thenReturn(true);
        when(userMapper.selectList(any())).thenReturn(List.of(user(TARGET, "张三", "ACTIVE")));

        assertThatThrownBy(() -> service().disable(TARGET, null, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("最后一个还能用的系统管理员");
        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void 还有别的管理员时_可以停用() {
        base();
        when(accessControlService.isSystemAdmin(TARGET)).thenReturn(true);
        when(userMapper.selectList(any())).thenReturn(List.of(
                user(TARGET, "张三", "ACTIVE"), user(OPERATOR, "admin", "ACTIVE")));

        service().disable(TARGET, null, OPERATOR);

        verify(userMapper).update(any(), any());
    }

    @Test
    void 恢复一个本来就正常的账号是409() {
        base();
        assertThatThrownBy(() -> service().enable(TARGET, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("本来就能登录");
    }

    @Test
    void 恢复会把状态和停用痕迹一起清掉() {
        base();
        when(userMapper.selectById(TARGET)).thenReturn(user(TARGET, "张三", "DISABLED"));

        service().enable(TARGET, OPERATOR);

        verify(userMapper).update(any(), any());
        verify(activityLogMapper).insert(any());
    }

    // ══════════════ 删除：三条前置 ══════════════

    @Test
    void 群主不能删_要说清是哪个团队() {
        base();
        Team t = new Team();
        t.setId(5L);
        t.setName("研发一队");
        when(teamMapper.selectList(any())).thenReturn(List.of(t));

        assertThatThrownBy(() -> service().delete(TARGET, true, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("研发一队")
                .hasMessageContaining("转交");
        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void 项目负责人不能删_要说清是哪个项目() {
        base();
        Project p = new Project();
        p.setId(7L);
        p.setName("移动端改版");
        when(projectMapper.selectList(any())).thenReturn(List.of(p));

        assertThatThrownBy(() -> service().delete(TARGET, true, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("移动端改版");
        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void 手上有活时不带force拒绝_而且一行数据都不动() {
        base();
        when(issueMapper.countOpenByAssigneeGlobal(TARGET)).thenReturn(3L);

        assertThatThrownBy(() -> service().delete(TARGET, false, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("3 个未完成的工作项");

        verify(issueMapper, never()).clearAssigneeOfOpenIssuesGlobal(anyLong());
        verify(teamMemberMapper, never()).delete(any());
        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void force删除会把活改派_把关系清掉_把账号打墓碑() {
        base();
        when(issueMapper.countOpenByAssigneeGlobal(TARGET)).thenReturn(2L);
        when(issueMapper.clearAssigneeOfOpenIssuesGlobal(TARGET)).thenReturn(2);
        when(teamMemberMapper.delete(any())).thenReturn(1);
        when(projectMemberMapper.delete(any())).thenReturn(2);

        DeleteUserResult r = service().delete(TARGET, true, OPERATOR);

        assertThat(r.getUnassignedIssueCount()).isEqualTo(2);
        assertThat(r.getRemovedTeamCount()).isEqualTo(1);
        assertThat(r.getRemovedProjectCount()).isEqualTo(2);
        assertThat(r.getKeptHistory()).isNotEmpty();  // 历史保留，得让用户知道
        verify(issueMapper).clearAssigneeOfOpenIssuesGlobal(TARGET);
        verify(teamMemberMapper).delete(any());
        verify(projectMemberMapper).delete(any());
        verify(notificationMapper).delete(any());
        verify(userMapper).deleteUserRoles(TARGET);
        verify(userMapper).update(any(), any());
        verify(activityLogMapper).insert(any());
    }

    @Test
    void 不能删自己_但会告诉用哪个入口() {
        base();
        assertThatThrownBy(() -> service().delete(OPERATOR, true, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("注销我的账号");
    }

    @Test
    void 自助注销要验密码() {
        base();
        when(passwordEncoder.matches("wrong", "$2a$10$hash")).thenReturn(false);

        assertThatThrownBy(() -> service().deleteSelf(TARGET, "wrong", false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("密码不正确");
        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void 自助注销走同一套前置规则() {
        base();
        when(passwordEncoder.matches("123456", "$2a$10$hash")).thenReturn(true);
        Team t = new Team();
        t.setId(5L);
        t.setName("研发一队");
        when(teamMapper.selectList(any())).thenReturn(List.of(t));

        assertThatThrownBy(() -> service().deleteSelf(TARGET, "123456", false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("研发一队");
    }

    // ══════════════ 管理范围 ══════════════

    @Test
    void 团队管理员管不到别的团队的人() {
        base();
        when(accessControlService.isSystemAdmin(OPERATOR)).thenReturn(false);
        TeamMember mine = new TeamMember();
        mine.setTeamId(3L);
        mine.setUserId(OPERATOR);
        when(teamMemberMapper.selectList(any())).thenReturn(List.of(mine));
        when(accessControlService.isTeamAdmin(OPERATOR, 3L)).thenReturn(true);
        when(teamMemberMapper.exists(any())).thenReturn(false);

        assertThatThrownBy(() -> service().disable(TARGET, null, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不在你管理的团队里");
    }

    /**
     * v2.22.38 实测出来的洞：团队管理员和系统管理员可能同在一个团队里，
     * 只按"同团队"放行的话，团队管理员就能停用**比他权限更大**的系统管理员。
     */
    @Test
    void 团队管理员不能停用系统管理员() {
        base();
        when(accessControlService.isSystemAdmin(OPERATOR)).thenReturn(false);
        when(accessControlService.isSystemAdmin(TARGET)).thenReturn(true);
        TeamMember mine = new TeamMember();
        mine.setTeamId(3L);
        mine.setUserId(OPERATOR);
        when(teamMemberMapper.selectList(any())).thenReturn(List.of(mine));
        when(accessControlService.isTeamAdmin(OPERATOR, 3L)).thenReturn(true);

        assertThatThrownBy(() -> service().disable(TARGET, "试试", OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("系统管理员只能由系统管理员");
        verify(userMapper, never()).update(any(), any());
    }

    @Test
    void 列表对系统管理员返回全部_对普通人是403() {
        base();
        IPage<User> page = new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(1, 20);
        page.setRecords(List.of(user(TARGET, "张三", "ACTIVE")));
        page.setTotal(1);
        when(userMapper.selectPage(any(), any())).thenReturn(page);

        Team team = new Team();
        team.setId(7L);
        team.setName("测试组");
        when(teamMapper.selectList(any())).thenReturn(List.of(team));
        var rows = service().list(null, null, 1, 20, OPERATOR).getRecords();
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getOwnedTeamCount()).isEqualTo(1);
        assertThat(rows.get(0).getOwnedTeams().get(0).id()).isEqualTo(7L);

        when(accessControlService.isSystemAdmin(OPERATOR)).thenReturn(false);
        when(teamMemberMapper.selectList(any())).thenReturn(List.of());
        assertThatThrownBy(() -> service().list(null, null, 1, 20, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("只有系统管理员或团队管理员");
    }

    // ══════════════ 离职交接（v2.22.39 / BUG-233） ══════════════

    private static final Long HEIR = 8L;

    @Test
    void 交接不能交给自己() {
        base();
        assertThatThrownBy(() -> service().handover(TARGET, TARGET, true, false, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不能把活交接给自己");
        verify(issueMapper, never()).reassignOpenIssuesGlobal(anyLong(), anyLong());
    }

    @Test
    void 不能把活交接给一个已停用的账号() {
        base();
        when(userMapper.selectById(HEIR)).thenReturn(user(HEIR, "李四", "DISABLED"));

        assertThatThrownBy(() -> service().handover(TARGET, HEIR, true, false, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已被停用，不能接手工作项");
        verify(issueMapper, never()).reassignOpenIssuesGlobal(anyLong(), anyLong());
    }

    @Test
    void 交接会把未完成工作项转过去_并把接手人补进项目_两边各一条通知() {
        base();
        when(userMapper.selectById(HEIR)).thenReturn(user(HEIR, "李四", "ACTIVE"));
        when(issueMapper.openProjectIdsOfAssignee(TARGET)).thenReturn(List.of(50L));
        Project project = new Project();
        project.setId(50L);
        project.setName("移动端改版");
        when(projectMapper.selectById(50L)).thenReturn(project);
        when(projectMemberMapper.exists(any())).thenReturn(false);
        when(issueMapper.reassignOpenIssuesGlobal(TARGET, HEIR)).thenReturn(3);

        com.mimo.dto.UserAdminDTO.HandoverResult r =
                service().handover(TARGET, HEIR, true, false, OPERATOR);

        assertThat(r.getMovedIssueCount()).isEqualTo(3);
        assertThat(r.getAddedProjectCount()).isEqualTo(1);
        assertThat(r.getProjectNames()).containsExactly("移动端改版");
        // 接手人必须真的被加进项目，否则他连那些卡都看不到（v2.22.37 起按成员表放行）
        verify(projectMemberMapper).insert(any(com.mimo.entity.ProjectMember.class));
        // 交接这件事必须留痕：谁、交给谁、多少个
        verify(activityLogMapper).insert(any(com.mimo.entity.ActivityLog.class));
        // 双方各一条通知（交接不通知，等于让原负责人继续以为活还在自己手上）
        ArgumentCaptor<Notification> n = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService, org.mockito.Mockito.times(3)).create(n.capture());
        assertThat(n.getAllValues()).extracting(Notification::getType)
                .contains("HANDOVER_GIVEN", "HANDOVER_RECEIVED", "PROJECT_MEMBER_ADDED");
    }

    @Test
    void 交接时接手人已经在项目里就不再重复加_也不重复通知() {
        base();
        when(userMapper.selectById(HEIR)).thenReturn(user(HEIR, "李四", "ACTIVE"));
        when(issueMapper.openProjectIdsOfAssignee(TARGET)).thenReturn(List.of(50L));
        Project project = new Project();
        project.setId(50L);
        project.setName("移动端改版");
        when(projectMapper.selectById(50L)).thenReturn(project);
        when(projectMemberMapper.exists(any())).thenReturn(true);
        when(issueMapper.reassignOpenIssuesGlobal(TARGET, HEIR)).thenReturn(2);

        com.mimo.dto.UserAdminDTO.HandoverResult r =
                service().handover(TARGET, HEIR, true, false, OPERATOR);

        assertThat(r.getAddedProjectCount()).isZero();
        verify(projectMemberMapper, never()).insert(any(com.mimo.entity.ProjectMember.class));
        ArgumentCaptor<Notification> n = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService, org.mockito.Mockito.times(2)).create(n.capture());
    }

    @Test
    void 交接范围外的人不许动() {
        base();
        when(accessControlService.isSystemAdmin(OPERATOR)).thenReturn(false);
        when(teamMemberMapper.selectList(any())).thenReturn(List.of());
        when(userMapper.selectById(HEIR)).thenReturn(user(HEIR, "李四", "ACTIVE"));

        assertThatThrownBy(() -> service().handover(TARGET, HEIR, true, false, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("只有系统管理员或团队管理员能管理账号");
    }
}
