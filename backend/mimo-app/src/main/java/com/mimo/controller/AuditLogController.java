package com.mimo.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mimo.common.Result;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.entity.ActivityLog;
import com.mimo.mapper.ActivityLogMapper;
import com.mimo.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.validation.annotation.Validated;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

/**
 * 操作审计日志查看端点（v2.13.4）
 * <p>
 * 提供分页查询、按用户/对象类型/动作/时间范围筛选能力。
 */
@Validated
@RestController
@RequestMapping("/api/audit-logs")
@RequiredArgsConstructor
@Slf4j
public class AuditLogController {

    private final ActivityLogMapper activityLogMapper;
    private final ProjectAccessService projectAccessService;

    /**
     * 分页查询审计日志
     */
    @GetMapping
    public Result<IPage<ActivityLog>> list(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "page 从 1 开始") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "size 至少 1")
            @Max(value = 100, message = "审计日志一次最多 100 条") int size,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Long targetId,
            @RequestParam(required = false) String requestId,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            Authentication auth
    ) {
        assertAdmin(auth);
        // v2.22.33（BUG-218）：这里原来是 `size = Math.min(size, 100)` ——
        // 上限挡住了 100000，却挡不住 -1：MP 对负数"不分页"，
        // 实测 `?size=-1` 一次返回 9784 行 / 2 234 813 字节 / 785ms。上限挪到上面的 @Max 后，
        // 负数与超界都在进库前就变成 400。
        QueryWrapper<ActivityLog> qw = new QueryWrapper<ActivityLog>().orderByDesc("created_at");
        if (userId != null) qw.eq("user_id", userId);
        if (StringUtils.hasText(targetType)) qw.eq("target_type", targetType);
        if (StringUtils.hasText(action)) qw.eq("action", action);
        if (targetId != null) qw.eq("target_id", targetId);
        if (StringUtils.hasText(requestId)) qw.eq("request_id", requestId);
        if (StringUtils.hasText(startTime)) qw.ge("created_at", startTime);
        if (StringUtils.hasText(endTime)) qw.le("created_at", endTime);
        IPage<ActivityLog> p = activityLogMapper.selectPage(new Page<>(page, size), qw);
        return Result.success(p);
    }

    /**
     * 查询指定对象的所有操作记录（用于任务详情页的"历史动态"侧边栏）
     */
    @GetMapping("/target")
    public Result<List<ActivityLog>> listByTarget(
            @RequestParam String targetType,
            @RequestParam Long targetId,
            @RequestParam(defaultValue = "50") int limit,
            Authentication auth
    ) {
        Long userId = userId(auth);
        if ("ISSUE".equalsIgnoreCase(targetType)) {
            projectAccessService.requireIssue(targetId, userId);
        } else if ("PROJECT".equalsIgnoreCase(targetType)) {
            projectAccessService.requireProject(targetId, userId);
        } else {
            assertAdmin(auth);
        }
        limit = Math.min(limit, 200);
        List<ActivityLog> list = activityLogMapper.selectList(
                new QueryWrapper<ActivityLog>()
                        .eq("target_type", targetType)
                        .eq("target_id", targetId)
                        .orderByDesc("created_at")
                        .last("LIMIT " + limit));
        return Result.success(list);
    }

    private void assertAdmin(Authentication auth) {
        if (!projectAccessService.isSystemAdmin(userId(auth))) {
            throw new BusinessException(ResultCode.FORBIDDEN, "仅系统管理员可查看全量审计日志");
        }
    }

    private Long userId(Authentication auth) {
        Object principal = auth.getPrincipal();
        if (principal instanceof Number) return ((Number) principal).longValue();
        throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
    }
}
