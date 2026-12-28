package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.IssueDTO;
import com.mimo.entity.BoardColumn;
import com.mimo.entity.Issue;
import com.mimo.entity.Report;
import com.mimo.mapper.*;
import com.mimo.util.BoardColumnRules;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ReportActionService {
    private final ReportActionMapper actions;
    private final ReportMapper reports;
    private final ReportService reportService;
    private final ReportRetroService retro;
    private final IssueService issues;
    private final IssueMapper issueMapper;
    private final BoardColumnMapper columns;
    private final SprintMapper sprints;

    public record Create(@NotBlank @Size(max=32) String code, @NotBlank @Size(max=200) String title,
                         @NotBlank @Size(max=500) String criterion, Long assigneeId, Long sprintId) {}

    public record Progress(ReportActionMapper.Action task, String label, List<Long> issueIds,
                           long baselineDone, long currentDone, long unavailable) {}

    @Transactional(readOnly = true)
    public List<Progress> list(Report report) {
        var tasks = actions.list(report.getId());
        if (tasks.isEmpty()) return List.of();
        var rows = reportService.evidence(report.getId());
        var topics = retro.topics(rows);
        Set<Long> baseline = new HashSet<>();
        for (var row : rows) {
            if ("DONE".equals(row.path("status").asText())) baseline.add(row.path("id").asLong());
        }
        Set<Long> sourceIds = new HashSet<>();
        for (var task : tasks) {
            var topic = topics.get(task.getCode());
            if (topic != null) sourceIds.addAll(topic.issueIds());
        }
        Map<Long, String> current = new HashMap<>();
        var ids = new ArrayList<>(sourceIds);
        for (int i = 0; i < ids.size(); i += 500) {
            issueMapper.selectList(new LambdaQueryWrapper<Issue>().select(Issue::getId, Issue::getStatus)
                    .eq(Issue::getProjectId, report.getProjectId())
                    .in(Issue::getId, ids.subList(i, Math.min(i + 500, ids.size()))))
                    .forEach(issue -> current.put(issue.getId(), issue.getStatus()));
        }
        return tasks.stream().map(task -> {
            var topic = topics.get(task.getCode());
            List<Long> sources = topic == null ? List.of() : topic.issueIds();
            return new Progress(task, topic == null ? "来源不可用" : topic.label(), sources,
                    sources.stream().filter(baseline::contains).count(),
                    sources.stream().filter(id -> "DONE".equals(current.get(id))).count(),
                    sources.stream().filter(id -> !current.containsKey(id)).count());
        }).toList();
    }

    @Transactional
    public IssueDTO.IssueVO create(Report report, Create input, Long userId) {
        // 串行处理同一份报告的并发确认，和建卡一起提交或回滚。
        var locked = reports.lockDraft(report.getId());
        if (locked == null || !userId.equals(locked.getUserId()) || !report.getProjectId().equals(locked.getProjectId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "报告已不可访问");
        }
        var topic = retro.topics(reportService.evidence(report.getId())).get(input.code());
        if (topic == null) throw new BusinessException(ResultCode.BAD_REQUEST, "该报告没有此议题的统计依据");
        if (actions.find(report.getId(), input.code()) != null) {
            throw new BusinessException(ResultCode.CONFLICT, "该议题已关联改进任务，请查看任务进度");
        }
        Long projectId = report.getProjectId();
        if (input.sprintId() != null) {
            var sprint = sprints.lockById(input.sprintId());
            if (sprint == null || !projectId.equals(sprint.getProjectId()) || !"PLANNING".equals(sprint.getStatus())) {
                throw new BusinessException(ResultCode.CONFLICT, "请选择本项目计划中的迭代，或暂不排期");
            }
        }
        var column = columns.selectList(new LambdaQueryWrapper<BoardColumn>()
                .eq(BoardColumn::getProjectId, projectId)
                .orderByAsc(BoardColumn::getSortOrder, BoardColumn::getId).last("FOR UPDATE")).stream()
                .filter(c -> !BoardColumnRules.isTerminal(c)).findFirst()
                .orElseThrow(() -> new BusinessException(ResultCode.CONFLICT, "看板缺少非终态列，请先调整列设置"));
        var request = new IssueDTO.CreateRequest();
        request.setProjectId(projectId);
        request.setColumnId(column.getId());
        request.setTitle(input.title().strip());
        request.setDescription("复盘改进 · " + report.getReportDate() + " · " + topic.label()
                + "（" + topic.issueIds().size() + " 项）" + "\n\n验收标准\n" + input.criterion().strip());
        request.setSprintId(input.sprintId());
        request.setAssigneeId(input.assigneeId());
        var task = issues.create(request, userId);
        actions.link(report.getId(), input.code(), task.getId());
        return task;
    }
}
