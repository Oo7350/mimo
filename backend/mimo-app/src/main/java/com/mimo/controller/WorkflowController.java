package com.mimo.controller;

import com.mimo.common.BusinessException;
import com.mimo.common.Result;
import com.mimo.common.ResultCode;
import com.mimo.dto.WorkflowDTO.*;
import com.mimo.entity.Project;
import com.mimo.mapper.ProjectMapper;
import com.mimo.service.ProjectAccessService;
import com.mimo.service.TeamService;
import com.mimo.service.WorkflowService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

/**
 * 工作流引擎 REST API
 */
@RestController
@RequestMapping("/api/workflow")
@RequiredArgsConstructor
public class WorkflowController {

    private final WorkflowService workflowService;
    private final ProjectMapper projectMapper;
    private final TeamService teamService;
    private final ProjectAccessService projectAccessService;

    /** 获取项目的所有工作流（首次访问时按看板列自动生成默认配置） */
    @GetMapping("/project/{projectId}")
    public Result<List<WorkflowVO>> listByProject(@PathVariable Long projectId, Authentication auth) {
        assertProjectAccess(projectId, auth);
        return Result.success(workflowService.listByProject(projectId, getLongPrincipal(auth)));
    }

    /** 获取项目+类型的激活工作流 */
    @GetMapping("/project/{projectId}/type/{issueType}")
    public Result<WorkflowVO> getActiveWorkflow(@PathVariable Long projectId,
                                                 @PathVariable String issueType,
                                                 Authentication auth) {
        assertProjectAccess(projectId, auth);
        return Result.success(workflowService.getActiveWorkflow(projectId, issueType));
    }

    /** 创建或更新工作流 */
    @PostMapping
    public Result<WorkflowVO> saveWorkflow(@Valid @RequestBody SaveWorkflowRequest request,
                                           Authentication auth) {
        assertProjectAccess(request.getProjectId(), auth);
        Long userId = getLongPrincipal(auth);
        return Result.success(workflowService.saveWorkflow(request, userId));
    }

    /** 删除工作流 */
    @DeleteMapping("/{workflowId}")
    public Result<Void> deleteWorkflow(@PathVariable Long workflowId, Authentication auth) {
        // v2.22.30（BUG-209）：删除是同一 Controller 里唯一不看 auth 的端点（其余 5 个都
        // assertProjectAccess）。它比"少一条工作流"严重得多：WorkflowService#validateTransition
        // 在"项目没有激活工作流"时直接放行一切转换 —— 删掉别人的工作流，等于顺手把对方的
        // 状态机门锁拆了，之后任何状态跳变、跨列拖动都不再被拦。
        assertProjectAccess(workflowService.getProjectIdOf(workflowId), auth);
        workflowService.deleteWorkflow(workflowId);
        return Result.successMessage("删除成功");
    }

    /** 应用预设模板 */
    @PostMapping("/template")
    public Result<WorkflowVO> applyTemplate(@RequestParam Long projectId,
                                            @RequestParam String issueType,
                                            @RequestParam String templateName,
                                            Authentication auth) {
        assertProjectAccess(projectId, auth);
        Long userId = getLongPrincipal(auth);
        return Result.success(workflowService.applyTemplate(projectId, issueType, templateName, userId));
    }

    /**
     * 获取当前状态下的可用转换（带上"你现在能不能走这一步 / 卡在谁那里"）
     *
     * @param issueId 可选：给了才能判断"验收标准还有几项没勾完"这类前提，
     *                不给就只能对"谁可以做"下结论（老调用方仍然能用）
     */
    @GetMapping("/transitions")
    public Result<List<AvailableTransitionVO>> getAvailableTransitions(
            @RequestParam Long projectId,
            @RequestParam String issueType,
            @RequestParam Long columnId,
            @RequestParam(required = false) Long issueId,
            Authentication auth) {
        assertProjectAccess(projectId, auth);
        return Result.success(workflowService.getAvailableTransitions(
                projectId, issueType, columnId, getLongPrincipal(auth), issueId));
    }

    // ---- helpers ----

    private Long getLongPrincipal(Authentication auth) {
        Object p = auth.getPrincipal();
        if (p instanceof Number) return ((Number) p).longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
    }

    private void assertProjectAccess(Long projectId, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        // 口径与"看"一致：系统管理员 / 团队成员 / 团队管理员都能操作（BUG-117）
        if (!projectAccessService.canAccessProject(project.getId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权操作此项目");
        }
    }
}
