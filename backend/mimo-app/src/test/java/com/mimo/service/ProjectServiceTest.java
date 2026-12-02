package com.mimo.service;

import com.mimo.dto.ProjectDTO.ProjectVO;
import com.mimo.entity.Project;
import com.mimo.entity.Team;
import com.mimo.entity.TeamMember;
import com.mimo.entity.User;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 项目列表的**查询次数**回归（v2.22.10）。
 *
 * <p>这一组用例不是验业务，是钉住"列表别退化成 N+1"：改之前 `listByUser` 里
 * `stream().map(this::toVO)` 每个项目各查一次 users、一次 teams，7 个项目 = 14 条单行查询；
 * 改之后不管多少个项目，这两张表各只查一次（`selectBatchIds`）。</p>
 */
@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private ProjectMemberMapper projectMemberMapper;
    @Mock
    private TeamMemberMapper teamMemberMapper;
    @Mock
    private BoardColumnMapper boardColumnMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private TeamMapper teamMapper;
    @Mock
    private ActivityLogMapper activityLogMapper;
    @Mock
    private ActivityLogService activityLogService;
    @Mock
    private IssueMapper issueMapper;
    @Mock
    private ReportMapper reportMapper;
    @Mock
    private SprintMapper sprintMapper;
    @Mock
    private WorkflowService workflowService;

    @Test
    void listByUserFetchesOwnersAndTeamsOnceForAllProjects() {
        when(teamMemberMapper.selectList(any())).thenReturn(List.of(teamMember(1L), teamMember(2L)));
        when(projectMapper.selectList(any())).thenReturn(List.of(
                project(10L, "甲项目", 100L, 1L),
                project(11L, "乙项目", 101L, 1L),
                project(12L, "丙项目", 100L, 2L)));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(100L, "alice"), user(101L, "bob")));
        when(teamMapper.selectBatchIds(any())).thenReturn(List.of(team(1L, "一队"), team(2L, "二队")));

        List<ProjectVO> result = service().listByUser(7L);

        assertThat(result).hasSize(3);
        assertThat(result.get(0).getOwnerName()).isEqualTo("alice");
        assertThat(result.get(1).getOwnerName()).isEqualTo("bob");
        assertThat(result.get(2).getTeamName()).isEqualTo("二队");

        // 三个项目、两个负责人、两个团队：批量各一次，绝不逐个查
        verify(userMapper, times(1)).selectBatchIds(any());
        verify(teamMapper, times(1)).selectBatchIds(any());
        verify(userMapper, never()).selectById(any());
        verify(teamMapper, never()).selectById(any());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<Long>> ownerIds = ArgumentCaptor.forClass(Set.class);
        verify(userMapper).selectBatchIds(ownerIds.capture());
        assertThat(ownerIds.getValue()).containsExactlyInAnyOrder(100L, 101L);
    }

    @Test
    void listByTeamKeepsTeamNameEmptyWhenTeamIsGone() {
        when(projectMapper.selectList(any())).thenReturn(List.of(project(10L, "孤儿项目", 100L, 9L)));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(100L, "alice")));
        when(teamMapper.selectBatchIds(any())).thenReturn(List.of());

        List<ProjectVO> result = service().listByTeam(9L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getOwnerName()).isEqualTo("alice");
        assertThat(result.get(0).getTeamName()).isEmpty();
    }

    private ProjectService service() {
        return new ProjectService(projectMapper, projectMemberMapper, teamMemberMapper,
                boardColumnMapper, userMapper, teamMapper, activityLogMapper, activityLogService,
                issueMapper, reportMapper, sprintMapper, workflowService);
    }

    private TeamMember teamMember(Long teamId) {
        TeamMember member = new TeamMember();
        member.setTeamId(teamId);
        member.setUserId(7L);
        member.setRole("ROLE_MEMBER");
        return member;
    }

    private Project project(Long id, String name, Long ownerId, Long teamId) {
        Project project = new Project();
        project.setId(id);
        project.setName(name);
        project.setKey("P" + id);
        project.setOwnerId(ownerId);
        project.setTeamId(teamId);
        return project;
    }

    private User user(Long id, String username) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        return user;
    }

    private Team team(Long id, String name) {
        Team team = new Team();
        team.setId(id);
        team.setName(name);
        return team;
    }
}
