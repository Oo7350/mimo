package com.mimo.support;

import com.mimo.entity.Issue;
import com.mimo.entity.Project;
import com.mimo.entity.Sprint;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.SprintMapper;

/**
 * 「同一行只取一次」的按 id 读缓存（v2.22.12）。
 *
 * <p>为什么要有它：`sql-trace2.mjs`（带参数的诊断脚本）在压测数据上量出四个接口里
 * **同一行被取了两次**——`/sprints/{id}/stats` 的 `projects WHERE id=217` 与 `sprints WHERE id=262`
 * 各 2 条、`/analytics/project/{id}/velocity` 的 `projects WHERE id=217` 2 条、
 * `/issues/{id}` 的 `issues WHERE id=4467` 2 条、`/workbench/my` 的 `projects WHERE id=24` 2 条。
 * 形状完全一样：**Controller 为了鉴权先取一次，Service 组装返回体又取一次**。
 *
 * <p>为什么不是 N+1、也不是上一轮的权限缓存：问的是"同一行"，不是"同一类对象的 N 个"。
 * 用 `IN` 批量压不掉（只有一个 id），权限缓存也不管（那是另一个命名空间）。
 *
 * <p>为什么用请求作用域：工作项/项目是**会被改的对象**，进程级缓存必须处理失效与并发，
 * 收益远不及风险。请求结束即失效，最坏情况是"同一个请求里看到的还是它自己写的值"——
 * 而这一点由写入路径主动清缓存兜住（见 {@link #invalidateAll()}）。
 *
 * <p>没有请求上下文（定时任务、WebSocket 推送、单测）时 {@link RequestScopedCache} 不缓存，
 * 每次现查。
 */
public final class RowCaches {

    private RowCaches() {
    }

    /** 项目按 id 取（同一请求内同 id 只查一次） */
    public static Project project(ProjectMapper mapper, Long id) {
        if (id == null) return null;
        return RequestScopedCache.get(RequestScopedCache.Namespace.ROW, "project:" + id,
                () -> mapper.selectById(id));
    }

    /** 迭代按 id 取 */
    public static Sprint sprint(SprintMapper mapper, Long id) {
        if (id == null) return null;
        return RequestScopedCache.get(RequestScopedCache.Namespace.ROW, "sprint:" + id,
                () -> mapper.selectById(id));
    }

    /**
     * 用户按 id 取（v2.22.38）。
     *
     * <p>认证过滤器每个请求都要看一次账号状态；Controller/Service 里通常还要再取一次
     * （拿用户名写审计、拼 VO）。不缓存的话每个请求白查一次 —— 这就是本类存在的理由。
     * 注意：逻辑删除的用户这里返回 null（`@TableLogic` 让 selectById 自带 `deleted = 0`）。
     */
    public static com.mimo.entity.User user(com.mimo.mapper.UserMapper mapper, Long id) {
        if (id == null) return null;
        return RequestScopedCache.get(RequestScopedCache.Namespace.ROW, "user:" + id,
                () -> mapper.selectById(id));
    }

    /** 工作项按 id 取 */
    public static Issue issue(IssueMapper mapper, Long id) {
        if (id == null) return null;
        return RequestScopedCache.get(RequestScopedCache.Namespace.ROW, "issue:" + id,
                () -> mapper.selectById(id));
    }

    /**
     * 清掉本请求里缓存过的所有行。
     *
     * <p>**写到这三张表就必须调它**：项目/迭代/工作项的更新、删除、状态流转。
     * 漏了的话，同一个请求里"先改后读"会拿到改之前的那一份——而这正是最容易出问题的地方
     * （Controller 先取一次做鉴权、Service 再改，改完若还有人从缓存里读，就是旧值）。
     * 粒度是整个命名空间：宁可我多清一次，也不要漏一行。
     */
    public static void invalidateAll() {
        RequestScopedCache.invalidate(RequestScopedCache.Namespace.ROW);
    }
}
