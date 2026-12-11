package com.mimo.config;

import com.mimo.entity.User;
import com.mimo.mapper.UserMapper;
import com.mimo.support.RowCaches;
import com.mimo.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;

@Slf4j
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UserMapper userMapper;
    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    /**
     * 单设备登录：默认**关**。
     *
     * 这段逻辑原来靠"`StringRedisTemplate` 永远是 null"来跳过（`RedisAutoConfiguration`
     * 在 `MimoApplication` 里被 exclude 了）。KNOWN-002 接上 Redis 之后这句话就不成立了——
     * 如果不管，同一个账号在两台浏览器同时登录会互相踢掉，开发调试和 e2e 立刻全崩。
     * 所以把开关显式化：`mimo.security.single-device-login=true` 才生效。
     */
    @Value("${mimo.security.single-device-login:false}")
    private boolean singleDeviceLogin;

    public JwtAuthenticationFilter(JwtUtil jwtUtil, UserMapper userMapper) {
        this.jwtUtil = jwtUtil;
        this.userMapper = userMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String token = extractToken(request);

        if (StringUtils.hasText(token)) {
            try {
                if (jwtUtil.validateToken(token)) {
                    Long userId = jwtUtil.getUserId(token);

                    // 单设备登录校验：开关打开且 Redis 可用时才检查
                    if (singleDeviceLogin && redisTemplate != null) {
                        String storedToken = redisTemplate.opsForValue().get("mimo:token:" + userId);
                        if (storedToken != null && !storedToken.equals(token)) {
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"code\":401,\"message\":\"账号已在其他设备登录\"}");
                            return;
                        }
                    }

                    // 账号生命周期（v2.22.38）：停用 / 删除必须**下一次请求就生效**。
                    // 放在这里而不是各 Controller 里：一个地方管住全部入口（含 WebSocket 握手前的 HTTP 请求）。
                    // 每请求只多一次按 id 查（RowCaches 去重，Controller/Service 再取同一个人不再查库）。
                    User account = RowCaches.user(userMapper, userId);
                    if (account == null) {
                        writeError(response, HttpServletResponse.SC_UNAUTHORIZED, 1008,
                                "账号不存在或已被删除，请重新登录");
                        return;
                    }
                    if (!"ACTIVE".equals(account.getStatus())) {
                        String reason = account.getDisabledReason();
                        writeError(response, HttpServletResponse.SC_FORBIDDEN, 1007,
                                "账号已被停用"
                                        + (reason == null || reason.isBlank() ? "" : "：" + reason)
                                        + "。请联系管理员恢复后再试");
                        return;
                    }

                    String username = jwtUtil.getUsername(token);
                    String role = jwtUtil.getRole(token);

                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(
                                    userId, null,
                                    Collections.singletonList(new SimpleGrantedAuthority(role)));
                    authentication.setDetails(username);

                    SecurityContextHolder.getContext().setAuthentication(authentication);
                } else {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"code\":401,\"message\":\"登录已过期，请重新登录\"}");
                    return;
                }
            } catch (Exception e) {
                log.warn("JWT 解析异常: {}", e.getMessage());
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"code\":401,\"message\":\"Token无效，请重新登录\"}");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    /** 统一写一个错误 JSON。{@code extra} 里可能有用户填的原因，必须转义，否则引号会撕开 JSON。 */
    private void writeError(HttpServletResponse response, int status, int code, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":" + code + ",\"message\":\"" + jsonEscape(message) + "\"}");
    }

    static String jsonEscape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.toString();
    }

    private String extractToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
