package com.mimo.support;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 一次 HTTP 请求内「问过就不再问」的缓存。
 *
 * <p>为什么要它（v2.22.11，BUG-167）：`e2e/query-probe.mjs` 量出 `/workbench/team` 一次请求
 * 打了 22 条 SQL、`/workbench/my` 21 条，其中权限判定被反复问同一件事——同一个用户"是不是
 * 管理员"在一个请求里能被问 3 遍，每次都是 2 条（角色 + 权限）甚至 6 条（旧字段 + RBAC）。
 * 这类重复不是 N+1，用 `IN` 批量也压不掉：问的还是同一个问题，只是没人记着答案。
 *
 * <p>为什么是**请求作用域**而不是进程缓存：权限可以随时被改（管理员改角色、组长换人），
 * 进程级缓存会让"刚收回的权限还能用"成为真实漏洞。请求结束就失效，权限变更的最坏延迟
 * 等于"这一个请求的时间"，与改造前无差别。
 *
 * <p>没有请求上下文时（定时任务、WebSocket 推送、单元测试）**不缓存**，每次现查——
 * 宁可多打一条 SQL，也不要在无请求线程里持有一份可能过期的判定。
 *
 * <p>用法：
 * <pre>{@code
 * boolean admin = RequestScopedCache.get(Namespace.PERMISSION, "sys:" + userId,
 *         () -> computeIsSystemAdmin(userId));
 * }</pre>
 *
 * <p>写入路径（改角色、改成员、改用户角色）必须调 {@link #invalidate(String)}，
 * 否则"同一个请求里先改后判"会读到旧答案。这条约束写在 {@code AGENTS.md} 的决策表里。
 */
public final class RequestScopedCache {

    /** 请求属性名：整个缓存表挂在请求上，请求结束由容器丢弃 */
    private static final String ATTR = "mimo.requestScopedCache";

    /** 缓存 null 的占位：查不到也是一种"答案"，不该被当成未命中再问一次 */
    private static final Object NULL = new Object();

    /**
     * 命名空间：按"谁的答案"分组，失效时按组清。
     *
     * <p>权限相关的判定（`RoleService` 的 RBAC 查询、`AccessControlService` 的旧字段兜底）
     * 统一用 {@link #PERMISSION}——它们是同一份事实的不同侧面，分开失效只会漏。
     */
    public static final class Namespace {
        public static final String PERMISSION = "permission";

        /**
         * 按 id 取到的行（项目/迭代/工作项），见 {@code com.mimo.support.RowCaches}。
         *
         * <p>单独一个命名空间：行失效的时机跟权限完全不同——权限在"改授权"时变，
         * 行在"改数据"时变，混在一起只会让两边都清得过勤或不清。
         */
        public static final String ROW = "row";

        private Namespace() {
        }
    }

    private RequestScopedCache() {
    }

    /**
     * 取缓存；没有就调 {@code loader} 取一次并记住。
     *
     * <p>{@code key} 必须能把"输入"完整区分开（例如用户 id + 权限码 + 作用域），
     * 拼错了就会串答案——这是这种缓存唯一的危险点。
     */
    @SuppressWarnings("unchecked")
    public static <T> T get(String namespace, String key, Supplier<T> loader) {
        Map<String, Object> store = store();
        if (store == null) return loader.get();

        String composite = namespace + '\u0000' + key;
        if (store.containsKey(composite)) {
            Object hit = store.get(composite);
            return hit == NULL ? null : (T) hit;
        }
        T value = loader.get();
        store.put(composite, value == null ? NULL : value);
        return value;
    }

    /** 清掉某个命名空间下的全部答案（写入路径改完权限后调用） */
    public static void invalidate(String namespace) {
        Map<String, Object> store = store();
        if (store == null || store.isEmpty()) return;
        String prefix = namespace + '\u0000';
        Iterator<String> it = store.keySet().iterator();
        while (it.hasNext()) {
            if (it.next().startsWith(prefix)) it.remove();
        }
    }

    /** 当前请求缓存里有多少条（诊断/测试用；没有请求上下文返回 -1） */
    public static int size() {
        Map<String, Object> store = store();
        return store == null ? -1 : store.size();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> store() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs == null) return null;
        Object existing = attrs.getAttribute(ATTR, RequestAttributes.SCOPE_REQUEST);
        if (existing instanceof Map<?, ?> map) return (Map<String, Object>) map;
        Map<String, Object> created = new HashMap<>();
        attrs.setAttribute(ATTR, created, RequestAttributes.SCOPE_REQUEST);
        return created;
    }
}
