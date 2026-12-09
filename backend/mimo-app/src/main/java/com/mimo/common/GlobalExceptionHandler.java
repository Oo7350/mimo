package com.mimo.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice(basePackages = "com.mimo.controller")
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusinessException(BusinessException e) {
        log.warn("业务异常: code={}, message={}", e.getCode(), e.getMessage());
        return Result.error(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(BindException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleValidation(BindException e) {
        String msg = e.getBindingResult().getFieldErrors()
                .stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        return Result.error(ResultCode.BAD_REQUEST, msg);
    }

    /** @Valid 校验 @RequestBody 失败 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors()
                .stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        return Result.error(ResultCode.BAD_REQUEST, msg.isEmpty() ? "请求参数不合法" : msg);
    }

    /**
     * 缺少必需的请求参数。
     * 之前落到兜底的 Exception 分支，返回"服务器内部错误"，把调用方的参数写错伪装成服务端崩溃。
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleMissingParam(MissingServletRequestParameterException e) {
        return Result.error(ResultCode.BAD_REQUEST, "缺少必需参数: " + e.getParameterName());
    }

    /** 参数类型对不上（如 id 传了非数字），同属调用方问题，不该是 500 */
    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleMethodArgumentTypeMismatch(
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException e) {
        return Result.error(ResultCode.BAD_REQUEST, "参数类型不正确: " + e.getName());
    }

    /** 其余类型转换失败（表单/绑定场景） */
    @ExceptionHandler(TypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleTypeMismatch(TypeMismatchException e) {
        String name = e.getPropertyName();
        return Result.error(ResultCode.BAD_REQUEST,
                name == null ? "参数类型不正确" : "参数类型不正确: " + name);
    }

    /** 请求体不是合法 JSON */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleUnreadableBody(HttpMessageNotReadableException e) {
        log.warn("请求体解析失败: {}", e.getMessage());
        return Result.error(ResultCode.BAD_REQUEST, "请求体格式不正确，需要合法的 JSON");
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Result<Void> handleAccessDenied(AccessDeniedException e) {
        return Result.error(ResultCode.FORBIDDEN);
    }

    /**
     * 并发写冲突（死锁 / 锁等待超时 / 乐观锁失败）不是"服务器内部错误"。
     *
     * <p>v2.22.14 实测出来的：20 个请求同时建卡，撞死的 13 个拿到的是 500「服务器内部错误」——
     * 用户既不知道该做什么，也看不出"再点一次就好了"。这类错误的正确说法是
     * 「同一时刻有别人在改这条数据，请重试」，状态码 409。
     *
     * <p>为什么不在这一层自动重试：死锁已经把**事务**打掉了，重试必须从 Controller 外面重开事务，
     * 那属于调用方（会写数据的地方）该决定的事，不该由异常处理器偷偷替它做。
     * 见 {@code IssueKeyAllocator} 的类注释。
     */
    @ExceptionHandler(org.springframework.dao.ConcurrencyFailureException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Result<Void> handleConcurrencyFailure(
            org.springframework.dao.ConcurrencyFailureException e) {
        log.warn("并发写冲突（已如实告诉用户可重试）: {}", e.getClass().getSimpleName());
        return Result.error(ResultCode.CONFLICT, "并发冲突：同一时刻有别人在改这条数据，请重试");
    }

    /**
     * `@Validated` 校验 @RequestParam / @PathVariable 失败。
     *
     * <p>v2.22.33（BUG-218）之前没有这条：`?size=-1` 这类参数既没被校验、也进不了
     * `MethodArgumentNotValidException`，最后落到兜底的 Exception 分支，
     * 用户看到的是「服务器内部错误」——把"你参数写错了"说成"我们崩了"。
     */
    @ExceptionHandler(javax.validation.ConstraintViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleConstraintViolation(javax.validation.ConstraintViolationException e) {
        String msg = e.getConstraintViolations().stream()
                .map(v -> v.getMessage())
                .collect(Collectors.joining(", "));
        return Result.error(ResultCode.BAD_REQUEST, msg.isEmpty() ? "请求参数不合法" : msg);
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<Void> handleOther(Exception e, javax.servlet.http.HttpServletRequest request) {
        // SSE 端点（/ai/chat/stream）不应被全局异常处理器拦截，
        // 否则会破坏流式响应（异步 dispatcher 中找不到 converter 写 JSON）
        String uri = request != null ? request.getRequestURI() : "";
        if (uri.contains("/ai/chat/stream") || uri.contains("/calendar/events/stream")) {
            log.error("SSE 端点异常，不写入 JSON 响应: {}", e.getMessage(), e);
            // 直接抛出，避免 @ResponseStatus 写 JSON
            if (e instanceof RuntimeException) {
                throw (RuntimeException) e;
            }
            throw new RuntimeException(e);
        }
        log.error("系统异常", e);
        return Result.error(ResultCode.INTERNAL_ERROR);
    }
}
