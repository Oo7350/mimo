package com.mimo.controller;

import com.mimo.dto.IssueDTO.MoveRequest;
import com.mimo.mapper.BoardColumnMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.service.BoardService;
import com.mimo.service.ProjectAccessService;
import com.mimo.service.TeamService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.security.core.Authentication;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 拖动卡片撞上并发死锁时要重试，而不是让用户看见失败。
 *
 * <p>来源（v2.22.14 并发探针）：20 个请求同时往同一列插队，锁顺序绕成环，MySQL 判死锁、牺牲一个。
 * 死锁本身是 InnoDB 的正常机制，**处理方式**才是问题：它是"再试一次就成功"的错误。
 * 这三条守住"重试、且只重试有限次、最后还是如实报错"。
 */
@ExtendWith(MockitoExtension.class)
class BoardControllerTest {

    @Mock
    private BoardService boardService;
    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private BoardColumnMapper boardColumnMapper;
    @Mock
    private TeamService teamService;
    @Mock
    private ProjectAccessService projectAccessService;

    private BoardController controller() {
        return new BoardController(boardService, projectMapper, boardColumnMapper, teamService,
                projectAccessService);
    }

    private MoveRequest request() {
        MoveRequest request = new MoveRequest();
        request.setIssueId(10L);
        request.setTargetColumnId(2L);
        request.setSortOrder(0);
        return request;
    }

    private Authentication auth() {
        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(9L);
        return auth;
    }

    @Test
    void deadlockIsRetriedAndTheSecondAttemptSucceeds() {
        doThrow(new DeadlockLoserDataAccessException("Deadlock found when trying to get lock", null))
                .doNothing()
                .when(boardService).moveIssue(anyLong(), anyLong(), any(), anyLong());

        controller().moveIssue(request(), auth());

        verify(boardService, times(2)).moveIssue(10L, 2L, 0, 9L);
    }

    @Test
    void lockWaitTimeoutIsAlsoRetried() {
        doThrow(new ConcurrencyFailureException("Lock wait timeout exceeded") {})
                .doNothing()
                .when(boardService).moveIssue(anyLong(), anyLong(), any(), anyLong());

        controller().moveIssue(request(), auth());

        verify(boardService, times(2)).moveIssue(10L, 2L, 0, 9L);
    }

    @Test
    void givesUpAfterThreeAttemptsAndLetsTheHandlerTellTheUserToRetry() {
        doThrow(new DeadlockLoserDataAccessException("deadlock", null))
                .when(boardService).moveIssue(anyLong(), anyLong(), any(), anyLong());

        assertThatThrownBy(() -> controller().moveIssue(request(), auth()))
                .isInstanceOf(ConcurrencyFailureException.class);

        verify(boardService, times(3)).moveIssue(10L, 2L, 0, 9L);
    }

    @Test
    void ordinaryFailureIsNotRetried() {
        // 普通业务错误（列不属于这个项目之类）重试也没用，必须一次就抛出去
        doThrow(new IllegalArgumentException("列不属于这个项目"))
                .when(boardService).moveIssue(anyLong(), anyLong(), any(), anyLong());

        assertThatThrownBy(() -> controller().moveIssue(request(), auth()))
                .isInstanceOf(IllegalArgumentException.class);

        verify(boardService, times(1)).moveIssue(anyLong(), anyLong(), any(), anyLong());
    }
}
