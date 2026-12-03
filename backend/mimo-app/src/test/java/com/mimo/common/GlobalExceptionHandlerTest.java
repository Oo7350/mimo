package com.mimo.common;

import org.junit.jupiter.api.Test;
import org.springframework.web.bind.MissingServletRequestParameterException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 调用方参数写错不该被伪装成"服务器内部错误"。
 * 这条回归来自实测：`GET /api/wiki/search?projectId=1` 少了 `q`，返回 code=500。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void missingRequestParameterIsClientError() {
        Result<Void> result = handler.handleMissingParam(
                new MissingServletRequestParameterException("q", "String"));

        assertThat(result.getCode()).isEqualTo(400);
        assertThat(result.getMessage()).contains("q");
    }

    @Test
    void unreadableBodyIsClientError() {
        Result<Void> result = handler.handleUnreadableBody(
                new org.springframework.http.converter.HttpMessageNotReadableException("bad json"));

        assertThat(result.getCode()).isEqualTo(400);
        assertThat(result.getMessage()).contains("JSON");
    }

    @Test
    void unexpectedExceptionStillReports500() {
        Result<Void> result = handler.handleOther(new IllegalStateException("boom"), null);

        assertThat(result.getCode()).isEqualTo(500);
        assertThat(result.getMessage()).isEqualTo(ResultCode.INTERNAL_ERROR.getMessage());
    }

    /**
     * 死锁/锁等待这些"再点一次就好"的错，不该说成"服务器内部错误"。
     * 实测来源：v2.22.14 并发探针 20 并发建卡，13 个请求拿到 500，用户不知道该干什么。
     */
    @Test
    void deadlockIsReportedAsRetryableConflict() {
        Result<Void> result = handler.handleConcurrencyFailure(
                new org.springframework.dao.DeadlockLoserDataAccessException(
                        "Deadlock found when trying to get lock", null));

        assertThat(result.getCode()).isEqualTo(409);
        assertThat(result.getMessage()).contains("重试");
    }

    @Test
    void lockWaitTimeoutIsReportedAsRetryableConflict() {
        Result<Void> result = handler.handleConcurrencyFailure(
                new org.springframework.dao.CannotAcquireLockException("Lock wait timeout exceeded"));

        assertThat(result.getCode()).isEqualTo(409);
        assertThat(result.getMessage()).contains("并发冲突");
    }
}
