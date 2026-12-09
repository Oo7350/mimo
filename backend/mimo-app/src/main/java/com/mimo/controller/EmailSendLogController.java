package com.mimo.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mimo.common.Result;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.entity.EmailSendLog;
import com.mimo.mapper.EmailSendLogMapper;
import com.mimo.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import org.springframework.validation.annotation.Validated;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

/**
 * 邮件发送日志查询端点（v2.13.6）
 * <p>
 * 用于排查邮件通知失败，按用户 / 类型 / 结果 / 时间范围筛选。
 */
@Validated
@RestController
@RequestMapping("/api/email-send-logs")
@RequiredArgsConstructor
@Slf4j
public class EmailSendLogController {

    private final EmailSendLogMapper emailSendLogMapper;
    private final ProjectAccessService projectAccessService;

    @GetMapping
    public Result<IPage<EmailSendLog>> list(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "page 从 1 开始") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "size 至少 1")
            @Max(value = 100, message = "邮件发送日志一次最多 100 条") int size,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String notifyType,
            @RequestParam(required = false) Integer success,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            Authentication auth
    ) {
        assertAdmin(auth);
        // 上限挪到上面的 @Max（v2.22.33 / BUG-218）：手写 min 挡不住 size=-1（MP 对负数不分页）
        QueryWrapper<EmailSendLog> qw = new QueryWrapper<EmailSendLog>().orderByDesc("created_at");
        if (userId != null) qw.eq("user_id", userId);
        if (StringUtils.hasText(notifyType)) qw.eq("notify_type", notifyType);
        if (success != null) qw.eq("success", success);
        if (StringUtils.hasText(startTime)) qw.ge("created_at", startTime);
        if (StringUtils.hasText(endTime)) qw.le("created_at", endTime);
        IPage<EmailSendLog> p = emailSendLogMapper.selectPage(new Page<>(page, size), qw);
        return Result.success(p);
    }

    /** 简单统计：总数 / 成功 / 失败 / 平均耗时 */
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats(
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            Authentication auth
    ) {
        assertAdmin(auth);
        QueryWrapper<EmailSendLog> qw = new QueryWrapper<>();
        if (StringUtils.hasText(startTime)) qw.ge("created_at", startTime);
        if (StringUtils.hasText(endTime)) qw.le("created_at", endTime);

        long total = emailSendLogMapper.selectCount(qw);
        QueryWrapper<EmailSendLog> okQw = qw.clone();
        okQw.eq("success", 1);
        long ok = emailSendLogMapper.selectCount(okQw);
        long failed = total - ok;

        Map<String, Object> stats = new HashMap<>();
        stats.put("total", total);
        stats.put("success", ok);
        stats.put("failed", failed);
        stats.put("deliveryRate", total > 0 ? (ok * 100.0 / total) : 0.0);
        return Result.success(stats);
    }

    private void assertAdmin(Authentication auth) {
        Object principal = auth.getPrincipal();
        Long userId = principal instanceof Number ? ((Number) principal).longValue() : null;
        if (userId == null || !projectAccessService.isSystemAdmin(userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "仅系统管理员可查看邮件发送日志");
        }
    }
}
