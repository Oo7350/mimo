package com.mimo.service;

import com.mimo.entity.ActivityLog;
import com.mimo.entity.User;
import com.mimo.mapper.ActivityLogMapper;
import com.mimo.mapper.UserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * v2.22.9：写路径收敛后的审计日志入口。
 *
 * <p>这套测试盯的都是"用户能看见的错"，而不是内部实现：
 * <ul>
 *   <li>一次 HTTP 请求里的多条日志必须**共用一个 requestId**——审计页那个"串联同请求"
 *       以前串的是空气（每行各自随机 UUID，BUG-152）；</li>
 *   <li>没有登录用户时不能写出 `user_id = NULL`（列是 NOT NULL，插不进去会静默丢日志）；</li>
 *   <li>日志写失败**不许**把业务带崩（这是切面时代就定的规矩）；</li>
 *   <li>detail 超长要截断，不能因为一条日志把整次写操作搞成 500。</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ActivityLogServiceTest {

    @Mock
    private ActivityLogMapper activityLogMapper;
    @Mock
    private UserMapper userMapper;

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
        SecurityContextHolder.clearContext();
    }

    private ActivityLogService service() {
        return new ActivityLogService(activityLogMapper, userMapper);
    }

    private void login(Long userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userId, null, List.of()));
    }

    private void bindRequest(MockHttpServletRequest req) {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
    }

    @Test
    void 同一请求内多条日志共用一个_requestId() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("10.1.2.3");
        req.addHeader("User-Agent", "Mozilla/5.0 (test)");
        bindRequest(req);
        login(7L);
        when(userMapper.selectById(7L)).thenReturn(user("alice"));

        ActivityLogService svc = service();
        svc.log(1L, "ISSUE", 100L, "UPDATE", "改状态");
        svc.log(1L, "ISSUE", 100L, "BUG_STATUS", "改缺陷状态");

        ArgumentCaptor<ActivityLog> cap = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogMapper, atLeastOnce()).insert(cap.capture());
        List<ActivityLog> rows = cap.getAllValues();
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).getRequestId()).isNotBlank();
        assertThat(rows.get(1).getRequestId()).isEqualTo(rows.get(0).getRequestId());
    }

    @Test
    void 换一个请求就是另一个_requestId() {
        MockHttpServletRequest first = new MockHttpServletRequest();
        bindRequest(first);
        login(7L);
        when(userMapper.selectById(7L)).thenReturn(user("alice"));
        service().log(1L, "ISSUE", 100L, "UPDATE", "第一次请求");

        MockHttpServletRequest second = new MockHttpServletRequest();
        bindRequest(second);
        service().log(1L, "ISSUE", 100L, "UPDATE", "第二次请求");

        ArgumentCaptor<ActivityLog> cap = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogMapper, atLeastOnce()).insert(cap.capture());
        List<ActivityLog> rows = cap.getAllValues();
        assertThat(rows.get(0).getRequestId()).isNotEqualTo(rows.get(1).getRequestId());
    }

    @Test
    void 调用方指定_X_Request_Id_头时以它为准() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("X-Request-Id", "trace-abc-123");
        bindRequest(req);

        ActivityLogService svc = service();
        svc.log(null, "TEAM", 5L, "UPDATE", "改团队");
        svc.log(null, "TEAM", 5L, "UPDATE", "再改一次");

        ArgumentCaptor<ActivityLog> cap = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogMapper, atLeastOnce()).insert(cap.capture());
        assertThat(cap.getAllValues()).allMatch(r -> "trace-abc-123".equals(r.getRequestId()));
    }

    @Test
    void 没有登录用户时记_system_而不是空值() {
        service().log(1L, "PROJECT", 9L, "CREATE", "定时任务建的项目");

        ArgumentCaptor<ActivityLog> cap = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogMapper).insert(cap.capture());
        ActivityLog row = cap.getValue();
        assertThat(row.getUserId()).isEqualTo(0L);
        assertThat(row.getUsername()).isEqualTo("system");
    }

    @Test
    void 会自动补上_IP_和_UA() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("X-Forwarded-For", "203.0.113.9, 10.0.0.1");
        req.addHeader("User-Agent", "UA-from-test");
        bindRequest(req);

        service().log(null, "TEAM", 1L, "UPDATE", "改团队");

        ArgumentCaptor<ActivityLog> cap = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogMapper).insert(cap.capture());
        assertThat(cap.getValue().getIpAddress()).isEqualTo("203.0.113.9");
        assertThat(cap.getValue().getUserAgent()).isEqualTo("UA-from-test");
    }

    @Test
    void 入库失败不把业务带崩() {
        doThrow(new RuntimeException("db down")).when(activityLogMapper).insert(any(ActivityLog.class));

        service().log(1L, "ISSUE", 1L, "UPDATE", "这条会写失败");
        // 没抛异常就算通过——日志是旁路，不能反过来决定主流程成败
        assertThat(true).isTrue();
    }

    @Test
    void detail_超长会被截断而不是让整次写失败() {
        String longDetail = "x".repeat(800);

        service().log(1L, "ISSUE", 1L, "UPDATE", longDetail);

        ArgumentCaptor<ActivityLog> cap = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogMapper).insert(cap.capture());
        assertThat(cap.getValue().getDetail()).hasSize(500);
    }

    private User user(String name) {
        User u = new User();
        u.setId(7L);
        u.setUsername(name);
        return u;
    }
}
