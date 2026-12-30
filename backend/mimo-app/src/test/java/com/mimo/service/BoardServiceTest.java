package com.mimo.service;

import com.mimo.common.BusinessException;
import com.mimo.dto.BoardDTO.BoardVO;
import com.mimo.dto.BoardDTO.ColumnVO;
import com.mimo.dto.BoardDTO.CreateColumnRequest;
import com.mimo.dto.BoardDTO.UpdateColumnRequest;
import com.mimo.entity.ActivityLog;
import com.mimo.entity.BoardColumn;
import com.mimo.entity.Issue;
import com.mimo.entity.IssueLabel;
import com.mimo.entity.IssueReview;
import com.mimo.entity.User;
import com.mimo.mapper.ActivityLogMapper;
import com.mimo.mapper.BoardColumnMapper;
import com.mimo.mapper.IssueLabelMapper;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BoardServiceTest {

    @Mock
    private BoardColumnMapper boardColumnMapper;
    @Mock
    private IssueMapper issueMapper;
    @Mock
    private IssueLabelMapper issueLabelMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private ActivityLogMapper activityLogMapper;
    @Mock
    private ActivityLogService activityLogService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private WebSocketService webSocketService;
    @Mock
    private WorkflowService workflowService;
    @Mock
    private IssueReviewService issueReviewService;
    @Mock
    private DeliveryAnalyticsService deliveryAnalyticsService;

    @Test
    void shouldMoveStoryAndSyncGenericStatus() {
        Issue issue = issue("STORY");
        when(issueMapper.lockForTransition(10L)).thenReturn(issue);
        when(boardColumnMapper.selectById(2L)).thenReturn(column(2L, "进行中"));
        when(boardColumnMapper.selectById(1L)).thenReturn(column(1L, "待办"));
        when(workflowService.validateTransition(issue, 1L, 2L, 9L)).thenReturn(true);
        when(userMapper.selectById(9L)).thenReturn(user(9L, "张三"));

        service().moveIssue(10L, 2L, 5, 9L);

        assertThat(issue.getColumnId()).isEqualTo(2L);
        assertThat(issue.getSortOrder()).isEqualTo(5);
        assertThat(issue.getStatus()).isEqualTo("IN_PROGRESS");
        verify(issueMapper).updateById(issue);
        verify(workflowService).validateTransition(issue, 1L, 2L, 9L);
        verify(deliveryAnalyticsService).refreshTodaySnapshot(3L);
        verify(webSocketService).sendBoardUpdate(eq(3L), any());

        ArgumentCaptor<ActivityLog> log = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogService).save(log.capture());
        assertThat(log.getValue().getAction()).isEqualTo("MOVE");
        assertThat(log.getValue().getDetail()).contains("待办").contains("进行中");
    }

    @Test
    void shouldBlockMoveToDoneWhenLatestReviewIsNotApproved() {
        Issue issue = issue("STORY");
        when(issueMapper.lockForTransition(10L)).thenReturn(issue);
        when(boardColumnMapper.selectById(2L)).thenReturn(column(2L, "已完成"));
        when(workflowService.validateTransition(issue, 1L, 2L, 9L)).thenReturn(true);
        IssueReview pending = new IssueReview();
        pending.setStatus("PENDING");
        when(issueReviewService.latest(10L)).thenReturn(pending);

        assertThatThrownBy(() -> service().moveIssue(10L, 2L, 0, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("验收");

        verify(issueMapper, never()).updateById(any());
        verify(activityLogService, never()).save(any());
    }

    @Test
    void shouldRejectIllegalBugStatusRollback() {
        Issue issue = issue("BUG");
        issue.setBugStatus("RESOLVED");
        when(issueMapper.lockForTransition(10L)).thenReturn(issue);
        when(boardColumnMapper.selectById(2L)).thenReturn(column(2L, "待办"));
        when(workflowService.validateTransition(issue, 1L, 2L, 9L)).thenReturn(true);

        assertThatThrownBy(() -> service().moveIssue(10L, 2L, 0, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不能将缺陷");

        verify(issueMapper, never()).updateById(any());
    }

    @Test
    void shouldCloseVerifiedBugAndMapGenericStatusToDone() {
        Issue issue = issue("BUG");
        issue.setBugStatus("VERIFIED");
        when(issueMapper.lockForTransition(10L)).thenReturn(issue);
        when(boardColumnMapper.selectById(2L)).thenReturn(column(2L, "已完成"));
        when(boardColumnMapper.selectById(1L)).thenReturn(column(1L, "待办"));
        when(workflowService.validateTransition(issue, 1L, 2L, 9L)).thenReturn(true);
        when(issueReviewService.latest(10L)).thenReturn(null);
        when(userMapper.selectById(9L)).thenReturn(user(9L, "李四"));

        service().moveIssue(10L, 2L, 0, 9L);

        assertThat(issue.getBugStatus()).isEqualTo("CLOSED");
        assertThat(issue.getStatus()).isEqualTo("DONE");
        verify(issueMapper).updateById(issue);
    }

    /**
     * v2.22.14：拖到第 N 位要先给这一位腾地方。
     * 以前原样写前端给的 sortOrder，于是"拖到最上面"会和新位置那张共用排序位，
     * 列内排序是稳定的 → 用户看到卡片还是排在下面（界面在撒谎）。
     */
    @Test
    void movingIssueShouldShiftOthersToMakeRoom() {
        Issue issue = issue("STORY");
        when(issueMapper.lockForTransition(10L)).thenReturn(issue);
        when(boardColumnMapper.selectById(2L)).thenReturn(column(2L, "进行中"));
        when(boardColumnMapper.selectById(1L)).thenReturn(column(1L, "待办"));
        when(workflowService.validateTransition(issue, 1L, 2L, 9L)).thenReturn(true);
        when(userMapper.selectById(9L)).thenReturn(user(9L, "张三"));

        service().moveIssue(10L, 2L, 0, 9L);

        verify(issueMapper).shiftSortOrdersFrom(2L, 0, 10L);
        assertThat(issue.getSortOrder()).isEqualTo(0);
    }

    @Test
    void movingWithoutSortOrderShouldNotShiftAnything() {
        Issue issue = issue("STORY");
        when(issueMapper.lockForTransition(10L)).thenReturn(issue);
        when(boardColumnMapper.selectById(2L)).thenReturn(column(2L, "进行中"));
        when(boardColumnMapper.selectById(1L)).thenReturn(column(1L, "待办"));
        when(workflowService.validateTransition(issue, 1L, 2L, 9L)).thenReturn(true);
        when(userMapper.selectById(9L)).thenReturn(user(9L, "张三"));

        service().moveIssue(10L, 2L, null, 9L);

        verify(issueMapper, never()).shiftSortOrdersFrom(anyLong(), any(), anyLong());
    }

    @Test
    void shouldRefuseDeletingColumnThatStillHasIssues() {        when(issueMapper.exists(any())).thenReturn(true);

        assertThatThrownBy(() -> service().deleteColumn(5L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还有任务");

        verify(boardColumnMapper, never()).deleteById(anyLong());
    }

    /** 看板列要带上"没接入工作流"的缺口（v2.22.28，BUG-203），列头才好提前提示 */
    @Test
    void shouldMarkColumnsMissingFromWorkflow() {
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(column(1L, "待办"), column(2L, "进行中")));
        when(issueMapper.selectList(any())).thenReturn(List.of());
        when(workflowService.findColumnsMissingFromWorkflows(any(), any()))
                .thenReturn(Map.of(2L, List.of("TASK", "BUG")));

        BoardVO board = service().getBoard(3L);

        assertThat(board.getColumns().get(0).getNotInWorkflows()).isEmpty();
        assertThat(board.getColumns().get(1).getNotInWorkflows()).containsExactly("TASK", "BUG");
    }

    @Test
    void shouldGroupBoardIssuesByColumnAndSortByOrder() {
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(column(1L, "待办"), column(2L, "进行中")));
        Issue second = issue(11L, 1L, 1);
        Issue first = issue(12L, 1L, 0);
        Issue third = issue(13L, 2L, 0);
        when(issueMapper.selectList(any())).thenReturn(List.of(second, first, third));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(7L, "张三"), user(8L, "李四")));
        IssueLabel label = new IssueLabel();
        label.setIssueId(11L);
        label.setLabel("性能");
        label.setColor("#f56c6c");
        when(issueLabelMapper.selectList(any())).thenReturn(List.of(label));

        BoardVO board = service().getBoard(3L);

        assertThat(board.getColumns()).hasSize(2);
        ColumnVO todo = board.getColumns().get(0);
        assertThat(todo.getIssues()).extracting(i -> i.getId()).containsExactly(12L, 11L);
        assertThat(todo.getIssues().get(1).getLabels()).hasSize(1);
        assertThat(board.getColumns().get(1).getIssues()).hasSize(1);
    }

    @Test
    void shouldCreateColumnWithDefaultColorAndNextSortOrder() {
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(column(1L, "待办"), column(2L, "进行中")));
        CreateColumnRequest request = new CreateColumnRequest();
        request.setProjectId(3L);
        request.setName("待验收");

        BoardColumn created = service().createColumn(request);

        assertThat(created.getColor()).isEqualTo("#409EFF");
        assertThat(created.getSortOrder()).isEqualTo(1);
        assertThat(created.getProjectId()).isEqualTo(3L);
        verify(boardColumnMapper).insert(created);
    }

    /**
     * v2.22.26（BUG-200）：建列必须同时接进工作流，否则新列永远拖不进卡。
     *
     * <p>这不是"顺手补一刀"——实测是拖一下就 400「工作流不允许从「进行中」转换到「新列」」，
     * 而界面上完全看不出这列和别的列有什么不同。</p>
     */
    @Test
    void shouldAttachNewColumnToProjectWorkflows() {
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(column(1L, "待办")));
        CreateColumnRequest request = new CreateColumnRequest();
        request.setProjectId(3L);
        request.setName("待验收");

        BoardColumn created = service().createColumn(request);

        verify(workflowService).attachColumnToWorkflows(3L, created);
    }

    /** v2.22.26（BUG-201）：删列要把工作流里的节点与连线一起清掉，别留幽灵节点 */
    @Test
    void shouldDetachColumnFromWorkflowsWhenDeleted() {
        BoardColumn column = column(5L, "临时列");
        column.setProjectId(3L);
        when(issueMapper.exists(any())).thenReturn(false);
        when(boardColumnMapper.selectOne(any())).thenReturn(column);

        service().deleteColumn(5L);

        verify(boardColumnMapper).deleteById(5L);
        verify(workflowService).detachColumnFromWorkflows(3L, 5L);
    }

    @Test
    void shouldRejectUpdatingMissingColumn() {
        when(boardColumnMapper.selectById(99L)).thenReturn(null);
        UpdateColumnRequest request = new UpdateColumnRequest();
        request.setId(99L);
        request.setName("新列名");

        assertThatThrownBy(() -> service().updateColumn(request))
                .isInstanceOf(BusinessException.class);

        verify(boardColumnMapper, never()).updateById(any());
    }

    @Test
    void shouldRewriteSortOrderByGivenSequence() {
        BoardColumn first = column(1L, "待办");
        first.setProjectId(1L);
        first.setSortOrder(5);
        BoardColumn second = column(2L, "进行中");
        second.setProjectId(1L);
        second.setSortOrder(9);
        // v2.22.17 起一次性批量取（要看每列的 projectId 才能判断"是不是同一个项目"），
        // 不再是逐个 selectById——所以这里 stub 的是 selectBatchIds。
        when(boardColumnMapper.selectBatchIds(any())).thenReturn(List.of(first, second));

        service().sortColumns(List.of(2L, 1L));

        assertThat(second.getSortOrder()).isZero();
        assertThat(first.getSortOrder()).isEqualTo(1);
        verify(boardColumnMapper, org.mockito.Mockito.times(2)).updateById(any());
    }

    @Test
    void shouldPutIssuesWithoutColumnIntoFirstColumn() {
        // 回归：column_id 为 null 的任务（导入数据 / 直接调 API 创建）曾让 Collectors.groupingBy
        // 抛 "element cannot be mapped to a null key"，整个看板接口 500。
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(column(1L, "待办"), column(2L, "进行中")));
        when(issueMapper.selectList(any())).thenReturn(List.of(issue(11L, null, null), issue(12L, 2L, 0)));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(7L, "张三"), user(8L, "李四")));
        when(issueLabelMapper.selectList(any())).thenReturn(List.of());

        BoardVO board = service().getBoard(3L);

        assertThat(board.getColumns()).hasSize(2);
        assertThat(board.getColumns().get(0).getIssues())
                .extracting(com.mimo.dto.IssueDTO.IssueVO::getId)
                .containsExactly(11L);
        assertThat(board.getColumns().get(1).getIssues())
                .extracting(com.mimo.dto.IssueDTO.IssueVO::getId)
                .containsExactly(12L);
    }

    @Test
    void shouldReturnEmptyColumnsWhenProjectHasNoBoard() {
        when(boardColumnMapper.selectList(any())).thenReturn(List.of());
        when(issueMapper.selectList(any())).thenReturn(List.of(issue(11L, null, null)));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of());
        when(issueLabelMapper.selectList(any())).thenReturn(List.of());

        BoardVO board = service().getBoard(3L);

        assertThat(board.getColumns()).isEmpty();
    }

    // ---- 列排序（v2.22.17，BUG-184）----
    // 控制器只拿第一个 id 校验项目成员，所以"夹带别的项目的列"这条口子必须在服务里堵住。

    @Test
    void sortColumnsRejectsColumnsFromDifferentProjects() {
        BoardColumn mine = column(1L, "待办");
        mine.setProjectId(1L);
        BoardColumn others = column(2L, "别人的列");
        others.setProjectId(296L);
        when(boardColumnMapper.selectBatchIds(any())).thenReturn(List.of(mine, others));

        assertThatThrownBy(() -> service().sortColumns(List.of(1L, 2L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不属于同一个项目");
        verify(boardColumnMapper, never()).updateById(any(BoardColumn.class));
    }

    @Test
    void sortColumnsRejectsUnknownColumnInsteadOfSkippingIt() {
        BoardColumn mine = column(1L, "待办");
        mine.setProjectId(1L);
        when(boardColumnMapper.selectBatchIds(any())).thenReturn(List.of(mine));

        assertThatThrownBy(() -> service().sortColumns(List.of(1L, 999L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("看板列不存在");
        verify(boardColumnMapper, never()).updateById(any(BoardColumn.class));
    }

    @Test
    void sortColumnsRejectsDuplicatedId() {
        assertThatThrownBy(() -> service().sortColumns(List.of(1L, 1L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("重复");
        verify(boardColumnMapper, never()).updateById(any(BoardColumn.class));
    }

    @Test
    void completionUsesFlagsAndChecksWorkflowWithoutMovingIssue() {
        Issue issue = issue("TASK");
        BoardColumn ordinary = column(1L, "完成准备");
        ordinary.setIsTerminal(0);
        BoardColumn allowed = column(2L, "已上线");
        allowed.setIsTerminal(1);
        BoardColumn blocked = column(3L, "发布");
        blocked.setIsTerminal(1);
        when(issueMapper.selectById(10L)).thenReturn(issue);
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(ordinary, blocked, allowed));
        when(workflowService.validateTransition(issue, 1L, 3L, 9L))
                .thenThrow(new BusinessException(com.mimo.common.ResultCode.FORBIDDEN, "责任人不符"));

        assertThat(service().completionOptions(10L, 9L))
                .containsExactly(new BoardService.CompletionOption(2L, "已上线"));
        assertThat(issue.getColumnId()).isEqualTo(1L);
        verify(issueMapper, never()).updateById(any());
    }

    @Test
    void noColumnUsesSameOriginAsBoardForWorkflowValidation() {
        Issue issue = issue("TASK");
        issue.setColumnId(null);
        when(issueMapper.lockForTransition(10L)).thenReturn(issue);
        when(boardColumnMapper.selectOne(any())).thenReturn(column(1L, "待办"));
        when(boardColumnMapper.selectById(2L)).thenReturn(column(2L, "进行中"));
        when(userMapper.selectById(9L)).thenReturn(user(9L, "张三"));

        service().moveIssue(10L, 2L, 0, 9L);
        verify(workflowService).validateTransition(issue, 1L, 2L, 9L);
        assertThat(issue.getInProgressStartedAt()).isNotNull();
    }

    @Test
    void reviewedAgainAfterPreviewCannotComplete() {
        Issue issue = issue("TASK");
        BoardColumn done = column(2L, "已发布");
        done.setIsTerminal(1);
        IssueReview pending = new IssueReview();
        pending.setStatus("PENDING");
        when(issueMapper.selectById(10L)).thenReturn(issue);
        when(issueMapper.lockForTransition(10L)).thenReturn(issue);
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(done));
        when(boardColumnMapper.selectById(2L)).thenReturn(done);
        when(issueReviewService.latest(10L)).thenReturn(null, pending);

        BoardService board = service();
        assertThat(board.completionOptions(10L, 9L)).hasSize(1);
        assertThatThrownBy(() -> board.moveIssue(10L, 2L, 0, 9L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("最新验收");
        verify(issueMapper, never()).updateById(any());
        verify(webSocketService, never()).sendBoardUpdate(any(), any());
    }

    private BoardService service() {
        return new BoardService(boardColumnMapper, issueMapper, issueLabelMapper, userMapper,
                activityLogMapper, activityLogService, notificationService, webSocketService, workflowService,
                issueReviewService, deliveryAnalyticsService, org.mockito.Mockito.mock(IssueVersionService.class));
    }

    private Issue issue(String type) {
        Issue issue = new Issue();
        issue.setId(10L);
        issue.setProjectId(3L);
        issue.setColumnId(1L);
        issue.setSortOrder(0);
        issue.setIssueKey("MIMO-10");
        issue.setType(type);
        issue.setStatus("TODO");
        return issue;
    }

    private Issue issue(Long id, Long columnId, Integer sortOrder) {
        Issue issue = new Issue();
        issue.setId(id);
        issue.setProjectId(3L);
        issue.setColumnId(columnId);
        issue.setSortOrder(sortOrder);
        issue.setIssueKey("MIMO-" + id);
        issue.setType("TASK");
        issue.setStatus("TODO");
        issue.setAssigneeId(id % 2 == 0 ? 7L : 8L);
        return issue;
    }

    private BoardColumn column(Long id, String name) {
        BoardColumn column = new BoardColumn();
        column.setId(id);
        // v2.22.30（BUG-211）：moveIssue 现在先校验"目标列属于这个任务的项目"，
        // 用例里的列必须带上 projectId（issue() 用的是项目 3），否则会被这道守卫拦下。
        column.setProjectId(3L);
        column.setName(name);
        column.setSortOrder(0);
        return column;
    }

    /** 拖到别的项目的列：以前照写，卡片从看板上消失；现在必须被拒（v2.22.30 / BUG-211） */
    @Test
    void shouldRejectMoveToColumnOfAnotherProject() {
        Issue issue = issue("STORY");
        when(issueMapper.lockForTransition(10L)).thenReturn(issue);
        BoardColumn foreign = column(7L, "别的项目的列");
        foreign.setProjectId(3L + 100L);
        when(boardColumnMapper.selectById(7L)).thenReturn(foreign);

        assertThatThrownBy(() -> service().moveIssue(10L, 7L, 0, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不属于这个任务所在的项目");

        verify(issueMapper, never()).updateById(any());
        verify(workflowService, never()).validateTransition(any(Issue.class), anyLong(), anyLong(), anyLong());
    }

    private User user(Long id, String username) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        return user;
    }
}
