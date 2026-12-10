package com.mimo.service;

import com.mimo.support.RowCaches;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.entity.Issue;
import com.mimo.entity.Project;
import com.mimo.entity.User;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.ProjectMemberMapper;
import com.mimo.entity.ProjectMember;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mimo.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProjectAccessService {

    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper projectMemberMapper;
    private final IssueMapper issueMapper;
    private final UserMapper userMapper;
    private final TeamService teamService;
    private final AccessControlService accessControlService;

    /**
     * 要求"能进这个项目"，否则 403。
     *
     * <p>**口径（v2.22.37 起）**：系统管理员 / 项目负责人 / 团队管理员 / **项目成员**（`project_members`）。
     * 以前最后一项是"团队成员"，于是 v2.22.35 补的「移除项目成员」不可能有任何效果 ——
     * 被移除的人只要还在团队里，照样能进项目、照样能被指派。两套口径里只能留一套，
     * 留下的是**项目成员**：它才是"这个项目里都有谁"这个问题的答案。
     *
     * <p>三个必须放行的人：系统管理员（要能救火）、项目负责人（`projects.owner_id`，
     * 万一成员表里没有他也得能进）、团队管理员（他要管这个团队的所有项目）。
     * 数据层面由 `V33` 把团队成员回填成项目成员，切换口径不会把人挡在门外。
     */
    public Project requireProject(Long projectId, Long userId) {
        Project project = RowCaches.project(projectMapper, projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        if (isSystemAdmin(userId)) return project;
        if (userId != null && userId.equals(project.getOwnerId())) return project;
        if (teamService.isTeamAdmin(project.getTeamId(), userId)) return project;
        if (isProjectMember(projectId, userId)) return project;
        throw new BusinessException(ResultCode.FORBIDDEN,
                "无权访问该项目：你还不是这个项目的成员，看不到项目里的内容。"
                        + "让项目负责人或项目管理员在「项目成员」里把你加进来。");
    }

    /**
     * 是不是这个项目的**项目成员**（v2.22.37）。
     *
     * <p>注意它和"团队成员"不是一回事：被移出项目的人仍然是团队成员（还能看团队、看公告），
     * 但不再是项目成员 —— 进不了项目、接不到活。这是「移除」这个词应有的含义。
     */
    public boolean isProjectMember(Long projectId, Long userId) {
        if (projectId == null || userId == null) return false;
        Long count = projectMemberMapper.selectCount(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId)
                .eq(ProjectMember::getUserId, userId));
        return count != null && count > 0;
    }

    public void requireTeam(Long teamId, Long userId) {
        if (!isSystemAdmin(userId)
                && !teamService.isTeamMember(teamId, userId)
                && !teamService.isTeamAdmin(teamId, userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权访问该团队");
        }
    }

    public Issue requireIssue(Long issueId, Long userId) {
        Issue issue = RowCaches.issue(issueMapper, issueId);
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        requireProject(issue.getProjectId(), userId);
        return issue;
    }

    public boolean isSystemAdmin(Long userId) {
        return accessControlService.isSystemAdmin(userId);
    }

    /**
     * 判定用（不抛异常）：**能读/写这个项目里的内容**吗。
     *
     * <p>口径 = 系统管理员 / 项目负责人 / 团队管理员 / 项目成员（v2.22.37 起），与 {@link #requireProject} 完全一致。
     * 各 Controller/Service 需要自己写错误文案时用它，不要再去调
     * {@code teamService.isTeamMember(...)} —— 那样会把管理员挡在门外（BUG-115/117）。</p>
     */
    public boolean canAccessProject(Long projectId, Long userId) {
        if (projectId == null || userId == null) return false;
        Project project = RowCaches.project(projectMapper, projectId);
        if (project == null) return false;
        if (isSystemAdmin(userId)) return true;
        if (userId.equals(project.getOwnerId())) return true;
        Long teamId = project.getTeamId();
        if (teamService.isTeamAdmin(teamId, userId)) return true;
        return isProjectMember(projectId, userId);
    }

    /**
     * 判定用（不抛异常）：**能看这个团队**吗 —— 系统管理员 / 团队成员 / 团队管理员。
     *
     * <p>与 {@link #requireTeam} 同口径；给需要自定义错误文案的地方用。</p>
     */
    public boolean canAccessTeam(Long teamId, Long userId) {
        if (teamId == null || userId == null) return false;
        if (isSystemAdmin(userId)) return true;
        return teamService.isTeamMember(teamId, userId) || teamService.isTeamAdmin(teamId, userId);
    }

    /**
     * 判定用：**能管理这个项目**吗 —— 系统管理员 / 项目负责人 / 团队管理员。
     *
     * <p>比 {@link #canAccessProject} 严一档：不要求是本团队成员，但要够"管理"级别。
     * 用在"删除别人的数据""改项目配置"这类动作上。</p>
     */
    /**
     * 谁能**直接**删掉这条工作项（v2.22.31，BUG-217）。
     *
     * <p>以前 {@code DELETE /issues/{id}} 只要求"能进这个项目"，于是团队里**任何人**
     * （包括今天刚被拉进团队的新人）都能把别人手上的卡删掉，而且只在操作日志里留一行；
     * 审批页的说明还写着"删任务不会直接生效，而是先生成一条请求" —— 界面在撒谎，
     * 后端根本没有 {@code ISSUE_DELETE} 这类审批（只有 PROJECT_CREATE/UPDATE/DELETE）。
     *
     * <p>现在的口径（和后端已有的"提交验收/验收"同一族）：负责人、创建人、
     * 或够管理级别的（系统管理员 / 项目负责人 / 团队管理员）。其他人要删，
     * 得让负责人或管理员来 —— 错误文案直接把这句话说出来，别让人猜。</p>
     */
    public void requireCanDeleteIssue(Issue issue, Long userId) {
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        requireProject(issue.getProjectId(), userId);
        boolean mine = (issue.getAssigneeId() != null && issue.getAssigneeId().equals(userId))
                || (issue.getReporterId() != null && issue.getReporterId().equals(userId));
        if (mine || canManageProject(issue.getProjectId(), userId)) return;
        throw new BusinessException(ResultCode.FORBIDDEN,
                "只有这条工作项的负责人、创建人或管理员（项目负责人 / 团队管理员 / 系统管理员）能删除");
    }

    /**
     * 是不是这个项目的**项目管理员**（v2.22.35）。
     *
     * <p>以前 `project_members.role` 写进去就再也没人读 —— 「把某人设成项目管理员」没有任何效果。
     * 现在它真的算数：够管理级别的人（系统管理员 / 项目负责人 / 团队管理员）**或**
     * 在 `project_members` 里 role = ROLE_ADMIN 的人都算项目管理员，能管成员、能改项目信息。
     */
    public boolean isProjectAdmin(Long projectId, Long userId) {
        if (canManageProject(projectId, userId)) return true;
        if (projectId == null || userId == null) return false;
        ProjectMember pm = projectMemberMapper.selectOne(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId)
                .eq(ProjectMember::getUserId, userId)
                .last("LIMIT 1"));
        return pm != null && "ROLE_ADMIN".equals(pm.getRole());
    }

    public boolean canManageProject(Long projectId, Long userId) {
        if (projectId == null || userId == null) return false;
        Project project = RowCaches.project(projectMapper, projectId);
        if (project == null) return false;
        if (isSystemAdmin(userId)) return true;
        if (userId.equals(project.getOwnerId())) return true;
        return teamService.isTeamAdmin(project.getTeamId(), userId);
    }
}
