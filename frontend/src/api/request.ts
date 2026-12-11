import axios from "axios";
import { ElMessage } from "element-plus";

const request = axios.create({
  baseURL: "/api",
  timeout: 15000,
  headers: { "Content-Type": "application/json" },
});

/**
 * 这几个接口的 401/409 是"这次操作的结果"，不是"会话过期"（v2.22.34 / BUG-221）。
 *
 * 后端从 v2.22.34 起按语义回真实状态码：登录密码错 = **401**、用户名已存在 = **409**。
 * 如果在登录页也走"401 → 清 token + 踢回登录页 + 提示登录已过期"那套，
 * 用户明明只是密码打错，却被告知"登录已过期"还被弹一下 —— 所以这里按接口区分。
 */
const AUTH_ENDPOINTS = ["/auth/login", "/auth/register"];

/**
 * 会话过期的处理只能做一次（v2.22.34 / BUG-223）。
 *
 * 一个页面会并发发好几个请求，token 过期时它们会**同时** 401：以前每一条都弹一句
 * "登录已过期"，实测一次跳转弹了 **7 条**提示（1 条 401 + 6 条重复的「未授权，请先登录」）。
 * 这里用时间窗去重：2 秒内的后续 401 只静默失败，不再说话。
 */
let kickedAt = 0;

function isAuthEndpoint(url?: string) {
  if (!url) return false;
  return AUTH_ENDPOINTS.some((p) => url.includes(p));
}

/**
 * 从错误响应里取"人能看懂的那句话"。
 *
 * v2.22.34：下载失败时 `response.data` 是 **Blob**（请求带了 `responseType: 'blob'`），
 * 直接读 `.message` 永远是 undefined，用户只会看到"请求失败 (404)"。这里把 Blob 读成文本再解析。
 */
async function serverMessage(error: any): Promise<string> {
  const data = error?.response?.data;
  if (data == null) return "";
  if (data instanceof Blob) {
    try {
      const text = await data.text();
      const json = JSON.parse(text);
      return json?.message || json?.error || "";
    } catch {
      return "";
    }
  }
  if (typeof data === "string") {
    try {
      return JSON.parse(data)?.message || "";
    } catch {
      return "";
    }
  }
  return data.message || data.error || "";
}

// 请求拦截器 - 加 JWT
request.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem("token");
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// 响应拦截器
request.interceptors.response.use(
  (response) => {
    // 文件下载等 blob 响应直接返回原始 response（真正的文件在 response.data 里）
    if (response.config.responseType === "blob") {
      return response;
    }
    const res = response.data;
    if (res.code !== 200) {
      ElMessage.error(res.message || "请求失败");
      return Promise.reject(new Error(res.message));
    }
    return res;
  },
  async (error) => {
    if (error.response) {
      const status = error.response.status;
      const url: string = error.config?.url || "";
      const serverMsg = await serverMessage(error);
      if (status === 401 && !isAuthEndpoint(url)) {
        localStorage.removeItem("token");
        localStorage.removeItem("user");
        if (Date.now() - kickedAt > 2000) {
          kickedAt = Date.now();
          ElMessage.error(serverMsg || "登录已过期，请重新登录");
          // 必须整页跳：只 router.push("/login") 会被路由守卫挡回去 ——
          // 守卫看到 Pinia 里 token 还在（localStorage 清了、store 没清），就把 /login 重定向回工作台，
          // 结果"提示登录已过期"却停在首页（实测就是这样）。整页跳同时把 store 一起重置。
          if (window.location.pathname !== "/login") {
            // 带一个标记走：整页跳会把刚弹的提示一起冲掉，登录页看到 `expired=1` 会自己说一句，
            // 否则用户就是"莫名其妙回到了登录页、没人告诉他为什么"
            window.location.replace("/login?expired=1");
          }
        }
      } else if (status === 403 && error.response.data?.code === 1007) {
        // 账号被停用（v2.22.38）：他不是"没权限点这个按钮"，而是"整个账号进不来了"。
        // 留在页面上只会看到每个请求都弹一句"账号已被停用"，所以清掉登录态回登录页，
        // 由登录页说明原因（?disabled=1）。和 401 那套一样整页跳，避免路由守卫把 /login 挡回去。
        localStorage.removeItem("token");
        localStorage.removeItem("user");
        if (Date.now() - kickedAt > 2000) {
          kickedAt = Date.now();
          if (window.location.pathname !== "/login") {
            window.location.replace("/login?disabled=1");
          }
        }
      } else if (status === 403) {
        ElMessage.error(serverMsg || "无操作权限");
      } else if (status >= 500) {
        ElMessage.error(serverMsg || `服务器错误 (${status})`);
      } else {
        ElMessage.error(serverMsg || `请求失败 (${status})`);
      }
    } else {
      ElMessage.error("网络连接异常");
    }
    // 已经弹过一次了：调用方自己的 catch 里别再弹一遍（同一个错误说两次，用户只会更糊涂）
    if (error && typeof error === "object") {
      (error as any).mimoHandled = true;
    }
    return Promise.reject(error);
  }
);

export default request;
