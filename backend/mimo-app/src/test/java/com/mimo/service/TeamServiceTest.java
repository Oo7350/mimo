package com.mimo.service;

import com.mimo.common.BusinessException;
import com.mimo.entity.Project;
import com.mimo.dto.TeamPresenceVO;
import com.mimo.entity.Team;
import com.mimo.entity.TeamMember;
import com.mimo.entity.User;
import com.mimo.mapper.ActivityLogMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.ProjectMemberMapper;
import com.mimo.mapper.TeamMapper;
import com.mimo.mapper.TeamMemberMapper;
import com.mimo.mapper.UserLevelMapper;
import com.mimo.mapper.UserMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * KNOWN-005 回归：删团队只删 teams/team_members 时，团队下的项目会变成孤儿——
 * 项目列表按团队过滤，这些项目谁都看不见也删不掉。删除团队必须连带清掉项目。
 */
@ExtendWith(MockitoExtension.class)
class TeamServiceTest {

    @Mock private TeamMapper teamMapper;
    @Mock private TeamMemberMapper teamMemberMapper;
    @Mock private UserMapper userMapper;
    @Mock private ActivityLogMapper activityLogMapper;
    @Mock private ActivityLogService activityLogService;
    @Mock private UserLevelMapper userLevelMapper;
    @Mock private ProjectMapper projectMapper;
    @Mock private ProjectMemberMapper projectMemberMapper;
    @Mock private ProjectService projectService;
    @Mock private RoleService roleService;
    @Mock private WebSocketService webSocketService;
    @Mock private NotificationService notificationService;

    private final PresenceService presenceService = new PresenceService();

    private TeamService service() {
        return new TeamService(teamMapper, teamMemberMapper, userMapper, activityLogMapper,
                activityLogService, notificationService, userLevelMapper, projectMapper, projectMemberMapper,
                projectService,
                new AccessControlService(roleService, userMapper, teamMemberMapper),
                presenceService, webSocketService);
    }

    private User adminUser(long id) {
        User u = new User();
        u.setId(id);
        u.setUsername("sysadmin");
        u.setRole("ROLE_ADMIN");
        u.setStatus("ACTIVE");
        return u;
    }

    private Team teamOwnedBy(long ownerId) {
        Team team = new Team();
        team.setId(7L);
        team.setName("研发一队");
        team.setOwnerId(ownerId);
        return team;
    }

    private Project project(long id) {
        Project p = new Project();
        p.setId(id);
        p.setTeamId(7L);
        p.setName("Mimo-" + id);
        return p;
    }

    @Test
    void delegatedTransferNotifiesBothOwnersAndKeepsOperatorInAudit() {
        Team team = teamOwnedBy(1L);
        when(teamMapper.lockById(7L)).thenReturn(team);
        when(userMapper.selectById(2L)).thenReturn(adminUser(2L));
        when(userMapper.selectById(3L)).thenReturn(adminUser(3L));
        TeamMember next = new TeamMember();
        next.setRole("ROLE_MEMBER");
        when(teamMemberMapper.selectOne(any())).thenReturn(next);

        service().transferOwner(7L, 2L, 3L, 1L);

        assertThat(team.getOwnerId()).isEqualTo(3L);
        assertThat(next.getRole()).isEqualTo("ROLE_ADMIN");
        verify(activityLogService).save(org.mockito.ArgumentMatchers.argThat(log -> log.getUserId().equals(2L)));
        var notices = org.mockito.ArgumentCaptor.forClass(com.mimo.entity.Notification.class);
        verify(notificationService, times(2)).create(notices.capture());
        assertThat(notices.getAllValues()).extracting("userId").containsExactlyInAnyOrder(1L, 3L);
        verify(webSocketService).teamOwnerChanged(7L);
    }

    @Test
    void staleConfirmationAndDuplicateTransferHaveNoSideEffects() {
        when(teamMapper.lockById(7L)).thenReturn(teamOwnedBy(1L));
        when(userMapper.selectById(2L)).thenReturn(adminUser(2L));
        assertThatThrownBy(() -> service().transferOwner(7L, 2L, 3L, 4L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("群主已变更");
        assertThatThrownBy(() -> service().transferOwner(7L, 2L, 1L, null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("已经是群主");
        verify(teamMapper, never()).updateById(any(Team.class));
        org.mockito.Mockito.verifyNoInteractions(notificationService, activityLogService, webSocketService);
    }

    @Test
    void ownerMustTransferBeforeRemovalOrDemotion() {
        when(teamMapper.lockById(7L)).thenReturn(teamOwnedBy(1L));
        when(userMapper.selectById(2L)).thenReturn(adminUser(2L));
        assertThatThrownBy(() -> service().removeMember(7L, 1L, 2L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("先转让群主");
        assertThatThrownBy(() -> service().setMemberRole(7L, 1L, 2L, "ROLE_MEMBER"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("先转让群主");
        verify(teamMemberMapper, never()).delete(any());
    }

    @Test
    void deleteTeamShouldAlsoDeleteItsProjects() {
        when(teamMapper.lockById(7L)).thenReturn(teamOwnedBy(1L));
        User owner = new User();
        owner.setId(1L);
        owner.setUsername("owner");
        when(userMapper.selectById(1L)).thenReturn(owner);
        when(projectMapper.selectList(any())).thenReturn(List.of(project(11L), project(12L)));

        service().deleteTeam(7L, 1L);

        // 两个项目各自被级联删除，之后才删成员关系和团队本身
        verify(projectService, times(2)).deleteProject(anyLong(), any());
        verify(projectService).deleteProject(11L, 1L);
        verify(projectService).deleteProject(12L, 1L);
        verify(teamMemberMapper).delete(any());
        verify(teamMapper).deleteById(7L);
    }

    @Test
    void deleteTeamWithoutProjectsShouldNotTouchProjectService() {
        when(teamMapper.lockById(7L)).thenReturn(teamOwnedBy(1L));
        when(userMapper.selectById(1L)).thenReturn(null);
        when(projectMapper.selectList(any())).thenReturn(List.of());

        service().deleteTeam(7L, 1L);

        verify(projectService, never()).deleteProject(anyLong(), any());
        verify(teamMapper).deleteById(7L);
    }

    @Test
    void onlyOwnerOrSystemAdminCanDeleteTeam() {
        when(teamMapper.lockById(7L)).thenReturn(teamOwnedBy(1L));

        assertThatThrownBy(() -> service().deleteTeam(7L, 2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("只有群主或系统管理员");

        // 非所有者连项目都不该碰
        verify(projectService, never()).deleteProject(anyLong(), any());
        verify(teamMapper, never()).deleteById(anyLong());
    }

    /**
     * v2.22.38：群主离职/被停用之后，团队不能变成"谁都动不了"的孤岛。
     * 系统管理员必须能兜底接管 —— 这正是"删账号先说'先转交团队'"那条规则的前提。
     */
    @Test
    void systemAdminCanTakeOverTeamHeDoesNotOwn() {
        when(teamMapper.lockById(7L)).thenReturn(teamOwnedBy(1L));
        // 旧字段 ROLE_ADMIN 就能短路成"系统管理员"，不必再去查 RBAC 两张表
        when(userMapper.selectById(2L)).thenReturn(adminUser(2L));
        when(projectMapper.selectList(any())).thenReturn(List.of());

        assertThatCode(() -> service().deleteTeam(7L, 2L)).doesNotThrowAnyException();
        verify(teamMapper).deleteById(7L);
    }

    @Test
    void deleteTeamShouldRejectMissingTeam() {
        when(teamMapper.lockById(404L)).thenReturn(null);

        assertThatThrownBy(() -> service().deleteTeam(404L, 1L))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("在线人数只算真连着的，不会拿成员总数冒充")
    void presenceCountsOnlyConnectedMembers() {
        TeamMember m1 = new TeamMember();
        m1.setTeamId(7L);
        m1.setUserId(100L);
        TeamMember m2 = new TeamMember();
        m2.setTeamId(7L);
        m2.setUserId(200L);
        when(teamMemberMapper.selectList(any())).thenReturn(List.of(m1, m2));

        presenceService.connect("s-100", 100L);

        TeamPresenceVO vo = service().getPresence(7L);
        assertThat(vo.getTotalMembers()).isEqualTo(2);
        assertThat(vo.getOnlineCount()).isEqualTo(1);
        assertThat(vo.getOnlineUserIds()).containsExactly(100L);
    }
}