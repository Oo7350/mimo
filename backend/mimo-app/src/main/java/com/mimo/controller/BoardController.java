package com.mimo.controller;

import com.mimo.common.Result;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.BoardDTO.*;
import com.mimo.dto.IssueDTO.MoveRequest;
import com.mimo.entity.BoardColumn;
import com.mimo.entity.Project;
import com.mimo.mapper.BoardColumnMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.service.BoardService;
import com.mimo.service.TeamService;
import com.mimo.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/board")
@RequiredArgsConstructor
public class BoardController {

    private final BoardService boardService;
    private final ProjectMapper projectMapper;
    private final BoardColumnMapper boardColumnMapper;
    private final TeamService teamService;
    private final ProjectAccessService projectAccessService;

    @GetMapping("/{projectId}")
    public Result<BoardVO> getBoard(@PathVariable Long projectId, Authentication auth) {
        projectAccessService.requireProject(projectId, getLongPrincipal(auth));
        return Result.success(boardService.getBoard(projectId));
    }

    @PostMapping("/column")
    public Result<Long> createColumn(@Valid @RequestBody CreateColumnRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertTeamMemberByProject(request.getProjectId(), userId);
        return Result.success(boardService.createColumn(request).getId());
    }

    @PutMapping("/column")
    public Result<Void> updateColumn(@Valid @RequestBody UpdateColumnRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertTeamMemberByColumn(request.getId(), userId);
        boardService.updateColumn(request);
        return Result.successMessage("更新成功");
    }

    @DeleteMapping("/column/{id}")
    public Result<Void> deleteColumn(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        assertTeamMemberByColumn(id, userId);
        boardService.deleteColumn(id);
        return Result.successMessage("删除成功");
    }

    @PutMapping("/column/sort")
    public Result<Void> sortColumns(@Valid @RequestBody SortRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        // 排序列属于某个项目，取第一个列的projectId来校验
        if (request.getColumnIds() != null && !request.getColumnIds().isEmpty()) {
            assertTeamMemberByColumn(request.getColumnIds().get(0), userId);
        }
        boardService.sortColumns(request.getColumnIds());
        return Result.successMessage("排序成功");
    }

    @PutMapping("/issue/move")
    public Result<Void> moveIssue(@Valid @RequestBody MoveRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        projectAccessService.requireIssue(request.getIssueId(), userId);
        moveWithRetry(request, userId);
        return Result.successMessage("移动成功");
    }

    /**
     * 拖动卡片：撞上并发死锁就**重开事务重试**，最多 3 次。
     *
     * <p>为什么需要（v2.22.14 实测）：移动一张卡会改「目标列里排在它后面那批卡的顺序」+ 自己那一行，
     * 两个请求同时往同一列插队时，锁的获取顺序天然会绕成环（T1 挪到 B、T2 挪到 A），MySQL 判死锁。
     * 死锁本身不是 bug —— InnoDB 就是靠它打破循环的；**处理方式**才是：这是"再试一次就成功"的错误，
     * 不该让用户看到失败，也不该让卡片停在原地。
     *
     * <p>重试必须在这一层做：{@code boardService.moveIssue} 是 {@code @Transactional}，
     * 死锁会把它的事务打掉，只有在事务**外面**重来才有意义（Spring 代理保证这里是新事务）。
     * 三次都撞上才如实报 409「并发冲突，请重试」（`GlobalExceptionHandler`）。
     */
    private void moveWithRetry(MoveRequest request, Long userId) {
        final int maxAttempts = 3;
        for (int attempt = 1; ; attempt++) {
            try {
                boardService.moveIssue(request.getIssueId(), request.getTargetColumnId(),
                        request.getSortOrder(), userId);
                return;
            } catch (org.springframework.dao.ConcurrencyFailureException e) {
                if (attempt >= maxAttempts) {
                    throw e;
                }
                // 抖一下再试：同时撞上的人不该在同一微秒再次相遇
                try {
                    Thread.sleep(10L * attempt + java.util.concurrent.ThreadLocalRandom.current().nextInt(20));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    // ---- helpers ----

    private Long getLongPrincipal(Authentication auth) {
        Object p = auth.getPrincipal();
        if (p instanceof Number) return ((Number) p).longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
    }

    private void assertTeamMemberByProject(Long projectId, Long userId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        // 口径与"看"一致：系统管理员 / 团队成员 / 团队管理员都能操作（BUG-117）
        if (!projectAccessService.canAccessProject(project.getId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权操作此看板");
        }
    }

    private void assertTeamMemberByColumn(Long columnId, Long userId) {
        BoardColumn col = boardColumnMapper.selectById(columnId);
        if (col == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        assertTeamMemberByProject(col.getProjectId(), userId);
    }
}
