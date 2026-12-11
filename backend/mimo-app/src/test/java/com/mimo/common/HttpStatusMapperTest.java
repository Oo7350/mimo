package com.mimo.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 业务码 → HTTP 状态码（v2.22.34 / BUG-221）。
 *
 * <p>两道保险：
 * <ol>
 *   <li>逐条断言映射本身（1004 密码错误必须是 401，1301 任务不存在必须是 404 ……）；</li>
 *   <li>**枚举覆盖检查**：以后有人往 {@code ResultCode} 里加新业务码却忘了归类，
 *       它会红在这里，而不是在线上悄悄落进 default 变成 400。</li>
 * </ol>
 */
class HttpStatusMapperTest {

    /** 每个业务码**必须**落到这里写明的某一格；新增枚举必须同时加进这张表。 */
    private static final Map<Integer, Integer> EXPECTED = new HashMap<>();

    static {
        // 通用
        EXPECTED.put(ResultCode.SUCCESS.getCode(), 200);
        EXPECTED.put(ResultCode.BAD_REQUEST.getCode(), 400);
        EXPECTED.put(ResultCode.UNAUTHORIZED.getCode(), 401);
        EXPECTED.put(ResultCode.FORBIDDEN.getCode(), 403);
        EXPECTED.put(ResultCode.NOT_FOUND.getCode(), 404);
        EXPECTED.put(ResultCode.CONFLICT.getCode(), 409);
        EXPECTED.put(ResultCode.INTERNAL_ERROR.getCode(), 500);
        EXPECTED.put(ResultCode.SERVICE_UNAVAILABLE.getCode(), 503);
        // 1xxx：账号生命周期（v2.22.38）
        EXPECTED.put(ResultCode.USER_LAST_ADMIN.getCode(), 409);
        EXPECTED.put(ResultCode.USER_OWNS_TEAM.getCode(), 409);
        EXPECTED.put(ResultCode.USER_OWNS_PROJECT.getCode(), 409);
        EXPECTED.put(ResultCode.USER_HAS_OPEN_ISSUES.getCode(), 409);
        EXPECTED.put(ResultCode.USER_DISABLED.getCode(), 403);
        EXPECTED.put(ResultCode.USER_DELETED.getCode(), 401);
        // 1xxx：冲突类
        EXPECTED.put(ResultCode.USERNAME_EXISTS.getCode(), 409);
        EXPECTED.put(ResultCode.EMAIL_EXISTS.getCode(), 409);
        EXPECTED.put(ResultCode.TEAM_NAME_EXISTS.getCode(), 409);
        EXPECTED.put(ResultCode.ALREADY_IN_TEAM.getCode(), 409);
        EXPECTED.put(ResultCode.SPRINT_DATE_CONFLICT.getCode(), 409);
        // 1xxx：不存在类
        EXPECTED.put(ResultCode.USER_NOT_FOUND.getCode(), 404);
        EXPECTED.put(ResultCode.TEAM_NOT_FOUND.getCode(), 404);
        EXPECTED.put(ResultCode.PROJECT_NOT_FOUND.getCode(), 404);
        EXPECTED.put(ResultCode.ISSUE_NOT_FOUND.getCode(), 404);
        EXPECTED.put(ResultCode.COLUMN_NOT_FOUND.getCode(), 404);
        EXPECTED.put(ResultCode.SPRINT_NOT_FOUND.getCode(), 404);
        // 1xxx：认证类
        EXPECTED.put(ResultCode.PASSWORD_ERROR.getCode(), 401);
        EXPECTED.put(ResultCode.TOKEN_EXPIRED.getCode(), 401);
        EXPECTED.put(ResultCode.TOKEN_INVALID.getCode(), 401);
        // 1xxx：权限类
        EXPECTED.put(ResultCode.NOT_TEAM_ADMIN.getCode(), 403);
        EXPECTED.put(ResultCode.NOT_PROJECT_MEMBER.getCode(), 403);
    }

    @Test
    @DisplayName("每个业务码的 HTTP 状态都按语义（不是一律 200）")
    void mapsEveryCodeByMeaning() {
        for (Map.Entry<Integer, Integer> e : EXPECTED.entrySet()) {
            assertEquals(e.getValue(), HttpStatusMapper.statusOf(e.getKey()),
                    "业务码 " + e.getKey() + " 的 HTTP 状态不对");
        }
        // 三个最容易搞错的，单独点名
        assertEquals(401, HttpStatusMapper.statusOf(1004), "密码错误是认证失败 = 401，不是 200 也不是 400");
        assertEquals(404, HttpStatusMapper.statusOf(1301), "任务不存在 = 404");
        assertEquals(403, HttpStatusMapper.statusOf(403), "无权限 = 403");
    }

    @Test
    @DisplayName("业务失败绝不会再回 200（这条是整件事的意义所在）")
    void neverReturns200ForFailure() {
        for (Integer code : EXPECTED.keySet()) {
            if (code == 200) continue;
            assertTrue(HttpStatusMapper.statusOf(code) >= 400,
                    "业务码 " + code + " 是失败，HTTP 状态不该是 " + HttpStatusMapper.statusOf(code));
        }
    }

    @Test
    @DisplayName("未归类的码有兜底：500..599 当 500，其余当 400（都不是 200）")
    void fallsBackForUnknownCodes() {
        assertEquals(400, HttpStatusMapper.statusOf(1999));
        assertEquals(500, HttpStatusMapper.statusOf(599));
        assertEquals(400, HttpStatusMapper.statusOf(5999), "5999 不是合法 HTTP 状态，按请求不成立算");
        assertEquals(400, HttpStatusMapper.statusOf(7001));
    }

    @Test
    @DisplayName("ResultCode 里新加的业务码必须归类（忘了归类就红在这里）")
    void everyResultCodeIsClassified() {
        for (ResultCode rc : ResultCode.values()) {
            assertTrue(EXPECTED.containsKey(rc.getCode()),
                    "新增业务码 " + rc.name() + "(" + rc.getCode() + ") 还没归到统一的 HTTP 状态表里，"
                            + "请同时更新 HttpStatusMapper 与本测试的 EXPECTED");
        }
    }
}
