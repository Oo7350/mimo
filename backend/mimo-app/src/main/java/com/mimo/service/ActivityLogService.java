package com.mimo.service;

import com.mimo.entity.ActivityLog;
import com.mimo.entity.User;
import com.mimo.mapper.ActivityLogMapper;
import com.mimo.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 活动日志（审计）唯一入口 — v2.22.9。
 *
 * <p><b>为什么要有这个类</b>：在它之前，写日志有两套并行的写法——
 * ① `@AuditLog` 切面替带注解的控制器方法写一条；② 服务层自己 `new ActivityLog()` 再 insert 一条。
 * 于是"新建工作项 / 更新工作项 / 删除工作项 / 更新项目 / 删除项目"这五条路径**每次写都落两条日志**，
 * 而且两条的 `target_id` 语义还不一样（切面那条填的是 projectId，服务那条才是工作项 id）。
 * 量出来的代价很直接：一次写平均产生 5 条日志，而 `activity_logs` 挂着 6 个索引，
 * 每条日志都要维护 6 棵 B+ 树；用户那边看到的是「历史动态」里重复的两行。
 *
 * <p><b>这一版的口径</b>：
 * <ul>
 *   <li>业务细节（谁、对什么对象、干了什么、给人看的描述）由**调用的地方**决定；</li>
 *   <li>审计字段（用户、IP、UA、requestId）由**这里**统一补齐，别的地方不要再各写一遍；</li>
 *   <li>同一个 HTTP 请求里的多条日志共用一个 requestId —— 审计页那个「串联同请求」才真的串得起来
 *       （以前每条日志各自 `UUID.randomUUID()`，串的是空气，见 BUG-152）；</li>
 *   <li>写日志失败**绝不阻断业务**：只打 warn（与切面原来的行为一致）。</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ActivityLogService {

    /** 请求属性名：同请求内共享的 requestId。 */
    private static final String REQ_ATTR_REQUEST_ID = "mimo.requestId";
    /** 没有登录用户时（定时任务、系统动作）的用户名。 */
    private static final String SYSTEM_USER = "system";

    private final ActivityLogMapper activityLogMapper;
    private final UserMapper userMapper;

    /**
     * 记一条活动日志（便捷版）。三个"必填"字段由调用方给，其余审计字段自动补齐。
     *
     * @param projectId  所属项目，可为 null（团队级/系统级动作）
     * @param targetType 对象类型：ISSUE / PROJECT / TEAM / COMMENT / APPROVAL / WEBHOOK …
     * @param targetId   对象 id —— **必须是目标对象自己的 id**，不要填父对象 id
     * @param action     CREATE / UPDATE / DELETE / MOVE / CLAIM / BUG_STATUS …
     * @param detail     给人看的描述
     */
    public void log(Long projectId, String targetType, Long targetId, String action, String detail) {
        ActivityLog e = new ActivityLog();
        e.setProjectId(projectId);
        e.setTargetType(targetType);
        e.setTargetId(targetId);
        e.setAction(action);
        e.setDetail(truncate(detail, 500));
        save(e);
    }

    /**
     * 把已经拼好的日志补全审计字段后入库。
     *
     * <p>给两种调用方用：服务层已经写好了业务字段的实体；以及 {@code AuditLogAspect}
     * （它用 SpEL 解析注解里的 targetType/targetId/action/detail，只差审计字段）。
     */
    public void save(ActivityLog e) {
        try {
            if (e.getCreatedAt() == null) e.setCreatedAt(LocalDateTime.now());

            Long userId = currentUserId();
            if (e.getUserId() == null) e.setUserId(userId == null ? 0L : userId);
            if (!StringUtils.hasText(e.getUsername())) e.setUsername(usernameOf(e.getUserId()));

            HttpServletRequest req = currentRequest();
            if (req != null) {
                if (!StringUtils.hasText(e.getIpAddress())) e.setIpAddress(resolveIp(req));
                if (!StringUtils.hasText(e.getUserAgent())) e.setUserAgent(truncate(req.getHeader("User-Agent"), 500));
            }
            if (!StringUtils.hasText(e.getRequestId())) e.setRequestId(currentRequestId());

            activityLogMapper.insert(e);
        } catch (Throwable t) {
            // 审计落库失败不能阻断业务
            log.warn("[ActivityLog] 入库失败: {}", t.getMessage());
        }
    }

    /**
     * 当前请求的 requestId：优先用调用方传的 `X-Request-Id`，否则生成一次并挂在请求上。
     *
     * <p>为什么挂在请求上：一次 HTTP 请求里可能写多条日志（比如"更新任务"同时改了状态和缺陷状态），
     * 它们必须共用一个 id，审计页才能一键把这次请求的所有动作串起来。
     * 没有请求上下文（定时任务、单元测试）时退化成一次性 UUID。
     */
    String currentRequestId() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            Object cached = attrs.getAttribute(REQ_ATTR_REQUEST_ID, RequestAttributes.SCOPE_REQUEST);
            if (cached instanceof String s && !s.isEmpty()) return s;
        }
        String id = null;
        HttpServletRequest req = currentRequest();
        if (req != null) {
            String header = req.getHeader("X-Request-Id");
            if (StringUtils.hasText(header)) id = truncate(header, 36);
        }
        if (id == null) id = UUID.randomUUID().toString();
        if (attrs != null) attrs.setAttribute(REQ_ATTR_REQUEST_ID, id, RequestAttributes.SCOPE_REQUEST);
        return id;
    }

    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return null;
        Object p = auth.getPrincipal();
        if (p instanceof Long l) return l;
        if (p instanceof Number n) return n.longValue();
        if (p instanceof String s) {
            try {
                return Long.parseLong(s);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String usernameOf(Long userId) {
        if (userId == null || userId <= 0) return SYSTEM_USER;
        try {
            User u = userMapper.selectById(userId);
            return u == null ? SYSTEM_USER : u.getUsername();
        } catch (Exception e) {
            return SYSTEM_USER;
        }
    }

    private HttpServletRequest currentRequest() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) return sra.getRequest();
        return null;
    }

    /** 处理反向代理场景，优先取 X-Forwarded-For 的第一个 IP。 */
    private String resolveIp(HttpServletRequest req) {
        String ip = req.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(ip) && !"unknown".equalsIgnoreCase(ip)) {
            int comma = ip.indexOf(',');
            return comma > 0 ? ip.substring(0, comma).trim() : ip.trim();
        }
        ip = req.getHeader("X-Real-IP");
        if (StringUtils.hasText(ip) && !"unknown".equalsIgnoreCase(ip)) return ip;
        return req.getRemoteAddr();
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() > max ? s.substring(0, max) : s;
    }
}
