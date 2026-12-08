package com.mimo.controller;

import com.mimo.common.Result;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.common.AuditLog;
import com.mimo.dto.CommentDTO.*;
import com.mimo.entity.Comment;
import com.mimo.mapper.CommentMapper;
import com.mimo.service.CommentService;
import com.mimo.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/comments")
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;
    private final CommentMapper commentMapper;
    private final ProjectAccessService projectAccessService;

    @PostMapping
    @AuditLog(targetType = "'COMMENT'", targetId = "#result.data.id", action = "'CREATE'", detail = "'添加评论到任务#' + #request.issueId")
    public Result<CommentVO> create(@Valid @RequestBody CreateRequest request, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        // v2.22.30（BUG-209）：列表要求 requireIssue，创建评论却不校验 ——
        // 外人可以对别人团队的任务刷评论，并借 NotificationService 给该任务指派人
        // 持续推站内信/邮件（既是越权写，也是一条骚扰通道）。
        projectAccessService.requireIssue(request.getIssueId(), userId);
        return Result.success(commentService.create(request, userId));
    }

    @GetMapping("/issue/{issueId}")
    public Result<List<CommentVO>> listByIssue(@PathVariable Long issueId, Authentication auth) {
        projectAccessService.requireIssue(issueId, getLongPrincipal(auth));
        return Result.success(commentService.listByIssue(issueId));
    }

    /**
     * 修改评论（仅评论作者可改）
     */
    @PutMapping("/{id}")
    @AuditLog(targetType = "'COMMENT'", targetId = "#id", action = "'UPDATE'", detail = "'修改评论#' + #id")
    public Result<CommentVO> update(@PathVariable Long id,
                                    @Valid @RequestBody UpdateRequest request,
                                    Authentication auth) {
        Long userId = getLongPrincipal(auth);
        return Result.success(commentService.update(id, request, userId));
    }

    /**
     * 删除评论（仅评论作者可删除）
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, Authentication auth) {
        Long userId = getLongPrincipal(auth);
        Comment comment = commentMapper.selectById(id);
        if (comment == null) {
            throw new BusinessException(ResultCode.PROJECT_NOT_FOUND, "评论不存在");
        }
        if (!comment.getUserId().equals(userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只能删除自己的评论");
        }
        commentMapper.deleteById(id);
        return Result.successMessage("删除成功");
    }

    private Long getLongPrincipal(Authentication auth) {
        Object p = auth.getPrincipal();
        if (p instanceof Number) return ((Number) p).longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
    }
}
