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
        path: "knowledge",
        name: "KnowledgeHub",
        component: () => import("@/views/KnowledgeHub.vue"),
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
        // 「我的申请」（v2.22.36）：所有人可见、不需要任何权限。
        // 这一页存在的理由就是"普通成员也得看得见自己提了什么、卡在谁那儿" ——
        // 加权限等于把它变成只有管理员能看的东西，那就白做了。
        path: "my-requests",
        name: "MyRequests",
        component: () => import("@/views/MyRequests.vue"),
      },
      {
        // 审批管理是"管理员 ∪ 团队管理员 ∪ 普通成员"都能进的页面（v2.22.30 / BUG-207）：
        //   - 管理员 / 团队管理员：看「待审批」+「我的申请」（页面里按 adminScope 决定取哪一份）
        //   - 普通成员：只看「我的申请」。**不能把他弹回工作台** —— 通知里
        //     「审批已通过」的点击就指向这里，弹回去等于把他的申请进度藏起来
        //     （CI run #112 就是这么红的：chain-links 用 lisi 点通知，而 lisi 在全新库里不是团队管理员）。
        path: "admin/approvals",
        name: "ApprovalList",
        component: () => import("@/views/ApprovalList.vue"),
      },
      {
        // 账号管理（v2.22.38）：系统管理员管全部，团队管理员管自己团队里的人 —— 与后端同口径。
        // 所以这里用 requiresManager（adminScope != NONE），不绑具体权限码：
        // 团队管理员没有 user.manage 这类码，绑码就等于"有功能、没入口"（v2.22.30 / BUG-207 的老坑）。
        path: "admin/users",
        name: "UserManage",
        component: () => import("@/views/UserManage.vue"),
        meta: { requiresManager: true },
      },
      {
        // 回收站（v2.22.41）：**不绑权限码**。
        // 理由：能恢复的人不只是管理员 —— 项目负责人也能恢复自己项目的项目/迭代/工作项，
        // 而"负责人"这个身份没有任何一个权限码能表达（v2.22.30 / BUG-207 的老坑：
        // 菜单按码藏 = 有功能、没入口）。彻底删除的权限在后端判，前端只是别给点不动的按钮。
        path: "admin/recycle-bin",
        name: "RecycleBin",
        component: () => import("@/views/RecycleBin.vue"),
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

  // 管理能力检查（v2.22.38）：只看后端给的 adminScope，不自己拼权限码 ——
  // 团队管理员有"管账号"的能力却没有对应权限码，按码判就会把他挡在自己的页面外面。
  if (to.meta.requiresManager) {
    if (!userStore.userInfo) await userStore.fetchUserInfo();
    // 请求失败已由请求层说明，尚未拿到身份时不能推断为无权限。
    if (!userStore.userInfo) return next({ name: "Dashboard" });
    if (!userStore.isManager) {
      ElMessage.error("只有管理员或团队管理员能打开这一页");
      next({ name: "Dashboard" });
      return;
    }
  }

  // 权限码检查
  if (to.meta.requiresPermission) {
    // 刷新页面时 token 在 localStorage 里、userInfo 还是空的：不等一次 `GET /auth/profile`，
    // 下面那句旧字段兜底（`userInfo?.role === "ROLE_ADMIN"`）读到的永远是 undefined，
    // 于是"管理员自己"也会被弹回工作台并提示无访问权限（v2.22.30 的 requiresManager
    // 第一版就是这么错的，量出来的；这里同族，一并等一次）。
    if (!userStore.userInfo) await userStore.fetchUserInfo();
    const { usePermissionStore } = await import("@/store/permission");
    const permStore = usePermissionStore();
    // await 在途请求本身（fetch 现在返回同一个 promise），否则并发拉取时会拿到空结果
    await permStore.fetch();
    const code = to.meta.requiresPermission as string;
    // 与后端 AccessControlService.isSystemAdmin 的口径保持一致：RBAC 权限码 ∪ 旧字段管理员。
    // 只判 RBAC 会出现"设置菜单里有、点进去被弹回工作台"——菜单按并集显示，守卫也必须按并集放行。
    const isLegacyAdmin = userStore.userInfo?.role === "ROLE_ADMIN";
    if (!permStore.loaded && !isLegacyAdmin) return next({ name: "Dashboard" });
    if (!permStore.has(code) && !isLegacyAdmin) {
      ElMessage.error("无访问权限：" + code);
      next({ name: "Dashboard" });
      return;
    }
  }
  next();
});

export default router;
