package com.mimo.controller;

import com.mimo.common.Result;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.ReportDTO.*;
import com.mimo.dto.StatsDTO.*;
import com.mimo.entity.Report;
import com.mimo.mapper.ReportMapper;
import com.mimo.service.ReportService;
import com.mimo.service.ReportRetroService;
import com.mimo.service.ReportActionService;
import com.mimo.service.WebhookDispatcherService;
import com.mimo.support.ConcurrentWriteRetry;
import com.mimo.dto.IssueDTO;
import com.mimo.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;
    private final ReportActionService actionService;
    private final WebhookDispatcherService webhookDispatcher;
    private final ReportRetroService retroService;
    private final ReportMapper reportMapper;
    private final ProjectAccessService projectAccessService;

    @PostMapping("/generate")
    public Result<ReportVO> generateDraft(@Valid @RequestBody CreateRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        // v2.22.30（BUG-210）：草稿正文会把该项目**全部**任务的编号与标题拼进 Markdown，
        // 却不校验项目归属 —— 换个 projectId 就能读到别人团队的任务清单。
        projectAccessService.requireProject(request.getProjectId(), userId);
        return Result.success(reportService.generateDraft(request, userId));
    }

    @PutMapping
    public Result<ReportVO> updateContent(@Valid @RequestBody UpdateRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        // v2.22.30（BUG-210）：同 Controller 的 submit / getById 都 assertReportOwner，
        // 只有"改正文"不看人 —— 任何登录用户知道报告 id 就能覆盖别人写好的报告。
        assertReportOwner(request.getId(), userId);
        return Result.success(reportService.updateContent(request, userId));
    }

    @PutMapping("/{id}/submit")
    public Result<Void> submit(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertReportOwner(id, userId);
        reportService.submit(id, userId);
        return Result.successMessage("提交成功");
    }

    @GetMapping
    public Result<List<ReportVO>> list(
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) String type,
            Authentication auth) {
        Long userId = getLongPrincipal(auth);
        return Result.success(reportService.listByUser(userId, projectId, type));
    }

    @GetMapping("/{id}")
    public Result<ReportVO> getById(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertReportOwner(id, userId);
        return Result.success(reportService.getById(id));
    }

    @GetMapping("/{id}/evidence")
    public Result<com.fasterxml.jackson.databind.JsonNode> evidence(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        Report report = assertReportOwner(id, userId);
        projectAccessService.requireProject(report.getProjectId(), userId);
        return Result.success(reportService.evidence(id));
    }

    @PostMapping("/{id}/retrospective")
    public Result<ReportRetroService.Retro> retrospective(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        Report report = assertReportOwner(id, userId);
        projectAccessService.requireProject(report.getProjectId(), userId);
        return Result.success(retroService.generate(reportService.evidence(id), userId));
    }

    @GetMapping("/{id}/actions")
    public Result<List<ReportActionService.Progress>> actions(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        Report report = assertReportOwner(id, userId);
        projectAccessService.requireProject(report.getProjectId(), userId);
        return Result.success(actionService.list(report));
    }

    @PostMapping("/{id}/actions")
    public Result<IssueDTO.IssueVO> createAction(@PathVariable Long id,
            @Valid @RequestBody ReportActionService.Create input, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        Report report = assertReportOwner(id, userId);
        var project = projectAccessService.requireProject(report.getProjectId(), userId);
        var task = ConcurrentWriteRetry.call("创建复盘改进任务", () -> actionService.create(report, input, userId));
        webhookDispatcher.dispatch("ISSUE_CREATED", project.getId(), project.getTeamId(), task);
        return Result.success(task);
    }

    @GetMapping("/stats/{projectId}")
    public Result<StatsVO> getStats(@PathVariable Long projectId, Authentication auth) {
        projectAccessService.requireProject(projectId, getLongPrincipal(auth));
        return Result.success(reportService.getProjectStats(projectId));
    }

    // ---- helpers ----

    private Long getLongPrincipal(Authentication auth) {
        Object p = auth.getPrincipal();
        if (p instanceof Number) return ((Number) p).longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
    }

    private Report assertReportOwner(Long reportId, Long userId) {
        Report report = reportMapper.selectById(reportId);
        if (report == null) {
            throw new BusinessException(ResultCode.PROJECT_NOT_FOUND, "报告不存在");
        }
        if (!report.getUserId().equals(userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权操作此报告");
        }
        return report;
    }
}
