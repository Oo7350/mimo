package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.ReportDTO.*;
import com.mimo.dto.StatsDTO.*;
import com.mimo.entity.*;
import com.mimo.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportMapper reportMapper;
    private final IssueMapper issueMapper;
    private final UserMapper userMapper;
    private final ProjectMapper projectMapper;
    private final SprintMapper sprintMapper;

    private static final ObjectMapper JSON = new ObjectMapper();

    private record VersionState(Issue issue, String columnName) {}

    private VersionState atVersion(Issue card, IssueVersion version) {
        try {
            JsonNode data = JSON.readTree(version.getSnapshotJson());
            Issue view = new Issue();
            view.setIssueKey(card.getIssueKey());
            view.setTitle(data.path("title").asText(""));
            view.setType(data.path("type").asText());
            view.setStatus(data.path("status").asText());
            if (data.path("sprintId").isNumber()) view.setSprintId(data.get("sprintId").asLong());
            view.setBugStatus(data.path("bugStatus").asText());
            if (data.path("assigneeId").isNumber()) view.setAssigneeId(data.get("assigneeId").asLong());
            if (data.path("columnId").isNumber()) view.setColumnId(data.get("columnId").asLong());
            return new VersionState(view, data.path("completionColumnName").asText(null));
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("无法读取工作项历史版本 " + card.getIssueKey(), ex);
        }
    }

    public record Evidence(Long id, String issueKey, String title, String status, String type, String bugStatus,
                           Integer version, String completedAt, Integer completionVersion, String completionTitle,
                           Integer approvedRound, Long sprintId, Long assigneeId,
                           Long completionColumnId, String completionColumnName) {}

    public JsonNode evidence(Long reportId) {
        String json = reportMapper.evidence(reportId);
        if (json == null) return JSON.nullNode();
        try {
            return JSON.readTree(json);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("报告明细无法读取", ex);
        }
    }

    @Transactional
    public ReportVO generateDraft(CreateRequest request, Long userId) {
        // 默认使用今天作为报告日期
        LocalDate reportDate = request.getReportDate() != null ? request.getReportDate() : LocalDate.now();
        LocalDate startDate = reportDate;
        if ("WEEKLY".equals(request.getType())) {
            startDate = startDate.minusDays(6);
        }
        var start = startDate.atStartOfDay();
        var end = reportDate.plusDays(1).atStartOfDay();
        List<Issue> cards = issueMapper.selectList(new LambdaQueryWrapper<Issue>()
                .eq(Issue::getProjectId, request.getProjectId()).lt(Issue::getCreatedAt, end)
                .orderByAsc(Issue::getId));
        Map<Long, IssueVersion> latest = new HashMap<>();
        Map<Long, IssueVersion> completed = new HashMap<>();
        for (IssueVersion v : reportMapper.history(request.getProjectId(), start, end)) {
            latest.put(v.getIssueId(), v);
            if ("COMPLETED".equals(v.getSource()) && !v.getCreatedAt().isBefore(start)) {
                completed.put(v.getIssueId(), v);
            }
        }
        List<Issue> allProjectIssues = new ArrayList<>();
        List<Issue> completedIssues = new ArrayList<>();
        Map<Long, List<IssueReview>> approvals = completed.isEmpty() ? Map.of()
                : reportMapper.approvedReviews(request.getProjectId(), end).stream()
                    .collect(Collectors.groupingBy(IssueReview::getIssueId));
        List<Evidence> evidence = new ArrayList<>();
        for (Issue card : cards) {
            IssueVersion snapshot = latest.get(card.getId());
            Issue state = card.getUpdatedAt() != null && card.getUpdatedAt().isBefore(end)
                    ? card : snapshot == null ? null : atVersion(card, snapshot).issue();
            if (state == null) continue;
            allProjectIssues.add(state);
            IssueVersion event = completed.get(card.getId());
            VersionState completion = event == null ? null : atVersion(card, event);
            Issue atCompletion = completion == null ? null : completion.issue();
            Integer round = null;
            if (event != null) {
                completedIssues.add(atCompletion);
                round = approvals.getOrDefault(card.getId(), List.of()).stream()
                        .filter(r -> !r.getReviewedAt().isAfter(event.getCreatedAt()))
                        .map(IssueReview::getRoundNo).findFirst().orElse(null);
            }
            evidence.add(new Evidence(card.getId(), card.getIssueKey(), state.getTitle(), state.getStatus(),
                    state.getType(), state.getBugStatus(), snapshot == null ? null : snapshot.getVersionNo(),
                    event == null ? null : event.getCreatedAt().toString(),
                    event == null ? null : event.getVersionNo(), event == null ? null : atCompletion.getTitle(),
                    round, event == null ? state.getSprintId() : atCompletion.getSprintId(),
                    event == null ? state.getAssigneeId() : atCompletion.getAssigneeId(),
                    completion == null ? null : atCompletion.getColumnId(),
                    completion == null ? null : completion.columnName()));
        }
        long endDone = allProjectIssues.stream().filter(i -> "DONE".equals(i.getStatus())).count();

        // 进行中的任务
        List<Issue> inProgressIssues = allProjectIssues.stream()
                .filter(i -> "IN_PROGRESS".equals(i.getStatus()))
                .collect(Collectors.toList());

        // 待办任务概览
        List<Issue> todoIssues = allProjectIssues.stream()
                .filter(i -> "TODO".equals(i.getStatus()) || ("BUG".equals(i.getType()) && "NEW".equals(i.getBugStatus())))
                .collect(Collectors.toList());

        // 缺陷统计
        long bugCount = allProjectIssues.stream().filter(i -> "BUG".equals(i.getType())).count();
        long openBugs = allProjectIssues.stream()
                .filter(i -> "BUG".equals(i.getType()) && !"CLOSED".equals(i.getBugStatus()))
                .count();

        StringBuilder content = new StringBuilder();
        content.append("## ").append("DAILY".equals(request.getType()) ? "日报" : "周报").append("\n\n");
        content.append("**日期**: ").append(startDate);
        if (!startDate.equals(reportDate)) {
            content.append(" 至 ").append(reportDate);
        }
        content.append("\n\n### 已完成任务 (").append(completedIssues.size()).append(")\n\n");
        if (!completedIssues.isEmpty()) {
            for (Issue issue : completedIssues) {
                content.append("- [x] **[").append(issue.getIssueKey()).append("]** ")
                        .append(issue.getTitle())
                        .append(issue.getAssigneeId() != null ? " → @" + issue.getAssigneeId() : "")
                        .append("\n");
            }
        } else {
            content.append("暂无已完成任务\n");
        }
        content.append("\n### 进行中任务 (").append(inProgressIssues.size()).append(")\n\n");
        if (!inProgressIssues.isEmpty()) {
            for (Issue issue : inProgressIssues) {
                content.append("- 🔄 **[").append(issue.getIssueKey()).append("]** ")
                        .append(issue.getTitle()).append("\n");
            }
        } else {
            content.append("暂无进行中任务\n");
        }

        // 新增：待办和缺陷摘要
        if (!todoIssues.isEmpty()) {
            content.append("\n### 待办任务 (").append(todoIssues.size()).append(")\n\n");
            for (Issue issue : todoIssues.subList(0, Math.min(10, todoIssues.size()))) {
                content.append("- ⏳ **[").append(issue.getIssueKey()).append("]** ")
                        .append(issue.getTitle()).append("\n");
            }
            if (todoIssues.size() > 10) {
                content.append("- _... 还有 ").append(todoIssues.size() - 10).append(" 项_\n");
            }
        }

        if (bugCount > 0) {
            content.append("\n### 缺陷概况\n\n");
            content.append("- 总缺陷: **").append(bugCount).append("**\n");
            content.append("- 未关闭: **").append(openBugs).append("**\n");
            content.append("- 已关闭: **").append(bugCount - openBugs).append("**\n");
        }

        content.append("\n> 完成量按期内进入完成状态的工作项去重，重开后按期末状态分组。")
                .append("仅统计当前未删除的工作项，旧记录缺少完成事件时不推算完成日期。")
                .append("历史状态取最近可用快照，缺少期末依据的 ").append(cards.size() - allProjectIssues.size())
                .append(" 项未纳入期末统计。\n");
        // 项目总览
        content.append("\n---\n\n");
        content.append("**项目总览**（期末）: 共 **").append(allProjectIssues.size()).append("** 项任务 | ");
        content.append("完成: **").append(endDone).append("** | ");
        content.append("进行中: **").append(inProgressIssues.size()).append("** | ");
        content.append("待办: **").append(todoIssues.size()).append("**\n");

        Report report = new Report();
        report.setUserId(userId);
        report.setProjectId(request.getProjectId());
        report.setType(request.getType());
        report.setReportDate(reportDate);
        report.setContent(content.toString());
        report.setStatus("DRAFT");
        try {
            report.setEvidenceJson(JSON.writeValueAsString(evidence));
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("报告明细无法保存", ex);
        }
        reportMapper.insert(report);

        return toVO(report);
    }

    private Report requireDraft(Long id, Long userId) {
        Report report = reportMapper.lockDraft(id);
        if (report == null) throw new BusinessException(ResultCode.NOT_FOUND);
        if (!userId.equals(report.getUserId())) throw new BusinessException(ResultCode.FORBIDDEN);
        if (!"DRAFT".equals(report.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "报告已定稿，无法修改或重复提交");
        }
        return report;
    }

    @Transactional
    public ReportVO updateContent(UpdateRequest request, Long userId) {
        Report report = requireDraft(request.getId(), userId);
        report.setContent(request.getContent());
        reportMapper.updateById(report);
        return toVO(report);
    }

    @Transactional
    public void submit(Long reportId, Long userId) {
        Report report = requireDraft(reportId, userId);
        report.setStatus("SUBMITTED");
        reportMapper.updateById(report);
    }

    public List<ReportVO> listByUser(Long userId, Long projectId, String type) {
        LambdaQueryWrapper<Report> qw = new LambdaQueryWrapper<Report>()
                .eq(Report::getUserId, userId)
                .orderByDesc(Report::getReportDate);
        if (projectId != null) qw.eq(Report::getProjectId, projectId);
        if (type != null) qw.eq(Report::getType, type);
        return reportMapper.selectList(qw).stream().map(this::toVO).collect(Collectors.toList());
    }

    public ReportVO getById(Long reportId) {
        Report report = reportMapper.selectById(reportId);
        if (report == null) throw new BusinessException(ResultCode.NOT_FOUND);
        return toVO(report);
    }

    public StatsVO getProjectStats(Long projectId) {
        LocalDate today = LocalDate.now();
        LocalDate weekAgo = today.minusDays(6);
        DateTimeFormatter dateFmt = DateTimeFormatter.ofPattern("MM-dd");

        // 1. Weekly completed trend
        List<WeeklyItem> weeklyCompleted = new ArrayList<>();
        Map<LocalDate, Set<Long>> dailyCount = new HashMap<>();
        for (IssueVersion v : reportMapper.completions(projectId, weekAgo.atStartOfDay(), today.plusDays(1).atStartOfDay())) {
            dailyCount.computeIfAbsent(v.getCreatedAt().toLocalDate(), key -> new HashSet<>()).add(v.getIssueId());
        }
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            WeeklyItem item = new WeeklyItem();
            item.setDate(d.format(dateFmt));
            item.setCount(dailyCount.getOrDefault(d, Set.of()).size());
            weeklyCompleted.add(item);
        }

        // 2. Member distribution (all-time DONE issues)
        List<MemberItem> memberDistribution = new ArrayList<>();
        List<Issue> allDoneIssues = issueMapper.selectList(
            new LambdaQueryWrapper<Issue>()
                .eq(Issue::getProjectId, projectId)
                .eq(Issue::getStatus, "DONE")
        );
        Map<Long, Long> memberCount = allDoneIssues.stream()
            .filter(i -> i.getAssigneeId() != null)
            .collect(Collectors.groupingBy(Issue::getAssigneeId, Collectors.counting()));
        // v2.22.4：原来是每个成员 selectById 一次，100 人项目上就是 100 条 SQL；
        // 一次批量取回（条数与人数无关）。
        Map<Long, User> memberUsers = new HashMap<>();
        if (!memberCount.isEmpty()) {
            userMapper.selectBatchIds(memberCount.keySet()).forEach(user -> memberUsers.put(user.getId(), user));
        }
        for (Map.Entry<Long, Long> entry : memberCount.entrySet()) {
            User user = memberUsers.get(entry.getKey());
            MemberItem item = new MemberItem();
            item.setUsername(user != null ? user.getUsername() : "未知");
            item.setCount(entry.getValue().intValue());
            memberDistribution.add(item);
        }
        memberDistribution.sort((a, b) -> Integer.compare(b.getCount(), a.getCount()));

        // 3. Sprint velocity (last 3 completed sprints)
        List<SprintVelocityItem> sprintVelocity = new ArrayList<>();
        List<Sprint> completedSprints = sprintMapper.selectList(
            new LambdaQueryWrapper<Sprint>()
                .eq(Sprint::getProjectId, projectId)
                .eq(Sprint::getStatus, "COMPLETED")
                .orderByDesc(Sprint::getEndDate)
                .last("LIMIT 3")
        );
        // v2.22.4：原来是每个迭代 2 条 selectCount；这里一次把这几轮的条目取回来数（最多 3 轮）
        Map<Long, long[]> sprintCounts = new HashMap<>();
        if (!completedSprints.isEmpty()) {
            List<Long> sprintIds = completedSprints.stream().map(Sprint::getId).toList();
            for (Issue issue : issueMapper.selectList(new LambdaQueryWrapper<Issue>()
                    .eq(Issue::getProjectId, projectId)
                    .in(Issue::getSprintId, sprintIds)
                    .select(Issue::getId, Issue::getSprintId, Issue::getStatus))) {
                long[] counts = sprintCounts.computeIfAbsent(issue.getSprintId(), key -> new long[2]);
                counts[0]++;
                if ("DONE".equals(issue.getStatus())) counts[1]++;
            }
        }
        for (Sprint s : completedSprints) {
            SprintVelocityItem item = new SprintVelocityItem();
            item.setSprintName(s.getName());
            long[] counts = sprintCounts.getOrDefault(s.getId(), new long[2]);
            item.setTotalPoints((int) counts[0]);
            item.setCompletedPoints((int) counts[1]);
            sprintVelocity.add(item);
        }

        StatsVO vo = new StatsVO();
        vo.setWeeklyCompleted(weeklyCompleted);
        vo.setMemberDistribution(memberDistribution);
        vo.setSprintVelocity(sprintVelocity);

        // === 新增：通用数据（不依赖已完成状态）===

        // 4. 任务类型分布（STORY / BUG / TASK）
        List<TypeDistItem> typeDistribution = new ArrayList<>();
        List<Issue> allIssues = issueMapper.selectList(
            new LambdaQueryWrapper<Issue>().eq(Issue::getProjectId, projectId));
        Map<String, Long> typeCountMap = allIssues.stream()
            .collect(Collectors.groupingBy(Issue::getType, Collectors.counting()));
        for (String type : List.of("STORY", "TASK", "BUG")) {
            TypeDistItem item = new TypeDistItem();
            item.setType(type);
            item.setLabel("STORY".equals(type) ? "需求" : "BUG".equals(type) ? "缺陷" : "任务");
            item.setCount(typeCountMap.getOrDefault(type, 0L).intValue());
            typeDistribution.add(item);
        }
        vo.setTypeDistribution(typeDistribution);

        // 5. 状态概览
        StatusOverview statusOverview = new StatusOverview();
        statusOverview.setTodoCount((int) allIssues.stream().filter(i -> "TODO".equals(i.getStatus()) || (i.getType() == null ? false : ("BUG".equals(i.getType()) && "NEW".equals(i.getBugStatus())))).count());
        statusOverview.setInProgressCount((int) allIssues.stream().filter(i -> "IN_PROGRESS".equals(i.getStatus())).count());
        statusOverview.setDoneCount((int) allIssues.stream().filter(i -> "DONE".equals(i.getStatus())).count());
        statusOverview.setTotalCount(allIssues.size());
        vo.setStatusOverview(statusOverview);

        // 6. 每日活动（创建 + 更新）
        List<WeeklyActivityItem> weeklyActivity = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            long created = allIssues.stream()
                .filter(it -> it.getCreatedAt() != null && it.getCreatedAt().toLocalDate().equals(d))
                .count();
            long updated = allIssues.stream()
                .filter(it -> it.getUpdatedAt() != null && it.getUpdatedAt().toLocalDate().equals(d)
                    && (it.getCreatedAt() == null || !it.getCreatedAt().toLocalDate().equals(d)))
                .count();
            WeeklyActivityItem item = new WeeklyActivityItem();
            item.setDate(d.format(dateFmt));
            item.setCreated((int) created);
            item.setUpdated((int) updated);
            weeklyActivity.add(item);
        }
        vo.setWeeklyActivity(weeklyActivity);

        return vo;
    }

    private ReportVO toVO(Report report) {
        User user = userMapper.selectById(report.getUserId());
        Project project = projectMapper.selectById(report.getProjectId());
        ReportVO vo = new ReportVO();
        vo.setId(report.getId());
        vo.setUserId(report.getUserId());
        vo.setUsername(user != null ? user.getUsername() : "");
        vo.setProjectId(report.getProjectId());
        vo.setProjectName(project != null ? project.getName() : "");
        vo.setType(report.getType());
        vo.setReportDate(report.getReportDate());
        vo.setContent(report.getContent());
        vo.setStatus(report.getStatus());
        vo.setCreatedAt(report.getCreatedAt());
        vo.setUpdatedAt(report.getUpdatedAt());
        return vo;
    }
}
