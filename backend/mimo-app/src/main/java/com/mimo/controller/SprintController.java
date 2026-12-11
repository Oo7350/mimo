package com.mimo.controller;

import com.mimo.support.RowCaches;
import com.mimo.common.Result;
import com.mimo.common.AuditLog;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.SprintDTO.*;
import com.mimo.dto.SprintHealthDTO.AiSummaryVO;
import com.mimo.dto.SprintHealthDTO.SprintHealthVO;
import com.mimo.entity.Project;
import com.mimo.entity.Sprint;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.SprintMapper;
import com.mimo.service.SprintService;
import com.mimo.service.SprintHealthService;
import com.mimo.service.ProjectAccessService;
import com.mimo.service.TeamService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/sprints")
@RequiredArgsConstructor
public class SprintController {

    private final SprintService sprintService;
    private final SprintHealthService sprintHealthService;
    private final SprintMapper sprintMapper;
    private final ProjectMapper projectMapper;
    private final TeamService teamService;
    private final ProjectAccessService projectAccessService;

    @PostMapping
    public Result<SprintVO> create(@Valid @RequestBody CreateRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertProjectAccess(request.getProjectId(), userId);
        return Result.success(sprintService.create(request));
    }

    @GetMapping("/{id}")
    public Result<SprintVO> getById(@PathVariable Long id, Authentication auth) {
        assertSprintAccess(id, getLongPrincipal(auth));
        return Result.success(sprintService.getById(id));
    }

    @GetMapping("/project/{projectId}")
    public Result<List<SprintVO>> listByProject(@PathVariable Long projectId, Authentication auth) {
        assertProjectAccess(projectId, getLongPrincipal(auth));
        return Result.success(sprintService.listByProject(projectId));
    }

    /**
     * 更新 Sprint 名称/目标/起止日期（项目成员可用）
     */
    @PutMapping("/{id}")
    public Result<SprintVO> update(@PathVariable Long id,
                                   @Valid @RequestBody UpdateRequest request,
                                   Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertSprintAccess(id, userId);
        return Result.success(sprintService.updateSprint(id, request));
    }

    @PutMapping("/{id}/start")
    public Result<Void> start(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertSprintAccess(id, userId);
        sprintService.startSprint(id);
        return Result.successMessage("Sprint 已启动");
    }

    /**
     * 完成迭代（v2.22.40 重做，BUG-234）：**必须回报"没做完的那几个去哪了"**。
     *
     * <p>以前这条接口只翻状态位、回一句「Sprint 已完成」，未完成的卡继续挂在已结束的迭代上。
     * 现在可选 body 指定去向（不传 = 退回 Backlog），并返回 moved/kept 真实条数。
     */
    @PutMapping("/{id}/complete")
    @AuditLog(targetType = "'SPRINT'", targetId = "#id", action = "'COMPLETE'",
            detail = "'完成迭代：' + #result.data.sprintName + '（未完成 ' + #result.data.openIssueCount + ' 个，去向 ' + #result.data.movedTo + '，移走 ' + #result.data.movedIssueCount + ' 个，留下 ' + #result.data.keptIssueCount + ' 个）'")
    public Result<com.mimo.dto.SprintDTO.CompleteResult> complete(
            @PathVariable Long id,
            @RequestBody(required = false) com.mimo.dto.SprintDTO.CompleteRequest request,
            Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertSprintAccess(id, userId);
        com.mimo.dto.SprintDTO.CompleteResult r = sprintService.complete(id, request, userId);
        String msg = r.getOpenIssueCount() == 0
                ? "「" + r.getSprintName() + "」已完成（没有未完成的工作项）"
                : "「" + r.getSprintName() + "」已完成：" + (r.getKeptIssueCount() > 0
                        ? r.getKeptIssueCount() + " 个未完成工作项留在本迭代"
                        : r.getMovedIssueCount() + " 个未完成工作项已" + ("BACKLOG".equals(r.getMovedTo())
                                ? "退回 Backlog" : "移到「" + r.getMovedTo() + "」"));
        return Result.success(msg, r);
    }

    /** 点「完成」之前的预检（v2.22.40）：还有几个没做完、有没有下一个迭代能接。 */
    @GetMapping("/{id}/closing-preview")
    public Result<com.mimo.dto.SprintDTO.ClosingPreviewVO> closingPreview(@PathVariable Long id,
                                                                         Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertSprintAccess(id, userId);
        return Result.success(sprintService.closingPreview(id));
    }

    /**
     * 删除迭代（v2.22.36）。
     *
     * <p>权限比"看迭代"严一档：能看的人多，能删的人少 —— 只给
     * 系统管理员 / 项目负责人 / 项目管理员 / 团队管理员（`isProjectAdmin`）。
     * 进行中的迭代直接拒绝（先「完成」再删），里面还有工作项时要 `?force=true` 才继续。
     */
    @DeleteMapping("/{id}")
    @AuditLog(targetType = "'SPRINT'", targetId = "#id", action = "'DELETE'",
            detail = "'删除迭代：' + #result.data.sprintName + '（工作项 ' + #result.data.issueCount + ' 个，退回 Backlog ' + #result.data.detachedIssueCount + ' 个）'")
    public Result<SprintService.DeleteSprintResult> delete(@PathVariable Long id,
                                                           @RequestParam(defaultValue = "false") boolean force,
                                                           Authentication auth) {
        Long userId = getLongPrincipal(auth);
        Sprint sprint = sprintMapper.selectById(id);
        if (sprint == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);
        if (!projectAccessService.isProjectAdmin(sprint.getProjectId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "只有项目负责人、项目管理员或团队管理员能删除迭代");
        }
        return Result.success(sprintService.deleteSprint(id, force, userId));
    }

    @GetMapping("/{id}/burndown")
    public Result<BurndownVO> burndown(@PathVariable Long id, Authentication auth) {
        assertSprintAccess(id, getLongPrincipal(auth));
        return Result.success(sprintService.getBurndown(id));
    }

    @PostMapping("/{id}/snapshot")
    public Result<Void> takeSnapshot(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertSprintAccess(id, userId);
        sprintService.generateSnapshot(id);
        return Result.successMessage("快照已生成");
    }

    @PostMapping("/quick/{projectId}")
    public Result<SprintVO> quickStart(@PathVariable Long projectId, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertProjectAccess(projectId, userId);
        return Result.success(sprintService.createQuickSprint(projectId));
    }

    /**
     * 老接口（保留兼容）：`?targetSprintId=` 等价于 `moveTo=TARGET`，不传等价于 `BACKLOG`。
     * 两条路现在走同一段代码（以前是两套语义：这条会顺手把卡搬回第一列）。
     */
    @PutMapping("/{id}/complete-migration")
    public Result<com.mimo.dto.SprintDTO.CompleteResult> completeWithMigration(
            @PathVariable Long id,
            @RequestParam(required = false) Long targetSprintId,
            Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertSprintAccess(id, userId);
        com.mimo.dto.SprintDTO.CompleteRequest req = new com.mimo.dto.SprintDTO.CompleteRequest();
        if (targetSprintId == null) {
            req.setMoveTo("BACKLOG");
        } else {
            req.setMoveTo("TARGET");
            req.setTargetSprintId(targetSprintId);
        }
        com.mimo.dto.SprintDTO.CompleteResult r = sprintService.complete(id, req, userId);
        return Result.success("Sprint 已完成", r);
    }

    @PutMapping("/{issueId}/add-to-sprint/{sprintId}")
    public Result<Void> addIssueToSprint(
            @PathVariable Long issueId,
            @PathVariable Long sprintId,
            Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertSprintAccess(sprintId, userId);
        sprintService.addIssueToSprint(issueId, sprintId);
        return Result.successMessage("任务已加入 Sprint");
    }

    @GetMapping("/{id}/stats")
    public Result<SprintStatsVO> getStats(@PathVariable Long id, Authentication auth) {
        assertSprintAccess(id, getLongPrincipal(auth));
        return Result.success(sprintService.getSprintStats(id));
    }

    @GetMapping("/{id}/health")
    public Result<SprintHealthVO> getHealth(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertSprintAccess(id, userId);
        return Result.success(sprintHealthService.getHealth(id));
    }

    @PostMapping("/{id}/health/ai-summary")
    public Result<AiSummaryVO> getHealthAiSummary(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertSprintAccess(id, userId);
        return Result.success(sprintHealthService.getAiSummary(id, userId));
    }

    // ---- helpers ----

    private Long getLongPrincipal(Authentication auth) {
        Object p = auth.getPrincipal();
        if (p instanceof Number) return ((Number) p).longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
    }

    private void assertProjectAccess(Long projectId, Long userId) {
        Project project = RowCaches.project(projectMapper, projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        // 以前只认 成员/团队管理员，漏了系统管理员（BUG-117 一起收敛）
        if (!projectAccessService.canAccessProject(project.getId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权操作此项目的Sprint");
        }
    }

    private void assertSprintAccess(Long sprintId, Long userId) {
        Sprint sprint = RowCaches.sprint(sprintMapper, sprintId);
        if (sprint == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        assertProjectAccess(sprint.getProjectId(), userId);
    }
}
