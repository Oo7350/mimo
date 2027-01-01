package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mimo.support.RowCaches;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.IssueDTO;
import com.mimo.dto.IssueDTO.*;
import com.mimo.entity.*;
import com.mimo.mapper.*;
import com.mimo.util.IssueTimerUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;
import com.mimo.dto.BoardSyncEvent;

@Service
@Slf4j
@RequiredArgsConstructor
public class IssueService {

    private final IssueMapper issueMapper;
    private final SprintMapper sprintMapper;
    private final IssueLabelMapper issueLabelMapper;
    private final BoardColumnMapper boardColumnMapper;
    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper projectMemberMapper;
    private final UserMapper userMapper;
    private final ActivityLogMapper activityLogMapper;
    private final ActivityLogService activityLogService;
    private final NotificationService notificationService;
    private final WebSocketService webSocketService;
    private final IssueVersionService issueVersionService;
    private final ObjectMapper objectMapper;
    private final IssueKeyAllocator issueKeyAllocator;
    private final BoardService boardService;

    // ---- BUG status transition rules ----
    private static final Map<String, Set<String>> BUG_TRANSITIONS = Map.of(
        "NEW",         Set.of("CONFIRMED", "CLOSED"),
        "CONFIRMED",   Set.of("IN_PROGRESS"),
        "IN_PROGRESS", Set.of("RESOLVED"),
        "RESOLVED",    Set.of("VERIFIED", "REOPENED"),
        "VERIFIED",    Set.of("CLOSED"),
        "CLOSED",      Set.of("REOPENED"),
        "REOPENED",    Set.of("IN_PROGRESS")
    );

    @Transactional
    public IssueVO create(CreateRequest request, Long reporterId) {
        Project project = projectMapper.selectById(request.getProjectId());
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        validateSprint(request.getProjectId(), request.getSprintId());
        validateAssignee(request.getProjectId(), request.getAssigneeId());

        // 任务编号在插入时分配（见 IssueKeyAllocator，KNOWN-004：撞号自动重新取号）
        Issue issue = new Issue();
        issue.setProjectId(request.getProjectId());
        issue.setColumnId(request.getColumnId());
        issue.setSprintId(request.getSprintId());
        issue.setTitle(request.getTitle());
        issue.setDescription(request.getDescription());
        issue.setType(request.getType());
        issue.setPriority(request.getPriority());
        issue.setStatus("TODO");
        issue.setAssigneeId(request.getAssigneeId());
        issue.setReporterId(reporterId);
        issue.setDueDate(request.getDueDate());
        issue.setStoryPoints(request.getStoryPoints());
        issue.setSeverity(request.getSeverity());
        issue.setStepsToRepro(request.getStepsToRepro());
        // 甘特图 — v2.9.3
        issue.setPlanStartDate(request.getPlanStartDate());
        issue.setPlanEndDate(request.getPlanEndDate());
        issue.setDependencies(request.getDependencies());
        // STORY fields
        issue.setUserRole(request.getUserRole());
        issue.setUserGoal(request.getUserGoal());
        issue.setBusinessValue(request.getBusinessValue());
        issue.setAcceptanceCriteria(IssueDTO.toJson(request.getAcceptanceCriteria()));
        issue.setEpic(request.getEpic());
        issue.setParentId(request.getParentId());
        // BUG fields
        issue.setBugStatus("BUG".equals(request.getType()) ? "NEW" : null);
        issue.setEnvironment(request.getEnvironment());
        issue.setExpectedResult(request.getExpectedResult());
        issue.setActualResult(request.getActualResult());
        issue.setFoundVersion(request.getFoundVersion());
        issue.setFixedVersion(request.getFixedVersion());

        // Sort order — place at end of column
        int maxSort = 0;
        if (request.getColumnId() != null) {
            maxSort = issueMapper.selectList(
                    new LambdaQueryWrapper<Issue>().eq(Issue::getColumnId, request.getColumnId()))
                    .stream().mapToInt(Issue::getSortOrder).max().orElse(0);
        }
        issue.setSortOrder(maxSort + 1);

        // Validate parent: if parentId is set, parent must be a STORY
        if (request.getParentId() != null) {
            Issue parent = issueMapper.selectById(request.getParentId());
            if (parent == null || !"STORY".equals(parent.getType())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "父级必须是一个故事(STORY)");
            }
        }

        String key = issueKeyAllocator.insertWithAllocatedKey(issue, project.getKey());
        issueVersionService.recordCurrent(issue, reporterId, "CREATE", "创建初始版本");
        if (issue.getAssigneeId() != null && !issue.getAssigneeId().equals(reporterId)) notifyAssignment(issue);

        // Activity log
        User reporter = userMapper.selectById(reporterId);
        ActivityLog actLog = new ActivityLog();
        actLog.setUserId(reporterId);
        actLog.setUsername(reporter != null ? reporter.getUsername() : "");
        actLog.setProjectId(issue.getProjectId());
        actLog.setTargetType("ISSUE");
        actLog.setTargetId(issue.getId());
        actLog.setAction("CREATE");
        actLog.setDetail("创建了" + typeLabel(issue.getType()) + " " + key + ": " + issue.getTitle());
        activityLogService.save(actLog);

        // Save labels
        if (request.getLabels() != null) {
            for (String label : request.getLabels()) {
                IssueLabel il = new IssueLabel();
                il.setIssueId(issue.getId());
                il.setLabel(label);
                il.setColor("#409EFF");
                issueLabelMapper.insert(il);
            }
        }

        // WebSocket broadcast
        try {
            webSocketService.sendBoardUpdate(project.getId(), BoardSyncEvent.created(project.getId(), getById(issue.getId())));
        } catch (Exception e) { log.error("WebSocket广播创建事件失败, projectId={}", project.getId(), e); }

        return getById(issue.getId());
    }

    public IssueVO getById(Long issueId) {
        // 鉴权那一步（ProjectAccessService.requireIssue）已经取过这一行了，这里直接用缓存里的
        Issue issue = RowCaches.issue(issueMapper, issueId);
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        // 批量预加载关联数据
        BatchContext ctx = buildBatchContext(List.of(issue));
        return toVO(issue, ctx);
    }

    private void notifyAdjustment(Issue issue, Long recipient, String detail) {
        Notification n = new Notification();
        n.setUserId(recipient);
        n.setType("ASSIGNED");
        n.setTitle("工作项安排变更");
        n.setContent(issue.getIssueKey() + " " + detail);
        n.setRelatedId(issue.getId());
        n.setRelatedType("ISSUE");
        n.setIsRead(0);
        notificationService.create(n);
    }

    private void notifyAssignment(Issue issue) {
        Notification n = new Notification();
        n.setUserId(issue.getAssigneeId());
        n.setType("ASSIGNED");
        n.setTitle("新任务分配");
        n.setContent("你被分配了" + typeLabel(issue.getType()) + " " + issue.getIssueKey() + ": " + issue.getTitle());
        n.setRelatedId(issue.getId());
        n.setRelatedType("ISSUE");
        n.setIsRead(0);
        notificationService.create(n);
    }

    @Transactional
    public void update(UpdateRequest request, Long operatorId) {
        updateInternal(request, operatorId, false, "DIRECT_EDIT", "直接编辑");
    }

    @Transactional
    public void reassignForSprint(Long id, Long assignee, Long operator, String reason) {
        UpdateRequest update = new UpdateRequest();
        update.setId(id);
        update.setAssigneeId(assignee);
        updateInternal(update, operator, false, "DIRECT_EDIT", "迭代改派：" + reason);
    }

    @Transactional
    public void applyApprovedChange(Long issueId, Map<String, Object> proposedChanges,
                                    Long reviewerId, String changeReason) {
        UpdateRequest request = objectMapper.convertValue(proposedChanges, UpdateRequest.class);
        request.setId(issueId);
        request.setClearFields(proposedChanges.entrySet().stream()
                .filter(entry -> entry.getValue() == null)
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet()));
        updateInternal(request, reviewerId, true, "CHANGE_APPROVED",
                changeReason == null || changeReason.isBlank() ? "变更申请已通过" : changeReason);
    }

    /**
     * 拒绝把任务挂到自己的子孙下面（v2.22.30 / BUG-213）。
     *
     * <p>顺着 parentId 往上走，撞到自己就说明这次写入会成环。深度上限 50 既防止脏数据里的
     * 长链拖慢更新，也避免"库已经成环"时这里自己转不出来。
     */
    private void requireAcyclicParent(Long issueId, Long parentId) {
        if (issueId == null || parentId == null) return;
        Long cursor = parentId;
        int hops = 0;
        while (cursor != null && hops++ < 50) {
            if (java.util.Objects.equals(cursor, issueId)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "不能把任务挂到它自己的子任务下面（父子关系会成环）");
            }
            Issue parent = issueMapper.selectById(cursor);
            cursor = parent == null ? null : parent.getParentId();
        }
    }

    // 普通编辑、快捷完成和详情页的换列都必须通过与拖动相同的校验。
    private BoardColumn applyTransition(Issue issue, UpdateRequest request, Long operatorId) {
        Long target = request.getColumnId();
        String status = request.getStatus();
        String bugStatus = request.getBugStatus();
        boolean closingBug = "BUG".equals(issue.getType()) && "CLOSED".equals(bugStatus);
        boolean completing = "DONE".equals(status) || closingBug;
        boolean changingColumn = target != null && !Objects.equals(target, issue.getColumnId());
        if (completing && !"DONE".equals(issue.getStatus()) && target == null) {
            target = boardService.uniqueCompletionColumn(issue, operatorId);
        }
        if (changingColumn || (completing && !"DONE".equals(issue.getStatus()))) {
            BoardColumn column = boardService.prepareMove(issue, target, 0, operatorId);
            if ((status != null && !status.equals(issue.getStatus()))
                    || (bugStatus != null && !bugStatus.equals(issue.getBugStatus()))) {
                throw new BusinessException(ResultCode.CONFLICT, "状态与目标列不一致，请刷新看板后重新选择");
            }
            return column;
        }

        if (status != null && !status.equals(issue.getStatus())) {
            if ("DONE".equals(issue.getStatus())) {
                throw new BusinessException(ResultCode.CONFLICT, "重新打开工作项时请选择非终态列");
            }
            if (!Set.of("TODO", "IN_PROGRESS").contains(status)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "未知工作项状态");
            }
            String old = issue.getStatus();
            issue.setStatus(status);
            IssueTimerUtil.apply(issue, old);
        }
        if (bugStatus != null && !bugStatus.equals(issue.getBugStatus())) {
            validateBugTransition(issue.getBugStatus(), bugStatus);
            issue.setBugStatus(bugStatus);
        }
        return null;
    }

    private void updateInternal(UpdateRequest request, Long operatorId, boolean allowGovernedChanges,
                                String versionSource, String changeSummary) {
        Issue issue = issueMapper.lockForTransition(request.getId());
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        // 在行锁内判断，避免批量弹窗打开后覆盖其他人刚保存的排期（含已完成卡）。
        if (Boolean.TRUE.equals(request.getOnlyIfUnscheduled()) && request.getSprintId() != null
                && issue.getSprintId() != null) {
            throw new BusinessException(ResultCode.CONFLICT, "该工作项已有迭代，已保留原排期。请刷新看板核对");
        }
        issueVersionService.ensureInitialSnapshot(issue, operatorId);

        boolean governedEdit = !allowGovernedChanges && hasGovernedChanges(request, issue);
        if (governedEdit && requiresChangeApproval(issue)) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "该工作项已进入 Sprint，请提交变更申请后再修改需求字段");
        }

        Long oldSprintId = issue.getSprintId();
        Long oldAssigneeId = issue.getAssigneeId();
        String oldStatus = issue.getStatus();
        String oldBugStatus = issue.getBugStatus();
        Long oldColumnId = issue.getColumnId();
        BoardColumn movedTo = applyTransition(issue, request, operatorId);
        if (governedEdit && "DONE".equals(oldStatus) && requiresChangeApproval(issue)) {
            throw new BusinessException(ResultCode.CONFLICT, "请先单独重开工作项，再提交需求变更申请");
        }
        if (changed(request.getSprintId(), issue.getSprintId())) {
            validateSprint(issue.getProjectId(), request.getSprintId());
        }

        if (request.getTitle() != null) issue.setTitle(request.getTitle());
        if (request.getDescription() != null) issue.setDescription(request.getDescription());
        if (request.getType() != null) issue.setType(request.getType());
        if (request.getPriority() != null) issue.setPriority(request.getPriority());
        if (request.getAssigneeId() != null) {
            if (!java.util.Objects.equals(request.getAssigneeId(), issue.getAssigneeId())) {
                validateAssignee(issue.getProjectId(), request.getAssigneeId());
            }
            issue.setAssigneeId(request.getAssigneeId());
        }
        if (request.getSprintId() != null) issue.setSprintId(request.getSprintId());
        if (request.getDueDate() != null) issue.setDueDate(request.getDueDate());
        if (request.getStoryPoints() != null) issue.setStoryPoints(request.getStoryPoints());
        if (request.getSeverity() != null) issue.setSeverity(request.getSeverity());
        if (request.getStepsToRepro() != null) issue.setStepsToRepro(request.getStepsToRepro());
        if (request.getPlanStartDate() != null) issue.setPlanStartDate(request.getPlanStartDate());
        if (request.getPlanEndDate() != null) issue.setPlanEndDate(request.getPlanEndDate());
        if (request.getDependencies() != null) issue.setDependencies(request.getDependencies());
        // STORY fields
        if (request.getUserRole() != null) issue.setUserRole(request.getUserRole());
        if (request.getUserGoal() != null) issue.setUserGoal(request.getUserGoal());
        if (request.getBusinessValue() != null) issue.setBusinessValue(request.getBusinessValue());
        if (request.getAcceptanceCriteria() != null) {
            issue.setAcceptanceCriteria(IssueDTO.toJson(request.getAcceptanceCriteria()));
        }
        if (request.getEpic() != null) issue.setEpic(request.getEpic());
        if (request.getParentId() != null) {
            Issue parent = issueMapper.selectById(request.getParentId());
            if (parent == null || !"STORY".equals(parent.getType())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "父级必须是一个故事(STORY)");
            }
            // v2.22.30（BUG-213）：以前只校验"父级是 STORY"，不校验会不会成环。
            // 两张 STORY 互设 parentId 两次普通更新就能做到，之后一次列表查询就无限递归成
            // StackOverflowError —— 那是 Error，全局异常处理器接不住，接口 500，而且只要数据
            // 还在就一直是 500（任务列表、看板、工作台全废）。
            requireAcyclicParent(issue.getId(), request.getParentId());
            issue.setParentId(request.getParentId());
        }
        // BUG fields
        if (request.getEnvironment() != null) issue.setEnvironment(request.getEnvironment());
        if (request.getExpectedResult() != null) issue.setExpectedResult(request.getExpectedResult());
        if (request.getActualResult() != null) issue.setActualResult(request.getActualResult());
        if (request.getFoundVersion() != null) issue.setFoundVersion(request.getFoundVersion());
        if (request.getFixedVersion() != null) issue.setFixedVersion(request.getFixedVersion());

        Set<String> clearFields = request.getClearFields() == null
                ? Collections.emptySet() : request.getClearFields();
        if (clearFields.contains("assigneeId")) issue.setAssigneeId(null);
        if (clearFields.contains("parentId")) issue.setParentId(null);
        if (clearFields.contains("description")) issue.setDescription(null);
        if (clearFields.contains("dueDate")) issue.setDueDate(null);
        if (clearFields.contains("storyPoints")) issue.setStoryPoints(null);
        if (clearFields.contains("sprintId")) issue.setSprintId(null);
        if (clearFields.contains("severity")) issue.setSeverity(null);
        if (clearFields.contains("stepsToRepro")) issue.setStepsToRepro(null);
        if (clearFields.contains("planStartDate")) issue.setPlanStartDate(null);
        if (clearFields.contains("planEndDate")) issue.setPlanEndDate(null);
        if (clearFields.contains("dependencies")) issue.setDependencies(null);
        if (clearFields.contains("acceptanceCriteria")) issue.setAcceptanceCriteria(null);
        if (clearFields.contains("userRole")) issue.setUserRole(null);
        if (clearFields.contains("userGoal")) issue.setUserGoal(null);
        if (clearFields.contains("businessValue")) issue.setBusinessValue(null);
        if (clearFields.contains("epic")) issue.setEpic(null);
        if (clearFields.contains("environment")) issue.setEnvironment(null);
        if (clearFields.contains("expectedResult")) issue.setExpectedResult(null);
        if (clearFields.contains("actualResult")) issue.setActualResult(null);
        if (clearFields.contains("foundVersion")) issue.setFoundVersion(null);
        if (clearFields.contains("fixedVersion")) issue.setFixedVersion(null);

        updateWithClearedFields(issue, clearFields);
        boolean completed = !"DONE".equals(oldStatus) && "DONE".equals(issue.getStatus());
        issueVersionService.recordCurrent(issue, operatorId, completed ? "COMPLETED" : versionSource, changeSummary);

        webSocketService.issueChanged(issue.getProjectId(), issue.getId(), "ISSUE_UPDATED");

        // Notifications
        if (operatorId != null) {
            User operator = userMapper.selectById(operatorId);
            Long newAssigneeId = request.getAssigneeId();

            // Assignee changed
            if (newAssigneeId != null && !newAssigneeId.equals(oldAssigneeId)) {
                notifyAssignment(issue);
                if (oldAssigneeId != null && !oldAssigneeId.equals(operatorId)
                        && !allowGovernedChanges) {
                    notifyAdjustment(issue, oldAssigneeId, "已改派给其他成员");
                }
            }
            if (allowGovernedChanges && !java.util.Objects.equals(oldSprintId, issue.getSprintId())
                    && issue.getAssigneeId() != null && !issue.getAssigneeId().equals(operatorId)) {
                notifyAdjustment(issue, issue.getAssigneeId(), "迭代变更已通过，请查看最新排期");
            }

            // Status changed by non-assignee
            String newStatus = issue.getStatus();
            if (newStatus != null && !newStatus.equals(oldStatus)
                && issue.getAssigneeId() != null
                && !issue.getAssigneeId().equals(operatorId)) {
                Notification n = new Notification();
                n.setUserId(issue.getAssigneeId());
                n.setType("STATUS_CHANGED");
                n.setTitle("任务状态变更");
                n.setContent("你负责的" + typeLabel(issue.getType()) + " " + issue.getIssueKey() + " 状态被更新为 " + newStatus);
                n.setRelatedId(issue.getId());
                n.setRelatedType("ISSUE");
                n.setIsRead(0);
                notificationService.create(n);

            }

            // BUG status changed
            if (request.getBugStatus() != null && !request.getBugStatus().equals(oldBugStatus)) {
                String label = typeLabel(issue.getType());
                ActivityLog blog = new ActivityLog();
                blog.setUserId(operatorId);
                blog.setUsername(operator != null ? operator.getUsername() : "");
                blog.setProjectId(issue.getProjectId());
                blog.setTargetType("ISSUE");
                blog.setTargetId(issue.getId());
                blog.setAction("BUG_STATUS");
                blog.setDetail(label + " " + issue.getIssueKey() + " 缺陷状态: " + oldBugStatus + " → " + request.getBugStatus());
                activityLogService.save(blog);
            }
        }

        if (movedTo != null) {
            boardService.recordMove(issue, oldColumnId, movedTo, operatorId);
        } else if (operatorId != null) {
            User operator = userMapper.selectById(operatorId);
            ActivityLog actLog = new ActivityLog();
            actLog.setUserId(operatorId);
            actLog.setUsername(operator != null ? operator.getUsername() : "");
            actLog.setProjectId(issue.getProjectId());
            actLog.setTargetType("ISSUE");
            actLog.setTargetId(issue.getId());
            actLog.setAction("UPDATE");
            actLog.setDetail("更新了" + typeLabel(issue.getType()) + " " + issue.getIssueKey());
            activityLogService.save(actLog);
        }
    }

    private void updateWithClearedFields(Issue issue, Set<String> clearFields) {
        if (clearFields.isEmpty()) {
            issueMapper.updateById(issue);
            RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
            return;
        }
        LambdaUpdateWrapper<Issue> update = new LambdaUpdateWrapper<Issue>()
                .eq(Issue::getId, issue.getId());
        if (clearFields.contains("assigneeId")) update.set(Issue::getAssigneeId, null);
        if (clearFields.contains("parentId")) update.set(Issue::getParentId, null);
        if (clearFields.contains("description")) update.set(Issue::getDescription, null);
        if (clearFields.contains("dueDate")) update.set(Issue::getDueDate, null);
        if (clearFields.contains("storyPoints")) update.set(Issue::getStoryPoints, null);
        if (clearFields.contains("sprintId")) update.set(Issue::getSprintId, null);
        if (clearFields.contains("severity")) update.set(Issue::getSeverity, null);
        if (clearFields.contains("stepsToRepro")) update.set(Issue::getStepsToRepro, null);
        if (clearFields.contains("planStartDate")) update.set(Issue::getPlanStartDate, null);
        if (clearFields.contains("planEndDate")) update.set(Issue::getPlanEndDate, null);
        if (clearFields.contains("dependencies")) update.set(Issue::getDependencies, null);
        if (clearFields.contains("acceptanceCriteria")) {
            update.set(Issue::getAcceptanceCriteria, null);
        }
        if (clearFields.contains("userRole")) update.set(Issue::getUserRole, null);
        if (clearFields.contains("userGoal")) update.set(Issue::getUserGoal, null);
        if (clearFields.contains("businessValue")) update.set(Issue::getBusinessValue, null);
        if (clearFields.contains("epic")) update.set(Issue::getEpic, null);
        if (clearFields.contains("environment")) update.set(Issue::getEnvironment, null);
        if (clearFields.contains("expectedResult")) update.set(Issue::getExpectedResult, null);
        if (clearFields.contains("actualResult")) update.set(Issue::getActualResult, null);
        if (clearFields.contains("foundVersion")) update.set(Issue::getFoundVersion, null);
        if (clearFields.contains("fixedVersion")) update.set(Issue::getFixedVersion, null);
        issueMapper.update(issue, update);
        RowCaches.invalidateAll();
    }

    private void validateSprint(Long projectId, Long sprintId) {
        if (sprintId == null) return;
        Sprint sprint = sprintMapper.lockById(sprintId);
        if (sprint == null || !projectId.equals(sprint.getProjectId())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "请选择本项目的有效迭代");
        }
        if ("COMPLETED".equals(sprint.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "迭代已结项，不能再加入工作项");
        }
    }

    private boolean requiresChangeApproval(Issue issue) {
        return issue.getSprintId() != null && !"DONE".equals(issue.getStatus());
    }

    private boolean hasGovernedChanges(UpdateRequest request, Issue issue) {
        return changed(request.getTitle(), issue.getTitle())
                || changed(request.getDescription(), issue.getDescription())
                || changed(request.getPriority(), issue.getPriority())
                || changed(request.getDueDate(), issue.getDueDate())
                || (issue.getDueDate() != null && request.getClearFields().contains("dueDate"))
                || changed(request.getStoryPoints(), issue.getStoryPoints())
                || changed(request.getSprintId(), issue.getSprintId())
                || changed(request.getPlanStartDate(), issue.getPlanStartDate())
                || changed(request.getPlanEndDate(), issue.getPlanEndDate())
                || changed(request.getDependencies(), issue.getDependencies())
                || changed(request.getUserRole(), issue.getUserRole())
                || changed(request.getUserGoal(), issue.getUserGoal())
                || changed(request.getBusinessValue(), issue.getBusinessValue())
                || changed(request.getAcceptanceCriteria(),
                        IssueDTO.parseAcceptanceCriteria(issue.getAcceptanceCriteria()));
    }

    private boolean changed(Object requested, Object current) {
        return requested != null && !Objects.equals(requested, current);
    }

    /**
     * 指派校验（v2.22.35）：只能指派给**这个项目的成员**。
     *
     * <p>以前前端下拉列的是"团队成员"，后端一个字都不校验 —— 于是「把某人从项目里移除」
     * 这件事没有任何实际意义：他照样能被指派、照样有活。现在项目成员名单是唯一口径，
     * 移除一个人之后他就不会被派到活（历史工作项还在，只是不会再新增给他）。
     *
     * <p>拒绝时把"该怎么做"直接说出来，别只给一句"参数错误"。
     */
    private void validateAssignee(Long projectId, Long assigneeId) {
        if (assigneeId == null) return;
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);

        // v2.22.39（BUG-233）：账号被停用 / 已删除的人**不能再接新活**。
        // 这一条以前不存在 —— 实测把新工作项指派给一个已停用的账号返回 200，
        // 那张卡此后永远不会有人动，而界面上一句提示都没有。判据和认证层同一个（status），
        // 但**不**因为"他是项目负责人"而跳过：负责人被停用一样接不了活。
        User candidate = userMapper.selectById(assigneeId);
        if (candidate == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND,
                    "要指派的人不存在（账号可能已被删除），请换一个人");
        }
        if (candidate.getStatus() != null && !"ACTIVE".equals(candidate.getStatus())) {
            throw new BusinessException(ResultCode.USER_DISABLED,
                    "「" + candidate.getUsername() + "」的账号已被停用，不能接新工作项。"
                            + "请先恢复他的账号，或者把他名下的活通过「账号管理 → 交接」转给别人。");
        }

        if (java.util.Objects.equals(project.getOwnerId(), assigneeId)) return; // 负责人天然算
        boolean member = projectMemberMapper.exists(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId)
                .eq(ProjectMember::getUserId, assigneeId));
        if (!member) {
            User u = userMapper.selectById(assigneeId);
            String name = u == null ? "这个人" : "「" + u.getUsername() + "」";
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    name + "还不是这个项目的成员，不能指派。请先在「项目成员」里把他加进来。");
        }
    }

    @Transactional
    public void delete(Long issueId, Long operatorId) {
        Issue issue = issueMapper.selectById(issueId);
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);

        Long projectId = issue.getProjectId();

        // 记录操作日志
        ActivityLog actLog = new ActivityLog();
        actLog.setUserId(operatorId);
        actLog.setUsername(getUsername(operatorId));
        actLog.setProjectId(projectId);
        actLog.setTargetType("ISSUE");
        actLog.setTargetId(issue.getId());
        actLog.setAction("DELETE");
        actLog.setDetail("删除了" + typeLabel(issue.getType()) + " " + issue.getIssueKey() + "（可在回收站恢复）");
        activityLogService.save(actLog);

        // v2.22.41：@TableLogic 只会把 deleted 置 1，**不写时间和人**。
        // 没有这两个字段，回收站连"这张卡是谁什么时候删的"都说不出来，
        // 也没法在恢复项目时区分"那次删除带走的卡"和"用户早先单独删掉的卡"。
        issueMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<Issue>()
                .eq("id", issueId)
                .set("deleted_at", java.time.LocalDateTime.now())
                .set("deleted_by", operatorId));

        // v2.22.45（BUG-245）：这里以前把这张卡的**子表全物理删掉** —— 评论、附件（还顺手删了
        // 磁盘文件）、标签、版本快照、变更申请、验收记录、通知，一个不留；同时"把子任务的
        // parentId 置空"（那段其实是死代码，见下）。
        //
        // 而这段代码的**上一行**才刚写下「（可在回收站恢复）」，界面上删卡的确认框也写着
        // 「会先落到「回收站」，在那里可以恢复」。实测（measure-2245.py，dev 库）：
        //   删卡前 评论 1 / 附件 1 / 版本 1 / 变更申请 1 / 验收 1
        //   删卡后 评论 0 / 附件 0 / 版本 0 / 变更申请 0 / 验收 0
        //   恢复后 评论 0 / 附件 0 / 版本 0 / 变更申请 0 / 验收 0
        //   （恢复后那 1 条版本是 `ensureInitialSnapshot` 新生成的 v1，不是原来的历史）
        // 也就是说「恢复」恢复出来的是一张空壳：讨论、附件、审批经过全没了，用户却以为能撤销。
        //
        // 现在改成**只打墓碑**（和 v2.22.41 删项目同一个口径）：卡不可见之后，它名下的这些行
        // 谁也读不到（所有读路径都先 requireIssue），但**一行都没丢** —— 恢复那一刻它们原样回来。
        // 真正该删干净的地方是「彻底删除」（RecycleBinPurgeService）：那里才删行、删磁盘文件、删通知。
        //
        // 子任务挂靠（BUG-247）：原来那段"把子任务的 parentId 置空"从来没生效过 ——
        // `updateById` 默认跳过 null 字段（FieldStrategy.NOT_NULL），把 parentId 设成 null 等于
        // 什么都没做。实测删掉父卡之后 `select id, parent_id from issues`，子任务的 parent_id
        // 还是父卡 id。现在干脆**不解除**：删卡是可恢复的，挂靠关系跟着卡一起留在墓碑里，
        // 恢复后子任务就还挂在原来的父卡下；墓碑期间子任务照常在看板上（它自己没删），
        // 详情里"父任务"那一项会显示「已删除」并指路回收站（前端同步改）。

        // 最后删除任务本身（v2.22.19：顺手写下"什么时候删的"）
        // 为什么不用 deleteById：逻辑删除只置 deleted=1，不碰任何时间列，
        // 而"保留期到没到"需要删除时间这个事实（见迁移 V32 的注释）。
        issueMapper.update(null, new LambdaUpdateWrapper<Issue>()
                .eq(Issue::getId, issueId)
                .set(Issue::getDeleted, 1)
                .set(Issue::getDeletedAt, java.time.LocalDateTime.now()));
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行

        // WebSocket 广播
        if (projectId != null) {
            try {
                webSocketService.sendBoardUpdate(projectId, BoardSyncEvent.deleted(projectId, issueId));
            } catch (Exception e) { log.error("WebSocket广播删除事件失败, projectId={}", projectId, e); }
        }
    }

    private String getUsername(Long userId) {
        if (userId == null) return "系统";
        User user = userMapper.selectById(userId);
        return user != null ? user.getUsername() : "未知用户";
    }

    public List<IssueVO> query(QueryRequest request) {
        return query(request, null);
    }

    public List<IssueVO> query(QueryRequest request, Collection<Long> allowedProjectIds) {
        if (allowedProjectIds != null && allowedProjectIds.isEmpty()) return List.of();
        LambdaQueryWrapper<Issue> qw = new LambdaQueryWrapper<>();
        if (allowedProjectIds != null) qw.in(Issue::getProjectId, allowedProjectIds);
        if (request.getProjectId() != null) qw.eq(Issue::getProjectId, request.getProjectId());
        if (request.getSprintId() != null) qw.eq(Issue::getSprintId, request.getSprintId());
        if (request.getAssigneeId() != null) qw.eq(Issue::getAssigneeId, request.getAssigneeId());
        if (request.getType() != null) qw.eq(Issue::getType, request.getType());
        if (request.getPriority() != null) qw.eq(Issue::getPriority, request.getPriority());
        if (request.getStatus() != null) qw.eq(Issue::getStatus, request.getStatus());
        if (request.getBugStatus() != null) qw.eq(Issue::getBugStatus, request.getBugStatus());
        if (request.getEpic() != null) qw.eq(Issue::getEpic, request.getEpic());
        if (request.getParentId() != null) qw.eq(Issue::getParentId, request.getParentId());
        if (request.getKeyword() != null) qw.and(w -> w.like(Issue::getTitle, request.getKeyword())
                .or().like(Issue::getIssueKey, request.getKeyword()));
        qw.orderByDesc(Issue::getCreatedAt);

        Page<Issue> page = new Page<>(request.getPage(), request.getSize());
        Page<Issue> result = issueMapper.selectPage(page, qw);
        List<Issue> issues = result.getRecords();
        BatchContext ctx = buildBatchContext(issues);
        return issues.stream().map(i -> toVO(i, ctx)).collect(Collectors.toList());
    }

    // ---- BUG status management ----

    @Transactional
    public void updateBugStatus(BugStatusRequest request, Long operatorId) {
        Issue issue = issueMapper.lockForTransition(request.getIssueId());
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        if (!"BUG".equals(issue.getType())) throw new BusinessException(ResultCode.BAD_REQUEST, "只有缺陷(BUG)才能更改缺陷状态");
        if ("CLOSED".equals(request.getBugStatus())) {
            boardService.moveIssue(issue.getId(), boardService.uniqueCompletionColumn(issue, operatorId), 0, operatorId);
            return;
        }
        validateBugTransition(issue.getBugStatus(), request.getBugStatus());
        issue.setBugStatus(request.getBugStatus());
        issueMapper.updateById(issue);
        webSocketService.issueChanged(issue.getProjectId(), issue.getId(), "ISSUE_UPDATED");
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
    }

    private void validateBugTransition(String from, String to) {
        Set<String> allowed = BUG_TRANSITIONS.get(from);
        if (allowed == null || !allowed.contains(to)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "不允许从 " + (from != null ? from : "无") + " 转换到 " + to);
        }
    }

    // ---- Acceptance Criteria management (STORY only) ----

    @Transactional
    public List<AcceptanceCriterion> addAcceptanceCriteria(Long issueId, AcceptanceCriteriaRequest req) {
        Issue issue = issueMapper.selectById(issueId);
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        if (!"STORY".equals(issue.getType())) throw new BusinessException(ResultCode.BAD_REQUEST, "只有故事(STORY)才能添加验收标准");
        assertAcceptanceCriteriaDirectEdit(issue);

        List<AcceptanceCriterion> list = IssueDTO.parseAcceptanceCriteria(issue.getAcceptanceCriteria());
        AcceptanceCriterion ac = new AcceptanceCriterion();
        ac.setId(UUID.randomUUID().toString().substring(0, 8));
        ac.setText(req.getText());
        ac.setDone(false);
        list.add(ac);

        issue.setAcceptanceCriteria(IssueDTO.toJson(list));
        issueMapper.updateById(issue);
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
        issueVersionService.recordCurrent(issue, issue.getReporterId(), "ACCEPTANCE_CRITERIA", "添加验收标准");
        webSocketService.issueChanged(issue.getProjectId(), issue.getId(), "ISSUE_UPDATED");
        return list;
    }

    @Transactional
    public List<AcceptanceCriterion> updateAcceptanceCriteria(Long issueId, String criteriaId, AcceptanceCriterion update) {
        Issue issue = issueMapper.selectById(issueId);
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        assertAcceptanceCriteriaDirectEdit(issue);

        List<AcceptanceCriterion> list = IssueDTO.parseAcceptanceCriteria(issue.getAcceptanceCriteria());
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getId().equals(criteriaId)) {
                if (update.getText() != null) list.get(i).setText(update.getText());
                list.get(i).setDone(update.isDone());
                break;
            }
        }

        issue.setAcceptanceCriteria(IssueDTO.toJson(list));
        issueMapper.updateById(issue);
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
        issueVersionService.recordCurrent(issue, issue.getReporterId(), "ACCEPTANCE_CRITERIA", "更新验收标准");
        webSocketService.issueChanged(issue.getProjectId(), issue.getId(), "ISSUE_UPDATED");
        return list;
    }

    @Transactional
    public List<AcceptanceCriterion> deleteAcceptanceCriteria(Long issueId, String criteriaId) {
        Issue issue = issueMapper.selectById(issueId);
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        assertAcceptanceCriteriaDirectEdit(issue);

        List<AcceptanceCriterion> list = IssueDTO.parseAcceptanceCriteria(issue.getAcceptanceCriteria());
        list.removeIf(c -> c.getId().equals(criteriaId));

        issue.setAcceptanceCriteria(IssueDTO.toJson(list));
        issueMapper.updateById(issue);
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
        issueVersionService.recordCurrent(issue, issue.getReporterId(), "ACCEPTANCE_CRITERIA", "删除验收标准");
        webSocketService.issueChanged(issue.getProjectId(), issue.getId(), "ISSUE_UPDATED");
        return list;
    }

    private void assertAcceptanceCriteriaDirectEdit(Issue issue) {
        if (requiresChangeApproval(issue)) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "该工作项已进入 Sprint，请通过变更申请修改验收标准");
        }
    }

    // ---- toVO helper ----

    // ---- Batch context for N+1 fix ----

    private static class BatchContext {
        Map<Long, User> userMap;
        Map<Long, BoardColumn> columnMap;
        Map<Long, List<IssueLabelVO>> labelMap;
        Map<Long, Issue> parentMap;
        Map<Long, List<Issue>> childrenMap;
        /** 正在递归的 STORY 链（防父子成环爆栈，v2.22.30 / BUG-213） */
        java.util.Set<Long> visiting = new HashSet<>();
    }

    private BatchContext buildBatchContext(List<Issue> issues) {
        BatchContext ctx = new BatchContext();
        if (issues.isEmpty()) {
            ctx.userMap = Collections.emptyMap();
            ctx.columnMap = Collections.emptyMap();
            ctx.labelMap = Collections.emptyMap();
            ctx.parentMap = Collections.emptyMap();
            ctx.childrenMap = Collections.emptyMap();
            return ctx;
        }

        // 批量加载用户
        Set<Long> userIds = new HashSet<>();
        issues.forEach(i -> {
            if (i.getAssigneeId() != null) userIds.add(i.getAssigneeId());
            if (i.getReporterId() != null) userIds.add(i.getReporterId());
        });
        ctx.userMap = userIds.isEmpty() ? Collections.emptyMap() :
                userMapper.selectBatchIds(userIds).stream().collect(Collectors.toMap(User::getId, u -> u));

        // 批量加载列
        Set<Long> columnIds = issues.stream()
                .map(Issue::getColumnId).filter(Objects::nonNull).collect(Collectors.toSet());
        ctx.columnMap = columnIds.isEmpty() ? Collections.emptyMap() :
                boardColumnMapper.selectBatchIds(columnIds).stream().collect(Collectors.toMap(BoardColumn::getId, c -> c));

        // 批量加载标签
        List<Long> issueIds = issues.stream().map(Issue::getId).collect(Collectors.toList());
        ctx.labelMap = new HashMap<>();
        if (!issueIds.isEmpty()) {
            issueLabelMapper.selectList(new LambdaQueryWrapper<IssueLabel>().in(IssueLabel::getIssueId, issueIds))
                    .forEach(l -> ctx.labelMap.computeIfAbsent(l.getIssueId(), k -> new ArrayList<>())
                            .add(toLabelVO(l)));
        }

        // 批量加载父任务
        Set<Long> parentIds = issues.stream()
                .map(Issue::getParentId).filter(Objects::nonNull).collect(Collectors.toSet());
        ctx.parentMap = parentIds.isEmpty() ? Collections.emptyMap() :
                issueMapper.selectBatchIds(parentIds).stream().collect(Collectors.toMap(Issue::getId, i -> i));

        // 批量加载子任务 (STORY 类型)
        List<Issue> storyIssues = issues.stream()
                .filter(i -> "STORY".equals(i.getType())).collect(Collectors.toList());
        ctx.childrenMap = new HashMap<>();
        if (!storyIssues.isEmpty()) {
            List<Long> storyIds = storyIssues.stream().map(Issue::getId).collect(Collectors.toList());
            issueMapper.selectList(new LambdaQueryWrapper<Issue>().in(Issue::getParentId, storyIds))
                    .forEach(child -> ctx.childrenMap.computeIfAbsent(child.getParentId(), k -> new ArrayList<>()).add(child));
        }

        return ctx;
    }

    private IssueLabelVO toLabelVO(IssueLabel label) {
        IssueLabelVO vo = new IssueLabelVO();
        vo.setId(label.getId());
        vo.setLabel(label.getLabel());
        vo.setColor(label.getColor());
        return vo;
    }

    private IssueVO toVO(Issue issue, BatchContext ctx) {
        IssueVO vo = new IssueVO();
        vo.setId(issue.getId());
        vo.setIssueKey(issue.getIssueKey());
        vo.setTitle(issue.getTitle());
        vo.setDescription(issue.getDescription());
        vo.setType(issue.getType());
        vo.setPriority(issue.getPriority());
        vo.setStatus(issue.getStatus());
        vo.setColumnId(issue.getColumnId());
        vo.setSprintId(issue.getSprintId());
        vo.setDueDate(issue.getDueDate());
        vo.setSortOrder(issue.getSortOrder());
        vo.setStoryPoints(issue.getStoryPoints());
        vo.setSeverity(issue.getSeverity());
        vo.setStepsToRepro(issue.getStepsToRepro());
        // 甘特图 — v2.9.3
        vo.setPlanStartDate(issue.getPlanStartDate());
        vo.setPlanEndDate(issue.getPlanEndDate());
        vo.setDependencies(issue.getDependencies());
        // STORY fields
        vo.setUserRole(issue.getUserRole());
        vo.setUserGoal(issue.getUserGoal());
        vo.setBusinessValue(issue.getBusinessValue());
        vo.setAcceptanceCriteria(IssueDTO.parseAcceptanceCriteria(issue.getAcceptanceCriteria()));
        vo.setEpic(issue.getEpic());
        vo.setParentId(issue.getParentId());
        // BUG fields
        vo.setBugStatus(issue.getBugStatus());
        vo.setEnvironment(issue.getEnvironment());
        vo.setExpectedResult(issue.getExpectedResult());
        vo.setActualResult(issue.getActualResult());
        vo.setFoundVersion(issue.getFoundVersion());
        vo.setFixedVersion(issue.getFixedVersion());
        vo.setProjectId(issue.getProjectId());

        if (issue.getColumnId() != null) {
            BoardColumn col = ctx.columnMap.get(issue.getColumnId());
            vo.setColumnName(col != null ? col.getName() : "");
        }
        if (issue.getAssigneeId() != null) {
            User u = ctx.userMap.get(issue.getAssigneeId());
            vo.setAssigneeName(u != null ? u.getUsername() : "");
            vo.setAssigneeAvatar(u != null ? u.getAvatar() : null);
            // v2.22.39：同上，列表与详情都要能说出"这个指派人已经进不来了"
            vo.setAssigneeStatus(u == null ? null
                    : (u.getStatus() == null ? "ACTIVE" : u.getStatus()));
            vo.setAssigneeId(issue.getAssigneeId());
        }
        if (issue.getReporterId() != null) {
            User u = ctx.userMap.get(issue.getReporterId());
            vo.setReporterName(u != null ? u.getUsername() : "");
            vo.setReporterId(issue.getReporterId());
        }
        // Labels
        vo.setLabels(ctx.labelMap.getOrDefault(issue.getId(), List.of()));

        // Parent info
        if (issue.getParentId() != null) {
            Issue parent = ctx.parentMap.get(issue.getParentId());
            if (parent != null) {
                vo.setParentIssueKey(parent.getIssueKey());
                vo.setParentTitle(parent.getTitle());
            }
        }

        // Sub-tasks (for STORY)
        if ("STORY".equals(issue.getType())) {
            List<Issue> children = ctx.childrenMap.get(issue.getId());
            if (children != null && !children.isEmpty() && ctx.visiting.add(issue.getId())) {
                // v2.22.30（BUG-213）：写入侧已经拒绝成环，这里是读取侧兜底 ——
                // 库里可能已经有环（历史数据/直接改库），而递归爆栈会让整个接口 500。
                // visiting 记录"这一支已经在栈上"，遇到重复节点就停，环不再放大。
                try {
                    vo.setSubTasks(children.stream().map(c -> toVO(c, ctx)).collect(Collectors.toList()));
                } finally {
                    ctx.visiting.remove(issue.getId());
                }
            }
        }

        vo.setCreatedAt(issue.getCreatedAt());
        vo.setUpdatedAt(issue.getUpdatedAt());
        // 进行中计时（v2.16.0）
        vo.setInProgressStartedAt(issue.getInProgressStartedAt());
        vo.setInProgressSeconds(issue.getInProgressSeconds());
        return vo;
    }

    // ---- label helpers ----

    static String typeLabel(String type) {
        if ("STORY".equals(type)) return "故事";
        if ("BUG".equals(type)) return "缺陷";
        return "任务";
    }

    public static String bugStatusLabel(String s) {
        if (s == null) return "";
        return switch (s) {
            case "NEW" -> "新建";
            case "CONFIRMED" -> "已确认";
            case "IN_PROGRESS" -> "修复中";
            case "RESOLVED" -> "已解决";
            case "VERIFIED" -> "已验证";
            case "CLOSED" -> "已关闭";
            case "REOPENED" -> "重新打开";
            default -> s;
        };
    }
}
