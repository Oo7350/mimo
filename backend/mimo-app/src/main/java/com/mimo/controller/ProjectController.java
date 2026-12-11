package com.mimo.controller;

import com.mimo.common.Result;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.common.AuditLog;
import com.mimo.dto.ProjectDTO.*;
import com.mimo.entity.Project;
import com.mimo.mapper.ProjectMapper;
import com.mimo.service.ProjectService;
import com.mimo.service.ProjectAccessService;
import com.mimo.service.TeamService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;
    private final TeamService teamService;
    private final ProjectMapper projectMapper;
    private final ProjectAccessService projectAccessService;

    @PostMapping
    @AuditLog(targetType = "'PROJECT'", targetId = "#result.data.id", action = "'CREATE'", detail = "'创建项目: ' + #request.name")
    public Result<ProjectVO> create(@Valid @RequestBody CreateRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        // 非管理员需要走审批流程，后端直接拒绝
        if (!teamService.isTeamAdmin(request.getTeamId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有管理员可以创建项目，请通过审批申请");
        }
        return Result.success(projectService.create(request, userId));
    }

    @GetMapping("/{id}")
    public Result<ProjectVO> getById(@PathVariable Long id, Authentication auth) {
        projectAccessService.requireProject(id, getLongPrincipal(auth));
        return Result.success(projectService.getById(id));
    }

    @GetMapping("/team/{teamId}")
    public Result<List<ProjectVO>> listByTeam(@PathVariable Long teamId, Authentication auth) {
        projectAccessService.requireTeam(teamId, getLongPrincipal(auth));
        return Result.success(projectService.listByTeam(teamId));
    }

    @GetMapping("/my")
    public Result<List<ProjectVO>> myProjects(Authentication auth) {
        Long userId = getLongPrincipal(auth);
        return Result.success(projectService.listByUser(userId));
    }

    // ═══════════════════════════════════════════════════════════════════
    // 项目成员（v2.22.35）
    // 以前只有"加人"这一个动作，而且连列表都没有 —— 于是「谁在这个项目里、他什么角色、
    // 怎么请他出去」全靠翻数据库。四个端点补齐这条闭环，权限口径统一到 isProjectAdmin
    // （系统管理员 / 项目负责人 / 团队管理员 / 项目管理员）。
    // ═══════════════════════════════════════════════════════════════════

    @GetMapping("/{projectId}/members")
    public Result<List<MemberVO>> listMembers(@PathVariable Long projectId, Authentication auth) {
        projectAccessService.requireProject(projectId, getLongPrincipal(auth));
        return Result.success(projectService.listMembers(projectId));
    }

    @PostMapping("/{projectId}/members")
    public Result<MemberVO> addMember(@PathVariable Long projectId,
                                      @Valid @RequestBody AddMemberRequest request,
                                      Authentication auth) {
        Long opId = getLongPrincipal(auth);
        requireProjectAdmin(projectId, opId, "添加项目成员");
        return Result.success(projectService.addMember(projectId, request.getUserId(), request.getRole(), opId));
    }

    /** 兼容旧路径（v2.22.35 之前前端/脚本用的是这个形式），行为一致。 */
    @PostMapping("/{projectId}/members/{userId}")
    public Result<MemberVO> addMemberLegacy(@PathVariable Long projectId, @PathVariable Long userId, Authentication auth) {
        Long opId = getLongPrincipal(auth);
        requireProjectAdmin(projectId, opId, "添加项目成员");
        return Result.success(projectService.addMember(projectId, userId, null, opId));
    }

    /**
     * 移除项目成员。他手上还有未完成工作项时**默认拒绝**（409 + 说清几个），
     * 加 `?force=true` 才继续，那些工作项会变成「未指派」，返回体里给出改派条数。
     */
    @DeleteMapping("/{projectId}/members/{userId}")
    public Result<ProjectService.RemoveResult> removeMember(@PathVariable Long projectId,
                                                            @PathVariable Long userId,
                                                            @RequestParam(defaultValue = "false") boolean force,
                                                            Authentication auth) {
        Long opId = getLongPrincipal(auth);
        requireProjectAdmin(projectId, opId, "移除项目成员");
        return Result.success(projectService.removeMember(projectId, userId, force, opId));
    }

    @PutMapping("/{projectId}/members/{userId}/role")
    public Result<MemberVO> updateMemberRole(@PathVariable Long projectId,
                                             @PathVariable Long userId,
                                             @Valid @RequestBody UpdateMemberRoleRequest request,
                                             Authentication auth) {
        Long opId = getLongPrincipal(auth);
        requireProjectAdmin(projectId, opId, "调整项目成员角色");
        return Result.success(projectService.updateMemberRole(projectId, userId, request.getRole(), opId));
    }

    /** 一致的管理权限判定 + 说人话的拒绝理由（不让人猜"为什么我不行"）。 */
    private void requireProjectAdmin(Long projectId, Long userId, String what) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        if (!projectAccessService.isSystemAdmin(userId)
                && !projectAccessService.isProjectAdmin(projectId, userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "只有项目负责人、项目管理员或团队管理员能" + what);
        }
    }

    /**
     * 更新项目名称/描述（仅团队管理员）
     */
    /**
     * 转交项目负责人（v2.22.38）。删除账号时"他还是项目负责人"是拒绝删除的理由，
     * 所以必须同时提供出路 —— 否则账号就被永久钉死在"删不掉"。
     */
    @PutMapping("/{projectId}/transfer-owner")
    public Result<ProjectVO> transferOwner(@PathVariable Long projectId,
                                           @RequestParam Long newOwnerId,
                                           Authentication auth) {
        return Result.success("已转交项目负责人",
                projectService.transferOwner(projectId, newOwnerId, getLongPrincipal(auth)));
    }

    @PutMapping("/{projectId}")
    public Result<ProjectVO> updateProject(@PathVariable Long projectId,
                                           @Valid @RequestBody UpdateRequest request,
                                           Authentication auth) {
        Long userId = getLongPrincipal(auth);
        Project project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        }
        if (!projectAccessService.isProjectAdmin(projectId, userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "只有项目负责人、项目管理员或团队管理员能修改项目信息");
        }
        return Result.success(projectService.update(projectId, request, userId));
    }

    @DeleteMapping("/{projectId}")
    public Result<Void> deleteProject(@PathVariable Long projectId, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        // 非管理员需要走审批流程，后端直接拒绝
        Project project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        }
        if (!teamService.isTeamAdmin(project.getTeamId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有管理员可以删除项目，请通过审批申请");
        }
        projectService.deleteProject(projectId, userId);
        return Result.successMessage("项目已删除");
    }

    private Long getLongPrincipal(Authentication auth) {
        Object p = auth.getPrincipal();
        if (p instanceof Number) return ((Number) p).longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
    }
}
