package com.mimo.config;

import com.mimo.common.HttpStatusMapper;
import com.mimo.common.Result;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 把 {@code Result.code} 翻译成真实 HTTP 状态码（v2.22.34 / BUG-221）。
 *
 * <p>为什么要有这一层，而不是只改 {@code GlobalExceptionHandler}：控制器里除了抛 {@code BusinessException}，
 * 还有**直接 return Result.error(...)** 的路径（AI 那 8 处 {@code SERVICE_UNAVAILABLE}）。只改异常处理器
 * 会漏掉它们，而漏一个就等于契约没统一。这一层对**所有** {@code Result} 响应体生效，
 * 是唯一的口径来源。
 *
 * <p>它只做一件事：{@code code != 200} 时设置响应状态；body 一个字节不改（还是
 * {@code {code, message, data}}）。因此：
 *
 * <ul>
 *   <li>只认状态码的调用方（脚本 / 网关 / 监控 / 浏览器下载）拿到的是真话；</li>
 *   <li>只认 body 的老前端继续按 {@code code} 判断，行为不变。</li>
 * </ul>
 *
 * <p>不处理的东西：文件下载（Controller 直接写流，body 不是 {@code Result}）、SSE 流、
 * 以及本来就带状态的异常分支（它们设的状态和这里算出来的一致）。
 */
@RestControllerAdvice
public class ResultStatusAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        // 全部放行：真正决定要不要改状态的是下面"body 是不是 Result"
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body,
                                  MethodParameter returnType,
                                  MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request,
                                  ServerHttpResponse response) {
        if (body instanceof Result<?> result && result.getCode() != 200) {
            response.setStatusCode(HttpStatus.valueOf(HttpStatusMapper.statusOf(result.getCode())));
        }
        return body;
    }
}
