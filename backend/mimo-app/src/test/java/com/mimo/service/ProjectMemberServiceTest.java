package com.mimo.service;

import com.mimo.common.BusinessException;
import com.mimo.dto.ProjectDTO.MemberVO;
import com.mimo.entity.ActivityLog;
import com.mimo.entity.Notification;
import com.mimo.entity.Project;
import com.mimo.entity.ProjectMember;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 项目成员闭环（v2.22.35）。
 *
 * <p>这里守的是界面上的那几句话能不能兑现：
 * <ul>
 *   <li>「他手上还有 N 个未完成工作项」—— N 必须是真的，不然用户是按假数字做的决定；</li>
 *   <li>「强制移除后这些工作项会变成未指派」—— 必须真的改，而且要说清改了几条；</li>
 *   <li>「项目负责人不能移除/降级」—— 不能让人绕开"转交项目"这条路；</li>
 *   <li>加人/移除/改角色都要给对方一条通知、留一条操作日志 —— 否则"谁干的"永远查不到。</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProjectMemberServiceTest {

    @Mock private ProjectMapper projectMapper;
    @Mock private ProjectMemberMapper projectMemberMapper;
    @Mock private TeamMemberMapper teamMemberMapper;
    @Mock private BoardColumnMapper boardColumnMapper;
    @Mock private UserMapper userMapper;
    @Mock private TeamMapper teamMapper;
    @Mock private ActivityLogMapper activityLogMapper;
    @Mock private ActivityLogService activityLogService;
    @Mock private IssueMapper issueMapper;
    @Mock private ReportMapper reportMapper;
    @Mock private SprintMapper sprintMapper;
    @Mock private WorkflowService workflowService;
    @Mock private NotificationService notificationService;

    @InjectMocks private ProjectService projectService;

    private Project project(long id, long ownerId, long teamId) {
        Project p = new Project();
        p.setId(id);
        p.setName("演示项目");
        p.setKey("DEMO");
        p.setOwnerId(ownerId);
        p.setTeamId(teamId);
        return p;
    }

    private ProjectMember member(long projectId, long userId, String role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(projectId * 100 + userId);
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }

    private User user(long id, String name) {
        User u = new User();
        u.setId(id);
        u.setUsername(name);
        return u;
    }

    @Test
    void 移除成员时手上还有活就拒绝_并把数量说清楚() {
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 9L, 5L));
        when(projectMemberMapper.selectOne(any())).thenReturn(member(1L, 7L, "ROLE_MEMBER"));
        when(userMapper.selectById(7L)).thenReturn(user(7L, "李四"));
        when(issueMapper.countOpenByAssignee(1L, 7L)).thenReturn(3L);

        assertThatThrownBy(() -> projectService.removeMember(1L, 7L, false, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还有 3 个未完成的工作项");

        // 拒绝的时候一行都不能动：成员还在、工作项也没被改派
        verify(projectMemberMapper, never()).deleteById(any(Long.class));
        verify(issueMapper, never()).clearAssigneeOfOpenIssues(any(), any());
        verify(notificationService, never()).create(any());
    }

    @Test
    void 强制移除会把未完成工作项改成未指派_并把改了几条返回给界面() {
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 9L, 5L));
        when(projectMemberMapper.selectOne(any())).thenReturn(member(1L, 7L, "ROLE_MEMBER"));
        when(userMapper.selectById(7L)).thenReturn(user(7L, "李四"));
        when(userMapper.selectById(9L)).thenReturn(user(9L, "张三"));
        when(issueMapper.countOpenByAssignee(1L, 7L)).thenReturn(3L);
        when(issueMapper.clearAssigneeOfOpenIssues(1L, 7L)).thenReturn(3);

        ProjectService.RemoveResult result = projectService.removeMember(1L, 7L, true, 9L);

        assertThat(result.getOpenIssueCount()).isEqualTo(3);
        assertThat(result.getUnassignedCount()).isEqualTo(3);
        verify(projectMemberMapper).deleteById(any(Long.class));

        ArgumentCaptor<Notification> note = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService).create(note.capture());
        assertThat(note.getValue().getUserId()).isEqualTo(7L);
        assertThat(note.getValue().getContent()).contains("3 个未完成工作项");

        ArgumentCaptor<ActivityLog> log = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogService).save(log.capture());
        assertThat(log.getValue().getAction()).isEqualTo("REMOVE");
        assertThat(log.getValue().getDetail()).contains("李四");
    }

    @Test
    void 项目负责人不能被移除() {
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 9L, 5L));
        when(projectMemberMapper.selectOne(any())).thenReturn(member(1L, 9L, "ROLE_ADMIN"));
        when(userMapper.selectById(9L)).thenReturn(user(9L, "张三"));

        assertThatThrownBy(() -> projectService.removeMember(1L, 9L, true, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("是这个项目的负责人");
        verify(projectMemberMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void 负责人不能降级为普通成员() {
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 9L, 5L));
        when(projectMemberMapper.selectOne(any())).thenReturn(member(1L, 9L, "ROLE_ADMIN"));
        when(userMapper.selectById(9L)).thenReturn(user(9L, "张三"));

        assertThatThrownBy(() -> projectService.updateMemberRole(1L, 9L, "MEMBER", 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不能降级");
    }

    @Test
    void 加成员会通知对方_并把角色规范化() {
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 9L, 5L));
        when(userMapper.selectById(7L)).thenReturn(user(7L, "李四"));
        when(projectMemberMapper.exists(any())).thenReturn(false);
        when(teamMemberMapper.selectOne(any())).thenReturn(null);

        MemberVO vo = projectService.addMember(1L, 7L, "admin", 9L);

        assertThat(vo.getRole()).isEqualTo("ROLE_ADMIN");
        assertThat(vo.getUsername()).isEqualTo("李四");
        ArgumentCaptor<Notification> note = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService).create(note.capture());
        assertThat(note.getValue().getType()).isEqualTo("PROJECT_MEMBER_ADDED");
        verify(projectMemberMapper).insert(any(ProjectMember.class));
    }

    @Test
    void 成员列表带未完成工作项数量_负责人排最前() {
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 9L, 5L));
        when(projectMemberMapper.selectList(any())).thenReturn(List.of(
                member(1L, 7L, "ROLE_MEMBER"), member(1L, 9L, "ROLE_ADMIN")));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(7L, "李四"), user(9L, "张三")));
        when(issueMapper.countOpenByAssignees(1L)).thenReturn(List.of(Map.of("user_id", 7L, "cnt", 4L)));
        // 团队管理员判定：9 号是团队管理员
        TeamMember tm = new TeamMember();
        tm.setTeamId(5L);
        tm.setUserId(9L);
        tm.setRole("ROLE_ADMIN");
        when(teamMemberMapper.selectOne(any())).thenReturn(tm);

        List<MemberVO> list = projectService.listMembers(1L);

        assertThat(list).hasSize(2);
        assertThat(list.get(0).getUserId()).isEqualTo(9L);
        assertThat(list.get(0).isOwner()).isTrue();
        assertThat(list.get(0).isTeamAdmin()).isTrue();
        assertThat(list.get(1).getOpenIssueCount()).isEqualTo(4);
        assertThat(list.get(1).isOwner()).isFalse();
    }
}
