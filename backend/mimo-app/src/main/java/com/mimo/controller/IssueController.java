package com.mimo.controller;

import com.mimo.support.RowCaches;
import com.mimo.common.Result;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.common.AuditLog;
import com.mimo.dto.IssueDTO.*;
import com.mimo.entity.Issue;
import com.mimo.entity.Project;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.dto.IssueClaimResult;
import com.mimo.service.IssueService;
import com.mimo.service.IssueClaimService;
import com.mimo.service.TeamService;
import com.mimo.service.WebhookDispatcherService;
import com.mimo.service.ProjectAccessService;
import com.mimo.service.ProjectService;
import com.mimo.support.ConcurrentWriteRetry;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/issues")
@RequiredArgsConstructor
public class IssueController {

    private final IssueService issueService;
    private final IssueMapper issueMapper;
    private final ProjectMapper projectMapper;
    private final TeamService teamService;
    private final WebhookDispatcherService webhookDispatcher;
    private final ProjectAccessService projectAccessService;
    private final ProjectService projectService;
    private final IssueClaimService issueClaimService;

    @PostMapping
    public Result<IssueVO> create(@Valid @RequestBody CreateRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        projectAccessService.requireProject(request.getProjectId(), userId);
        // 建卡撞并发失败就重开会话重试（见 ConcurrentWriteRetry）：项目在序列表里还没有那一行时，
        // 一群人同时取第一个号会挤在同一个"还不存在的唯一键"上互等成死锁（v2.22.14 量出来的，BUG-178）。
        // 第二轮必过——行已经被第一个成功的请求建出来了。
        IssueVO vo = ConcurrentWriteRetry.call("新建工作项",
                () -> issueService.create(request, userId));
        Project p = projectMapper.selectById(request.getProjectId());
        Long teamId = p == null ? null : p.getTeamId();
        webhookDispatcher.dispatch("ISSUE_CREATED", request.getProjectId(), teamId, vo);
        return Result.success(vo);
    }

    @GetMapping("/{id}")
    public Result<IssueVO> getById(@PathVariable Long id, Authentication auth) {
        projectAccessService.requireIssue(id, getLongPrincipal(auth));
        return Result.success(issueService.getById(id));
    }

    @PutMapping
    public Result<Void> update(@Valid @RequestBody UpdateRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        projectAccessService.requireIssue(request.getId(), userId);
        issueService.update(request, userId);
        Issue i = issueMapper.selectById(request.getId());
        if (i != null) {
            Project p = projectMapper.selectById(i.getProjectId());
            webhookDispatcher.dispatch("ISSUE_UPDATED", i.getProjectId(),
                    p == null ? null : p.getTeamId(), request);
        }
        return Result.successMessage("更新成功");
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        Issue issue = projectAccessService.requireIssue(id, userId);
        // BUG-217：以前这里只验"能进这个项目"，团队里任何人都能删别人的卡。
        // 口径 = 负责人 / 创建人 / 管理员，与"提交验收/验收"同一族（见 ProjectAccessService）。
        projectAccessService.requireCanDeleteIssue(issue, userId);
        issueService.delete(id, userId);
        // requireIssue 拿不到就直接抛了，这里 issue 一定非空（以前那句 if (issue != null) 是死代码）
        Project p = projectMapper.selectById(issue.getProjectId());
        webhookDispatcher.dispatch("ISSUE_DELETED", issue.getProjectId(),
                p == null ? null : p.getTeamId(),
                java.util.Collections.singletonMap("issueId", id));
        return Result.successMessage("删除成功");
    }

    @PostMapping("/query")
    public Result<List<IssueVO>> query(@Valid @RequestBody QueryRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        if (request.getProjectId() != null) {
            projectAccessService.requireProject(request.getProjectId(), userId);
        }
        List<Long> projectIds = projectService.listByUser(userId).stream()
                .map(com.mimo.dto.ProjectDTO.ProjectVO::getId)
                .toList();
        return Result.success(issueService.query(request, projectIds));
    }

    // ---- 认领：管理员直通，普通成员走审批后自动推进 ----

    @PostMapping("/{id}/claim")
    @AuditLog(targetType = "'ISSUE'", targetId = "#id", action = "'CLAIM'", detail = "'认领任务#' + #id")
    public Result<IssueClaimResult> claim(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        projectAccessService.requireIssue(id, userId);
        return Result.success(issueClaimService.claim(id, userId));
    }

    // ---- BUG status management ----

    @PutMapping("/{id}/bug-status")
    public Result<Void> updateBugStatus(@PathVariable Long id, @Valid @RequestBody BugStatusRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        request.setIssueId(id);
        projectAccessService.requireIssue(id, userId);
        issueService.updateBugStatus(request, userId);
        return Result.successMessage("缺陷状态更新成功");
    }

    // ---- Acceptance Criteria management (STORY only) ----

    @PostMapping("/{id}/acceptance-criteria")
    public Result<List<AcceptanceCriterion>> addAcceptanceCriteria(
            @PathVariable Long id, @Valid @RequestBody AcceptanceCriteriaRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertProjectMember(id, userId);
        return Result.success(issueService.addAcceptanceCriteria(id, request));
    }

    @PutMapping("/{id}/acceptance-criteria/{criteriaId}")
    public Result<List<AcceptanceCriterion>> updateAcceptanceCriteria(
            @PathVariable Long id, @PathVariable String criteriaId, @RequestBody AcceptanceCriterion update, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertProjectMember(id, userId);
        return Result.success(issueService.updateAcceptanceCriteria(id, criteriaId, update));
    }

    @DeleteMapping("/{id}/acceptance-criteria/{criteriaId}")
    public Result<List<AcceptanceCriterion>> deleteAcceptanceCriteria(
            @PathVariable Long id, @PathVariable String criteriaId, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertProjectMember(id, userId);
        return Result.success(issueService.deleteAcceptanceCriteria(id, criteriaId));
    }

    // ---- helpers ----

    private Long getLongPrincipal(Authentication auth) {
        Object p = auth.getPrincipal();
        if (p instanceof Number) return ((Number) p).longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
    }

    /** 校验当前用户能操作该任务所在项目（系统管理员 / 团队成员 / 团队管理员） */
    private void assertProjectMember(Long issueId, Long userId) {
        Issue issue = RowCaches.issue(issueMapper, issueId);
        if (issue == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        Project project = RowCaches.project(projectMapper, issue.getProjectId());
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        // 口径与"看"一致（BUG-117）
        if (!projectAccessService.canAccessProject(project.getId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权操作此任务");
        }
    }
}
