package com.mimo.common;

/**
 * 业务错误码 → 真实 HTTP 状态码。
 *
 * <p>来历（v2.22.34 / BUG-221）：以前所有业务异常都由 {@code GlobalExceptionHandler} 包成
 * HTTP **200** + body {@code {"code":403,...}}。前端靠 {@code code} 判断，看着能用；
 * 但所有**不解析 body 的地方**都被骗了：
 *
 * <ul>
 *   <li>curl / 脚本 / 网关 / 监控看的是状态码 —— 403 无权限、1301 取不到、1004 密码错，一律算成功；</li>
 *   <li>浏览器下载（{@code responseType: blob}）拿到 200 就当文件存下来：
 *       实测导出 CSV 到不存在的项目，用户下到一个名叫 {@code issues-….csv} 的文件，
 *       内容却是 {@code {"code":1201,"message":"项目不存在"}}。</li>
 * </ul>
 *
 * <p>现在的规则：**HTTP 状态按语义，body 契约一个字不改**（还是 {@code {code, message, data}}）。
 * 这样"看得懂 body 的"和"只看状态码的"两边拿到的是同一个结论。
 *
 * <p>特别地，{@code 1004 密码错误} 映射成 **401**：它是"认证没通过"，不是"请求格式不对"。
 * 前端对 401 的处理要分清"登录接口本身失败"和"会话过期"，不能一律踢回登录页 —— 见
 * {@code frontend/src/api/request.ts} 里的 {@code AUTH_ENDPOINTS}。
 *
 * <p>这里只放**纯数字**映射：{@code mimo-common} 不依赖 spring-web，{@code HttpStatus} 由 mimo-app 那边换。
 */
public final class HttpStatusMapper {

    private HttpStatusMapper() {
    }

    /** 业务码 → HTTP 状态码。未知的 1xxx/4xxx 按"请求不成立"= 400；5xx 及以上按 500。 */
    public static int statusOf(int code) {
        switch (code) {
            case 200: return 200;
            case 400: return 400;
            case 401: return 401;
            case 403: return 403;
            case 404: return 404;
            case 409: return 409;
            case 500: return 500;
            case 503: return 503;

            // ---- 1xxx 业务码：按语义归类 ----
            case 1001: // 用户名已存在
            case 1002: // 邮箱已被注册
            case 1009: // 最后一个可用的系统管理员不能停用/删除
            case 1010: // 他还是团队群主，得先转交
            case 1011: // 他还是项目负责人，得先转交
            case 1012: // 他手上还有未完成工作项，要带 force
            case 1102: // 团队名称已存在
            case 1104: // 已是团队成员
            case 1402: // Sprint 日期冲突
                return 409;

            case 1003: // 用户不存在
            case 1101: // 团队不存在
            case 1201: // 项目不存在
            case 1301: // 任务不存在
            case 1302: // 看板列不存在
            case 1401: // Sprint 不存在
                return 404;

            case 1004: // 密码错误
            case 1005: // Token 已过期
            case 1006: // Token 无效
            case 1008: // 账号已被删除（身份不存在了）
                return 401;

            case 1007: // 账号已被停用（人还在，只是不许进）
            case 1103: // 非团队管理员
            case 1202: // 非项目成员
                return 403;

            default:
                // 未知码：只有落在 500..599 这个"服务器错"窄带里才当 500（别的数字也不是合法状态码），
                // 其余一律按"请求不成立"= 400 —— 重要的是**永远不是 200**。
                return code >= 500 && code < 600 ? 500 : 400;
        }
    }
}
