package com.mimo.config;

import com.mimo.common.AuditLog;
import com.mimo.entity.ActivityLog;
import com.mimo.service.ActivityLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.time.LocalDateTime;

/**
 * 操作审计 AOP 切面 — 处理 {@link AuditLog} 注解。
 *
 * <p>切面只负责**两件它擅长的事**：把注解里的 SpEL 解成 targetType/targetId/action/detail，
 * 以及"在方法成功返回之后"才记。审计字段（用户 / IP / UA / requestId）和入库交给
 * {@link ActivityLogService}——v2.22.9 之前这里是自己 new 一个实体再 insert，
 * 于是同一件事被切面和服务层各记一遍（BUG-150），而且 requestId 每条都随机（BUG-152）。
 *
 * <p>入库失败不阻断主流程（只打 warn），避免审计功能影响业务可用性。
 */
@Aspect
@Component
@Slf4j
@RequiredArgsConstructor
public class AuditLogAspect {

    private final ActivityLogService activityLogService;
    private final ExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer discoverer = new DefaultParameterNameDiscoverer();

    @Around("@annotation(al)")
    public Object around(ProceedingJoinPoint pjp, AuditLog al) throws Throwable {
        Object result = pjp.proceed();
        try {
            ActivityLog entity = buildLog(pjp, al, result);
            // 审计字段（用户/IP/UA/requestId）由服务统一补，这里只管业务字段
            activityLogService.save(entity);
        } catch (Throwable t) {
            log.warn("[AuditLog] 落库失败: {}", t.getMessage());
        }
        return result;
    }

    private ActivityLog buildLog(ProceedingJoinPoint pjp, AuditLog al, Object result) {
        ActivityLog entity = new ActivityLog();
        entity.setCreatedAt(LocalDateTime.now());

        // SpEL 表达式解析
        MethodSignature ms = (MethodSignature) pjp.getSignature();
        Method method = ms.getMethod();
        StandardEvaluationContext ctx = buildContext(pjp, method, result);

        String targetType = eval(al.targetType(), ctx, String.class);
        if (StringUtils.hasText(targetType)) entity.setTargetType(targetType);
        Long targetId = eval(al.targetId(), ctx, Long.class);
        if (targetId != null) entity.setTargetId(targetId);
        String action = eval(al.action(), ctx, String.class);
        if (StringUtils.hasText(action)) entity.setAction(action);
        String detail = eval(al.detail(), ctx, String.class);
        if (StringUtils.hasText(detail)) entity.setDetail(detail);
        return entity;
    }

    private StandardEvaluationContext buildContext(ProceedingJoinPoint pjp, Method method, Object result) {
        StandardEvaluationContext ctx = new StandardEvaluationContext();
        String[] paramNames = discoverer.getParameterNames(method);
        Object[] args = pjp.getArgs();
        if (paramNames != null) {
            for (int i = 0; i < paramNames.length && i < args.length; i++) {
                ctx.setVariable(paramNames[i], args[i]);
            }
        }
        // 返回值可作为 detail / targetId 的引用（新对象的 id 只有返回后才知道）
        ctx.setVariable("result", result);
        ctx.setRootObject(pjp.getTarget());
        return ctx;
    }

    private <T> T eval(String expr, StandardEvaluationContext ctx, Class<T> clazz) {
        if (!StringUtils.hasText(expr)) return null;
        try {
            return parser.parseExpression(expr).getValue(ctx, clazz);
        } catch (Exception e) {
            log.debug("[AuditLog] SpEL 解析失败 expr={} err={}", expr, e.getMessage());
            return null;
        }
    }
}
