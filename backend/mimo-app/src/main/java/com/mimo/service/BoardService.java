package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mimo.support.RowCaches;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.BoardDTO.*;
import com.mimo.dto.BoardSyncEvent;
import com.mimo.dto.IssueDTO;
import com.mimo.dto.IssueDTO.IssueVO;
import com.mimo.dto.IssueDTO.IssueLabelVO;
import com.mimo.entity.*;
import com.mimo.mapper.*;
import com.mimo.util.BoardColumnRules;
import com.mimo.util.IssueTimerUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class BoardService {

    private final BoardColumnMapper boardColumnMapper;
    private final IssueMapper issueMapper;
    private final IssueLabelMapper issueLabelMapper;
    private final UserMapper userMapper;
    private final ActivityLogMapper activityLogMapper;
    private final ActivityLogService activityLogService;
    private final NotificationService notificationService;
    private final WebSocketService webSocketService;
    private final WorkflowService workflowService;
    private final IssueReviewService issueReviewService;
    private final DeliveryAnalyticsService deliveryAnalyticsService;
    private final IssueVersionService versions;

    public BoardVO getBoard(Long projectId) {
        List<BoardColumn> columns = boardColumnMapper.selectList(
                new LambdaQueryWrapper<BoardColumn>().eq(BoardColumn::getProjectId, projectId)
                        .orderByAsc(BoardColumn::getSortOrder));
        List<Issue> issues = issueMapper.selectList(
                new LambdaQueryWrapper<Issue>().eq(Issue::getProjectId, projectId));

        // 收集所有相关用户
        Set<Long> userIds = new HashSet<>();
        issues.forEach(i -> {
            if (i.getAssigneeId() != null) userIds.add(i.getAssigneeId());
            if (i.getReporterId() != null) userIds.add(i.getReporterId());
        });
        Map<Long, User> userMap = userIds.isEmpty() ? Collections.emptyMap() :
                userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(User::getId, u -> u));

        // 收集标签
        List<Long> issueIds = issues.stream().map(Issue::getId).collect(Collectors.toList());
        Map<Long, List<IssueLabelVO>> labelMap = new HashMap<>();
        if (!issueIds.isEmpty()) {
            issueLabelMapper.selectList(
                    new LambdaQueryWrapper<IssueLabel>().in(IssueLabel::getIssueId, issueIds))
                    .forEach(l -> labelMap.computeIfAbsent(l.getIssueId(), k -> new ArrayList<>())
                            .add(toLabelVO(l)));
        }

        // 无列归属的任务（历史数据、导入数据、或直接调 API 创建时没传 columnId）统一归到第一列。
        // 不能直接 Collectors.groupingBy(Issue::getColumnId)：key 为 null 时 JDK 会抛
        // NullPointerException("element cannot be mapped to a null key")，导致整个看板 500。
        Long fallbackColumnId = columns.isEmpty() ? -1L : columns.get(0).getId();
        Map<Long, List<Issue>> issueMap = issues.stream()
                .collect(Collectors.groupingBy(
                        i -> i.getColumnId() != null ? i.getColumnId() : fallbackColumnId));

        // 哪些列没接进工作流（v2.22.28，BUG-203）：让列头能提前说"这列任务卡进不来也出不去"，
        // 而不是等用户拖一下被 400 打回来。一次查询算完所有列，别在循环里问。
        Map<Long, List<String>> missingFromWorkflows = workflowService.findColumnsMissingFromWorkflows(
                projectId, columns.stream().map(BoardColumn::getId).collect(Collectors.toList()));

        List<ColumnVO> columnVOs = columns.stream().map(col -> {
            ColumnVO cvo = new ColumnVO();
            cvo.setId(col.getId());
            cvo.setName(col.getName());
            cvo.setColor(col.getColor());
            cvo.setSortOrder(col.getSortOrder());
        cvo.setIsTerminal(BoardColumnRules.isTerminal(col));
            cvo.setNotInWorkflows(missingFromWorkflows.getOrDefault(col.getId(), new ArrayList<>()));
            List<Issue> colIssues = issueMap.getOrDefault(col.getId(), new ArrayList<>());
            colIssues.sort(Comparator.comparing(Issue::getSortOrder, Comparator.nullsLast(Integer::compareTo)));
            cvo.setIssues(colIssues.stream().map(i -> toIssueVO(i, userMap, labelMap)).collect(Collectors.toList()));
            return cvo;
        }).collect(Collectors.toList());

        BoardVO board = new BoardVO();
        board.setProjectId(projectId);
        board.setColumns(columnVOs);
        board.setPendingReviewIssueIds(issueReviewService.pendingIssueIds(issueIds));
        return board;
    }

    /**
     * 建列 = 同时把它接进项目的在用工作流（v2.22.26，BUG-200）。
     *
     * <p>不接的后果是实测出来的：新列建好、卡片拖过去，后端直接 400
     * 「工作流不允许从「进行中」转换到「探针新列」」——列在界面上和别的列一模一样，
     * 却永远拖不进卡。所以建列顺手补节点与连线（非终态列 → 新列，新列 → 终态列）。</p>
     */
    @Transactional
    public BoardColumn createColumn(CreateColumnRequest request) {
        BoardColumn col = new BoardColumn();
        col.setProjectId(request.getProjectId());
        col.setName(request.getName());
        col.setColor(request.getColor() != null ? request.getColor() : "#409EFF");
        int maxSort = boardColumnMapper.selectList(
                new LambdaQueryWrapper<BoardColumn>().eq(BoardColumn::getProjectId, request.getProjectId()))
                .stream().mapToInt(BoardColumn::getSortOrder).max().orElse(-1);
        col.setSortOrder(request.getSortOrder() != null ? request.getSortOrder() : maxSort + 1);
        col.setIsTerminal(toTerminalFlag(request.getIsTerminal(), request.getName()));
        boardColumnMapper.insert(col);
        workflowService.attachColumnToWorkflows(request.getProjectId(), col);
        return col;
    }

    public void updateColumn(UpdateColumnRequest request) {
        BoardColumn col = boardColumnMapper.selectById(request.getId());
        if (col == null) throw new BusinessException(ResultCode.COLUMN_NOT_FOUND);
        if (request.getName() != null) col.setName(request.getName());
        if (request.getColor() != null) col.setColor(request.getColor());
        if (request.getSortOrder() != null) col.setSortOrder(request.getSortOrder());
        if (request.getIsTerminal() != null) col.setIsTerminal(request.getIsTerminal() ? 1 : 0);
        boardColumnMapper.updateById(col);
    }

    /**
     * 建列时定下终态标记。
     *
     * <p>请求没指定就**按列名推断一次并写进去**：这是旧行为的延续（建一个叫「已完成」的列仍然是终态），
     * 但一旦落库，以后改名字就不会再悄悄改变完成率与验收门禁。</p>
     */
    private Integer toTerminalFlag(Boolean explicit, String name) {
        if (explicit != null) return explicit ? 1 : 0;
        return BoardColumnRules.isTerminalName(name) ? 1 : 0;
    }

    /**
     * 删列 = 连同工作流里的节点与连线一起清（v2.22.26，BUG-201）。
     *
     * <p>以前只删 {@code board_columns} 那行，工作流 JSON 里还留着指向它的节点与连线，
     * 设计器画布上就出现"点了没反应"的幽灵节点。</p>
     */
    @Transactional
    public void deleteColumn(Long columnId) {
        // 与恢复工作项串行，拿到列锁后再数卡。
        BoardColumn col = boardColumnMapper.selectOne(new LambdaQueryWrapper<BoardColumn>()
                .eq(BoardColumn::getId, columnId).last("FOR UPDATE"));
        if (issueMapper.exists(new LambdaQueryWrapper<Issue>().eq(Issue::getColumnId, columnId))) {
            throw new BusinessException(ResultCode.CONFLICT, "该列下还有任务，无法删除");
        }
        boardColumnMapper.deleteById(columnId);
        if (col != null) {
            workflowService.detachColumnFromWorkflows(col.getProjectId(), columnId);
        }
    }

    /**
     * 按给定顺序重排列（数组下标就是新的 {@code sort_order}）。
     *
     * <p>这里必须自己把"这些列是不是同一个项目"查一遍：控制器只拿**第一个** id 去校验项目成员
     * （{@code BoardController#sortColumns}），所以夹带别的项目的列 id 时，第一列合法、后面的
     * 却可能属于别人的项目——实测一个只管项目 1 的账号把项目 296 的列顺序改掉了（BUG-184）。
     * 校验放在服务里，是因为只有这里才知道每一列真正的 {@code projectId}。</p>
     *
     * <p>另外两条口径：id 不存在**直接报错**（以前 `if (col != null)` 静默跳过，等于"发了 5 个
     * id、改了 3 个、还回你 200"），同一个 id 重复出现也报错（否则同一列会被写成两个顺序，最后
     * 一个生效，顺序就成了"看运气"）。</p>
     */
    @Transactional
    public void sortColumns(List<Long> columnIds) {
        if (columnIds == null || columnIds.isEmpty()) return;
        if (new HashSet<>(columnIds).size() != columnIds.size()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "列的 id 有重复，无法排序");
        }
        Map<Long, BoardColumn> byId = new HashMap<>();
        for (BoardColumn col : boardColumnMapper.selectBatchIds(columnIds)) {
            byId.put(col.getId(), col);
        }
        Long projectId = null;
        for (Long id : columnIds) {
            BoardColumn col = byId.get(id);
            if (col == null) {
                throw new BusinessException(ResultCode.COLUMN_NOT_FOUND, "看板列不存在（id=" + id + "），无法排序");
            }
            if (projectId == null) {
                projectId = col.getProjectId();
            } else if (!projectId.equals(col.getProjectId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "这些列不属于同一个项目，无法一起排序");
            }
        }
        for (int i = 0; i < columnIds.size(); i++) {
            BoardColumn col = byId.get(columnIds.get(i));
            col.setSortOrder(i);
            boardColumnMapper.updateById(col);
        }
    }

    @Transactional
    public void moveIssue(Long issueId, Long targetColumnId, Integer sortOrder, Long operatorId) {
        Issue issue = issueMapper.lockForTransition(issueId);
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);

        Long oldColumnId = issue.getColumnId();
        String previous = issue.getStatus();
        BoardColumn target = prepareMove(issue, targetColumnId, sortOrder, operatorId);
        issueMapper.updateById(issue);
        RowCaches.invalidateAll();
        if (!java.util.Objects.equals(oldColumnId, issue.getColumnId()) || !java.util.Objects.equals(previous, issue.getStatus())) {
            boolean completed = !"DONE".equals(previous) && "DONE".equals(issue.getStatus());
            versions.recordCurrent(issue, operatorId, completed ? "COMPLETED" : "BOARD_MOVE", "移动到" + target.getName());
        }
        recordMove(issue, oldColumnId, target, operatorId);
    }

    public record CompletionOption(Long id, String name) {}

    public List<CompletionOption> completionOptions(Long issueId, Long operatorId) {
        Issue issue = issueMapper.selectById(issueId);
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        return completionOptions(issue, operatorId);
    }

    // 只返回此人现在能进入的终态。预览不替代写入时的重新校验。
    private List<CompletionOption> completionOptions(Issue issue, Long operatorId) {
        enforceReviewGate(issue);
        List<CompletionOption> choices = new ArrayList<>();
        BusinessException blocked = null;
        for (BoardColumn col : boardColumnMapper.selectList(new LambdaQueryWrapper<BoardColumn>()
                .eq(BoardColumn::getProjectId, issue.getProjectId()).orderByAsc(BoardColumn::getSortOrder))) {
            if (!BoardColumnRules.isTerminal(col)) continue;
            try {
                validateMove(issue, col, operatorId);
                choices.add(new CompletionOption(col.getId(), col.getName()));
            } catch (BusinessException e) {
                if (blocked == null) blocked = e;
            }
        }
        if (choices.isEmpty()) {
            if (blocked != null) throw blocked;
            throw new BusinessException(ResultCode.CONFLICT, "看板没有终态列，请先在列设置中指定终态");
        }
        return choices;
    }

    Long uniqueCompletionColumn(Issue issue, Long operatorId) {
        List<CompletionOption> choices = completionOptions(issue, operatorId);
        if (choices.size() != 1) throw new BusinessException(ResultCode.CONFLICT, "有多个可用终态，请选择目标列");
        return choices.get(0).id();
    }

    private void validateMove(Issue issue, BoardColumn target, Long operatorId) {
        Long source = issue.getColumnId();
        if (source == null) {
            // 无归属卡在 getBoard 中显示在第一列。按同一位置校验，不能从 null 跳过工作流。
            BoardColumn first = boardColumnMapper.selectOne(new LambdaQueryWrapper<BoardColumn>()
                    .eq(BoardColumn::getProjectId, issue.getProjectId())
                    .orderByAsc(BoardColumn::getSortOrder).last("LIMIT 1"));
            if (first != null) source = first.getId();
        }
        workflowService.validateTransition(issue, source, target.getId(), operatorId);
        if ("BUG".equals(issue.getType())) {
            String from = issue.getBugStatus();
            String to = columnToBugStatus(target);
            if (from != null && !from.equals(to) && !isValidBugTransition(from, to)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "不能将缺陷从「" + bugStatusLabel(from) + "」状态返回到「" + bugStatusLabel(to) + "」状态");
            }
        }
    }

    // 调用方持有工作项行锁。在其他字段修改前检查原工作流及责任人，保存后再记录事件。
    BoardColumn prepareMove(Issue issue, Long targetColumnId, Integer sortOrder, Long operatorId) {
        BoardColumn target = boardColumnMapper.selectById(targetColumnId);
        if (target == null) throw new BusinessException(ResultCode.NOT_FOUND, "看板列不存在");
        if (!Objects.equals(target.getProjectId(), issue.getProjectId())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "看板列不属于这个任务所在的项目");
        }
        validateMove(issue, target, operatorId);
        if (BoardColumnRules.isTerminal(target)) enforceReviewGate(issue);
        Long issueId = issue.getId();

        // 这里**没有**再加一把列锁（v2.22.15 量过之后决定不加）。
        // 曾经担心"两张卡同时拖到第 0 位会都写成 0"（并列排序位），于是加过
        // `SELECT ... FROM board_columns WHERE id=? FOR UPDATE`。摘掉再量：
        // 单实例 40 并发 × 2 轮、跨实例 40 并发 × 2 轮，并列排序位**始终是 0**——
        // 因为下面这条 shiftSortOrdersFrom 是对"目标列里 >= 位置"的区间 UPDATE，
        // InnoDB 会给这段区间加 next-key 锁，同列插入本来就被它串行化了。
        // 也就是说并列这件事从来不是"没做"，而是**量了不成立**；锁只会白付延迟。
        // 现在这条不变式由探针钉着（`并发拖到列顶不留并列排序位`）：
        // 哪天漏了会红在探针上，而不是靠一把多余的锁兜着。

        // 先给"插进第 sortOrder 位"腾地方，再写自己（v2.22.14）。
        // 以前原样写前端给的 sortOrder，于是"拖到最上面"会和原位那张共用排序位，
        // 并列时按取出的顺序显示 —— 用户看到的是卡片没上去（界面在撒谎，只是平时不盯着看）。
        if (sortOrder != null) {
            issueMapper.shiftSortOrdersFrom(targetColumnId, sortOrder, issueId);
        }

        String oldStatus = issue.getStatus();
        issue.setColumnId(targetColumnId);
        if (sortOrder != null) issue.setSortOrder(sortOrder);
        issue.setStatus(columnToStatus(target));
        if ("BUG".equals(issue.getType())) issue.setBugStatus(columnToBugStatus(target));
        IssueTimerUtil.apply(issue, oldStatus);
        return target;
    }

    void recordMove(Issue issue, Long oldColumnId, BoardColumn target, Long operatorId) {
        logMoveActivity(issue, oldColumnId, target, operatorId);
        refreshSnapshotAfterCommit(issue.getProjectId());
        broadcastMove(issue.getProjectId(), issue.getId(), target.getId(), issue.getSortOrder());
    }

    /**
     * 事务提交之后再重算交付分析快照（v2.22.14）。
     *
     * <p>为什么要等提交：快照是"先删后插"的**派生数据**，以前它在移动的事务里跑，
     * 20 并发移动同一项目时这群 DELETE 会抢同一段间隙锁、互等成死锁，牺牲掉的是用户那次移动
     * （实测 20 个请求里 3 个因此失败，卡片没动）。放提交之后有两个好处：
     *
     * <ul>
     *   <li>读到的是**提交后**的数据 —— 这次移动不会被自己算漏（如果挪进一个独立事务但仍在提交前跑，
     *       就会看不见本次改动，快照反而落后一次）；</li>
     *   <li>刷新失败/超时只影响统计，用户的操作已经落库，日志里留一句 warn 就够了。</li>
     * </ul>
     *
     * <p>没有事务在跑时（比如将来有非事务的调用方）就直接刷，行为不变。
     */
    private void refreshSnapshotAfterCommit(Long projectId) {
        Runnable refresh = () -> {
            try {
                deliveryAnalyticsService.refreshTodaySnapshot(projectId);
            } catch (Exception e) {
                log.warn("刷新交付分析快照失败（不影响本次移动）, projectId={}", projectId, e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    refresh.run();
                }
            });
        } else {
            refresh.run();
        }
    }

    /**
     * Backward compatible review gate: issues without a review record retain old behavior.
     * Once a review is submitted, the latest round must be approved before reaching a terminal column.
     */
    private void enforceReviewGate(Issue issue) {
        IssueReview latest = issueReviewService.latest(issue.getId());
        if (latest != null && !"APPROVED".equals(latest.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "最新验收轮次尚未通过，不能将任务移到完成列");
        }
    }

    private void logMoveActivity(Issue issue, Long oldColumnId, BoardColumn targetCol, Long operatorId) {
        BoardColumn oldCol = oldColumnId != null ? boardColumnMapper.selectById(oldColumnId) : null;
        String detail = "将 " + issue.getIssueKey() + " 从 " +
                (oldCol != null ? oldCol.getName() : "未知") + " 移动到 " +
                (targetCol != null ? targetCol.getName() : "未知");
        ActivityLog log = new ActivityLog();
        log.setUserId(operatorId);
        log.setUsername(getUsername(operatorId));
        log.setProjectId(issue.getProjectId());
        log.setTargetType("ISSUE");
        log.setTargetId(issue.getId());
        log.setAction("MOVE");
        log.setDetail(detail);
        activityLogService.save(log);
    }

    private void broadcastMove(Long projectId, Long issueId, Long targetColumnId, Integer sortOrder) {
        try {
            webSocketService.sendBoardUpdate(projectId,
                    BoardSyncEvent.moved(projectId, issueId, targetColumnId, sortOrder));
        } catch (Exception e) { log.error("WebSocket广播移动事件失败, projectId={}", projectId, e); }
    }

    /**
     * 验证 BUG 状态转换是否合法
     */
    private boolean isValidBugTransition(String from, String to) {
        // 允许的 BUG 状态转换规则
        Map<String, Set<String>> transitions = Map.of(
            "NEW",         Set.of("CONFIRMED", "CLOSED"),
            "CONFIRMED",   Set.of("IN_PROGRESS"),
            "IN_PROGRESS", Set.of("RESOLVED"),
            "RESOLVED",    Set.of("VERIFIED", "REOPENED"),
            "VERIFIED",    Set.of("CLOSED"),
            "CLOSED",      Set.of("REOPENED"),
            "REOPENED",    Set.of("IN_PROGRESS")
        );
        Set<String> allowed = transitions.get(from);
        return allowed != null && allowed.contains(to);
    }

    /**
     * BUG 状态码 → 中文标签
     */
    private String bugStatusLabel(String status) {
        if (status == null) return "未知";
        switch (status) {
            case "NEW": return "新建";
            case "CONFIRMED": return "已确认";
            case "IN_PROGRESS": return "修复中";
            case "RESOLVED": return "已解决";
            case "VERIFIED": return "已验证";
            case "CLOSED": return "已关闭";
            case "REOPENED": return "重新打开";
            default: return status;
        }
    }

    /**
     * 列 → 通用 status。
     *
     * <p><b>终态列一律 DONE，不看列名</b>（v2.22.13）：以前只认名字里有「done/完成」，
     * 于是一个叫「已上线」的终态列拖进去反而变回 TODO——多终态根本没法存在。
     * 现在只要列被标成终态，卡片进去就是完成；不是终态列才去推「进行中/待办」。</p>
     */
    static String columnToStatus(BoardColumn column) {
        if (column == null) return "TODO";
        if (BoardColumnRules.isTerminal(column)) return "DONE";
        String lower = column.getName() == null ? "" : column.getName().toLowerCase();
        if (lower.contains("progress") || lower.contains("进行")) return "IN_PROGRESS";
        if (lower.contains("todo") || lower.contains("待办")) return "TODO";
        return "TODO";
    }

    /**
     * 列名 → BUG 的 bugStatus 映射
     * 待办列 → NEW, 进行中列 → IN_PROGRESS, 完成列 → CLOSED/VERIFIED
     */
    private String columnToBugStatus(BoardColumn column) {
        if (column == null) return "NEW";
        if (BoardColumnRules.isTerminal(column)) return "CLOSED";
        String lower = column.getName() == null ? "" : column.getName().toLowerCase();
        if (lower.contains("progress") || lower.contains("进行")) return "IN_PROGRESS";
        return "NEW"; // 待办列默认 NEW
    }

    private IssueVO toIssueVO(Issue issue, Map<Long, User> userMap, Map<Long, List<IssueLabelVO>> labelMap) {
        IssueVO vo = new IssueVO();
        vo.setId(issue.getId());
        vo.setIssueKey(issue.getIssueKey());
        vo.setTitle(issue.getTitle());
        vo.setDescription(issue.getDescription());
        vo.setType(issue.getType());
        vo.setPriority(issue.getPriority());
        vo.setStatus(issue.getStatus());
        vo.setColumnId(issue.getColumnId());
        // 进行中计时字段，前端据此实时渲染计时器
        vo.setInProgressStartedAt(issue.getInProgressStartedAt());
        vo.setInProgressSeconds(issue.getInProgressSeconds());
        vo.setSprintId(issue.getSprintId());
        vo.setDueDate(issue.getDueDate());
        vo.setDependencies(issue.getDependencies());
        vo.setSortOrder(issue.getSortOrder());
        vo.setStoryPoints(issue.getStoryPoints());
        vo.setSeverity(issue.getSeverity());
        vo.setStepsToRepro(issue.getStepsToRepro());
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
        if (issue.getAssigneeId() != null) {
            User u = userMap.get(issue.getAssigneeId());
            if (u != null) {
                vo.setAssigneeName(u.getUsername());
                vo.setAssigneeAvatar(u.getAvatar());
                // v2.22.39：卡上的人已经进不来时，卡片要说得出来（否则看板看起来一切正常）
                vo.setAssigneeStatus(u.getStatus() == null ? "ACTIVE" : u.getStatus());
            }
            vo.setAssigneeId(issue.getAssigneeId());
        }
        if (issue.getReporterId() != null) {
            User u = userMap.get(issue.getReporterId());
            if (u != null) vo.setReporterName(u.getUsername());
            vo.setReporterId(issue.getReporterId());
        }
        vo.setLabels(labelMap.getOrDefault(issue.getId(), List.of()));
        vo.setCreatedAt(issue.getCreatedAt());
        vo.setUpdatedAt(issue.getUpdatedAt());
        return vo;
    }

    private IssueLabelVO toLabelVO(IssueLabel label) {
        IssueLabelVO vo = new IssueLabelVO();
        vo.setId(label.getId());
        vo.setLabel(label.getLabel());
        vo.setColor(label.getColor());
        return vo;
    }

    private String getUsername(Long userId) {
        if (userId == null) return "系统";
        User user = userMapper.selectById(userId);
        return user != null ? user.getUsername() : "未知用户";
    }
}
