import { createRouter, createWebHistory, RouteRecordRaw } from "vue-router";
import { useUserStore } from "@/store/user";
import { ElMessage } from "element-plus";

const routes: RouteRecordRaw[] = [
  {
    path: "/login",
    name: "Login",
    component: () => import("@/views/Login.vue"),
    meta: { requiresAuth: false },
  },
  {
    path: "/register",
    name: "Register",
    component: () => import("@/views/Register.vue"),
    meta: { requiresAuth: false },
  },
  {
    path: "/",
    component: () => import("@/components/layout/MainLayout.vue"),
    meta: { requiresAuth: true },
    children: [
      {
        path: "",
        name: "Dashboard",
        component: () => import("@/views/Dashboard.vue"),
      },
      {
        path: "teams",
        name: "TeamList",
        component: () => import("@/views/TeamList.vue"),
      },
      {
        path: "teams/:id",
        name: "TeamDetail",
        component: () => import("@/views/TeamDetail.vue"),
      },
      {
        path: "projects/:id",
        name: "ProjectOverview",
        component: () => import("@/views/ProjectOverview.vue"),
      },
      {
        path: "projects/:id/board",
        name: "ProjectBoard",
        component: () => import("@/views/ProjectBoard.vue"),
      },
      {
        path: "projects/:id/sprints",
        name: "SprintList",
        component: () => import("@/views/SprintView.vue"),
      },
      {
        path: "projects/:id/sprints/:sprintId/burndown",
        name: "SprintBurndown",
        component: () => import("@/views/SprintView.vue"),
      },
      {
        path: "projects/:id/gantt",
        name: "ProjectGantt",
        component: () => import("@/views/GanttView.vue"),
      },
      {
        path: "projects/:id/analytics",
        name: "ProjectAnalytics",
        component: () => import("@/views/DeliveryAnalytics.vue"),
      },
      {
        path: "projects/:id/reports",
        name: "ReportList",
        component: () => import("@/views/ReportList.vue"),
      },
      {
        path: "projects/:id/workflow",
        name: "WorkflowDesigner",
        component: () => import("@/views/WorkflowDesigner.vue"),
      },
      {
        path: "projects/:id/wiki",
        name: "ProjectWiki",
        component: () => import("@/views/Wiki.vue"),
      },
      {
        path: "projects/:id/storymap",
        name: "StoryMap",
        component: () => import("@/components/issue/story/StoryMap.vue"),
        meta: { hideSidebar: true },
      },
      {
        path: "projects",
        name: "ProjectList",
        component: () => import("@/views/ProjectList.vue"),
      },
      {
        path: "profile",
        name: "Profile",
        component: () => import("@/views/Profile.vue"),
      },
      {
        path: "calendar",
        name: "Calendar",
        component: () => import("@/views/CalendarView.vue"),
      },
      {
        path: "announcements",
        name: "Announcements",
        component: () => import("@/views/Announcements.vue"),
      },
      {
        path: "email/inbox",
        name: "EmailInbox",
        component: () => import("@/views/EmailInbox.vue"),
      },
      {
        path: "email/accounts",
        name: "EmailAccounts",
        component: () => import("@/views/EmailAccounts.vue"),
      },
      {
        // 工作项的"落地页"：邮件通知、站内通知、外部链接统一指到 /issues/:id，
        // 由它解析出 projectId 再转到看板并打开详情。
        // 此前没有这条路由，EmailNotificationService 拼出来的 /issues/{id} 全是死链。
        path: "issues/:id",
        name: "IssueRedirect",
        component: () => import("@/views/IssueRedirect.vue"),
      },
      {
        // v2.22.30（BUG-207）：这条路由以前**没有** requiresPermission，
        // 而侧边栏按 level.manage 藏它 —— 于是普通成员手打 /admin/levels 能看到整页
        // L1~L4 卡片（只有数据请求被后端 403 挡住），页面半开着。守卫要和菜单同口径。
        path: "admin/levels",
        name: "LevelManage",
        component: () => import("@/views/LevelManage.vue"),
        meta: { requiresPermission: "level.manage" },
      },
      {
        // 审批管理是"管理员 ∪ 团队管理员"的页面：团队管理员不在 RBAC 的 approval.manage 里，
        // 但后端明确允许他们审批本团队的请求（GET /approvals/team/{id}/pending）。
        // 只按 approval.manage 拦会把团队管理员弹回工作台，菜单和页面对不上。
        path: "admin/approvals",
        name: "ApprovalList",
        component: () => import("@/views/ApprovalList.vue"),
        meta: { requiresManager: true },
      },
      {
        path: "admin/roles",
        name: "RoleManage",
        component: () => import("@/views/RoleManage.vue"),
        meta: { requiresPermission: "role.manage" },
      },
      {
        // v2.22.30（BUG-207）：这三条的守卫码以前一律写 role.manage，和侧边栏用的
        // audit.log.view / settings.manage 不一致 —— 只有 settings.manage 的账号菜单里看得见
        // 「Webhook 集成」，点进去却被弹回工作台并提示「无访问权限：role.manage」。
        // 菜单按哪个码显示，守卫就按哪个码放行。
        path: "admin/audit-logs",
        name: "AuditLogs",
        component: () => import("@/views/AuditLogs.vue"),
        meta: { requiresPermission: "audit.log.view" },
      },
      {
        path: "admin/webhooks",
        name: "Webhooks",
        component: () => import("@/views/Webhooks.vue"),
        meta: { requiresPermission: "settings.manage" },
      },
      {
        path: "admin/email-send-logs",
        name: "EmailSendLogs",
        component: () => import("@/views/EmailSendLogs.vue"),
        meta: { requiresPermission: "settings.manage" },
      },
    ],
  },
  {
    path: "/:pathMatch(.*)*",
    redirect: "/",
  },
];

const router = createRouter({
  history: createWebHistory(),
  routes,
});

// 路由守卫 - 认证 + 权限检查
router.beforeEach(async (to, _from, next) => {
  const userStore = useUserStore();
  const requiresAuth = to.meta.requiresAuth !== false;

  if (requiresAuth && !userStore.token) {
    next({ name: "Login", query: { redirect: to.fullPath } });
    return;
  }
  if (!requiresAuth && userStore.token) {
    next({ name: "Dashboard" });
    return;
  }

  // 管理者级入口（v2.22.30 / BUG-207）：只认后端给的 adminScope（SYSTEM / TEAM / NONE），
  // 不自己拼权限码 —— 团队管理员的身份在后端才算得准，前端自己算会漏掉旧字段兜底的那种。
  if (to.meta.requiresManager) {
    // 刷新页面时 token 在 localStorage 里、userInfo 还是空的：不等一次 `GET /auth/profile`，
    // adminScope 会退回 "NONE"，**管理员自己**也会被弹回工作台（第一版就是这么错的，量出来的）。
    if (!userStore.userInfo) await userStore.fetchUserInfo();
    if (userStore.adminScope === "NONE") {
      ElMessage.error("无访问权限：审批管理只对管理员与团队管理员开放");
      next({ name: "Dashboard" });
      return;
    }
  }

  // 权限码检查
  if (to.meta.requiresPermission) {
    const { usePermissionStore } = await import("@/store/permission");
    const permStore = usePermissionStore();
    // await 在途请求本身（fetch 现在返回同一个 promise），否则并发拉取时会拿到空结果
    await permStore.fetch();
    const code = to.meta.requiresPermission as string;
    // 与后端 AccessControlService.isSystemAdmin 的口径保持一致：RBAC 权限码 ∪ 旧字段管理员。
    // 只判 RBAC 会出现"设置菜单里有、点进去被弹回工作台"——菜单按并集显示，守卫也必须按并集放行。
    const isLegacyAdmin = userStore.userInfo?.role === "ROLE_ADMIN";
    if (!permStore.has(code) && !isLegacyAdmin) {
      ElMessage.error("无访问权限：" + code);
      next({ name: "Dashboard" });
      return;
    }
  }
  next();
});

export default router;
