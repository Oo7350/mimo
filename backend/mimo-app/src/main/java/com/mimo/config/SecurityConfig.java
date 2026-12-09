package com.mimo.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mimo.common.Result;
import com.mimo.common.ResultCode;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import javax.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;

@Configuration
@EnableWebSecurity
@EnableGlobalMethodSecurity(prePostEnabled = true)
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ObjectMapper objectMapper;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 未认证 / 无权限时也要回**同一个 Result 契约 + 真实状态码**（v2.22.34 / BUG-221）。
     *
     * <p>以前没配 {@code exceptionHandling}：Spring Security 的默认入口在"没登录"时回
     * **403 且是空响应体**（实测 {@code GET /api/issues/1} 不带 token → 403、没有 body），
     * 而"token 无效"走的是 JWT 过滤器 → 401 + body。同一个"没通过认证"有两种说法，
     * 前端只能靠状态码猜，也就分不清"该重新登录"和"你没权限"。
     *
     * <p>现在：**未认证 = 401**、**已认证但没权限 = 403**，两者都带
     * {@code {"code":…,"message":…}}，和业务异常的响应长得一样。前端 401 统一踢回登录页。
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf().disable()
            .cors()
            .and()
            .sessionManagement()
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            .and()
            .exceptionHandling()
                .authenticationEntryPoint((request, response, authException) ->
                        writeJson(response, HttpServletResponse.SC_UNAUTHORIZED, ResultCode.UNAUTHORIZED))
                .accessDeniedHandler((request, response, accessDeniedException) ->
                        writeJson(response, HttpServletResponse.SC_FORBIDDEN, ResultCode.FORBIDDEN))
            .and()
            .authorizeRequests()
                // Swagger & Knife4j
                .antMatchers("/swagger-ui/**", "/v3/api-docs/**", "/doc.html", "/webjars/**").permitAll()
                // 公开接口
                .antMatchers("/api/auth/register", "/api/auth/login").permitAll()
                // WebSocket
                .antMatchers("/api/ws/**").permitAll()
                // Wiki 附件下载（支持 ?token= query 供 <img> 场景，controller 内部校验 JWT）
                .antMatchers("/api/wiki/attachments/*/download").permitAll()
                // 其余需要认证
                .anyRequest().authenticated()
            .and()
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /** 过滤器层写 JSON：这里在 DispatcherServlet 之外，{@code @RestControllerAdvice} 管不着。 */
    private void writeJson(HttpServletResponse response, int status, ResultCode code) {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        try {
            response.getWriter().write(objectMapper.writeValueAsString(Result.error(code)));
        } catch (Exception e) {
            // 写不出去也不能把异常抛回过滤器链：状态码已经设好了，至少调用方能看到失败
            response.setStatus(status);
        }
    }
}
