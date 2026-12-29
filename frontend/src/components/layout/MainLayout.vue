<template>
  <el-container class="mimo-layout" :class="{ 'compact-profile': compactNavigation }">
    <!-- 顶栏 -->
    <el-header class="mimo-header" height="56px">
      <div class="mimo-header__left">
        <button type="button" class="mimo-header__logo" @click="$router.push('/')">
          <img class="mimo-header__logo-icon" src="/midi.png" alt="" />
          <span>Mimo</span>
        </button>
        <BreadcrumbNav />
        <!-- 项目切换下拉（仅在看板/Sprint/报告页面显示） -->
        <div v-if="isProjectPage" class="project-switcher" style="margin-left: 12px">
          <el-select
            :model-value="currentProjectId"
            placeholder="切换项目"
            size="small"
            style="width: 200px"
            @change="switchProject"
          >
            <el-option
              v-for="p in myProjects"
              :key="p.id"
              :label="p.name"
              :value="p.id"
            />
          </el-select>
        </div>
      </div>
      <div class="mimo-header__center">
        <button class="cmd-trigger" aria-label="搜索" @click="openCommandPalette">
          <el-icon><Search /></el-icon>
          <span>搜索...</span>
          <kbd>Ctrl K</kbd>
        </button>
      </div>
      <div class="mimo-header__right">
        <el-tooltip :content="appStore.darkMode ? '切换浅色模式' : '切换深色模式'" placement="bottom">
          <button type="button" aria-label="切换主题" class="mimo-header__theme-toggle" @click="appStore.toggleDarkMode()">
            <el-icon :size="18"><Sunny v-if="appStore.darkMode" /><Moon v-else /></el-icon>
          </button>
        </el-tooltip>
        <el-badge class="mimo-header__notification-badge" :value="unreadCount" :max="99" :hidden="unreadCount === 0">
          <button type="button" :aria-expanded="showNotifications" aria-label="查看通知" class="mimo-header__bell" @click="toggleNotifications">
            <el-icon :size="18"><Bell /></el-icon>
          </button>
        </el-badge>
        <div v-if="showNotifications" class="notification-dropdown" @click.stop>
          <div class="notification-dropdown__header">
            <span>通知</span>
            <el-button v-if="unreadCount > 0" text size="small" @click="handleMarkAllRead">
              全部已读
            </el-button>
          </div>
          <div v-if="notifLoading" class="notification-dropdown__empty">
            加载中...
          </div>
          <div v-else-if="notifFailed" class="notification-dropdown__empty">
            通知加载失败 <el-button link type="primary" @click="fetchNotifications">重试</el-button>
          </div>
          <div v-else-if="!notifications.length" class="notification-dropdown__empty">
            <el-empty description="暂无通知" :image-size="60" />
          </div>
          <div v-else class="notification-dropdown__list">
            <div
              v-for="n in notifications"
              :key="n.id"
              :class="['notif-item', { 'notif-item--unread': !n.isRead }]"
              @click="handleNotifClick(n)"
            >
              <div class="notif-item__dot" v-if="!n.isRead" />
              <div class="notif-item__content">
                <div class="notif-item__title">{{ n.title }}</div>
                <div class="notif-item__text">{{ n.content }}</div>
                <div class="notif-item__time">{{ formatRelativeTime(n.createdAt) }}</div>
              </div>
            </div>
          </div>
        </div>
        <el-dropdown trigger="click" @command="handleCommand">
          <span class="mimo-header__user">
            <el-avatar :size="30" icon="UserFilled" :class="{ 'is-admin': isAdminAccount }" />
            <span class="mimo-header__username">{{ userStore.username }}</span>
            <!-- 管理员在顶栏就有身份标记：不然"我能看全员任务流"这件事只有自己知道 -->
            <AdminBadge v-if="isAdminAccount" size="small" :label="adminLabel" />
            <el-icon><ArrowDown /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="profile">个人信息</el-dropdown-item>
              <!-- 引导入口常驻：看过一次也能重看，且分主题，避免在错的页面讲错的东西 -->
              <el-dropdown-item command="tour:welcome" :divided="false">新手引导 · 快速上手</el-dropdown-item>
              <el-dropdown-item command="tour:board">新手引导 · 看板实操</el-dropdown-item>
              <el-dropdown-item command="tour:collab">新手引导 · 协作与治理</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </el-header>

    <el-container>
      <!-- 侧边栏（深色主题） -->
      <el-aside class="mimo-sidebar" :style="{ width: sidebarWidth }">
        <div class="mimo-sidebar__wrapper">
          <el-menu
            :default-active="activeMenu"
            :collapse="isCollapsed"
            router
            :collapse-transition="false" class="mimo-sidebar__menu"
          >
            <!-- 进入项目后：左侧切换成项目内导航，不再显示全局功能清单 -->
            <template v-if="currentProjectId">
              <div class="mimo-nav-back" @click="router.push('/projects')">
                <el-icon><ArrowLeft /></el-icon>
                <span v-show="!isCollapsed">全部项目</span>
              </div>
              <div v-show="!isCollapsed" class="mimo-nav-project">{{ currentProjectName }}</div>
              <el-menu-item v-for="item in projectNavItems" :key="item.path" :index="item.path">
                <MimoIcon :name="item.icon" :size="18" />
                <template #title>{{ item.label }}</template>
              </el-menu-item>
            </template>

            <!-- 全局：我的工作 / 项目 / 团队 / 设置 四层，管理类功能全部收进「设置」 -->
            <template v-else>
              <template v-for="group in visibleNavGroups" :key="group.key">
                <div v-show="!isCollapsed" class="mimo-nav-label">{{ group.label }}</div>
                <el-menu-item v-for="item in group.items" :key="item.path" :index="item.path">
                  <MimoIcon :name="item.icon" :size="18" />
                  <template #title>{{ item.label }}</template>
                </el-menu-item>
              </template>
            </template>
          </el-menu>

          <button type="button" :aria-label="isCollapsed ? '展开导航' : '收起导航'" class="mimo-sidebar__toggle" @click="toggleSidebar">
            <el-icon :size="18">
              <Fold v-if="!isCollapsed" />
              <Expand v-else />
            </el-icon>
          </button>
        </div>
      </el-aside>

      <el-main class="mimo-content">
        <router-view v-slot="{ Component }">
          <!-- 页面级 key：切换项目/页面时重挂载页面组件，但保留外层布局与连接 -->
          <component :is="Component" :key="route.path" />
        </router-view>
      </el-main>
    </el-container>

    <CommandPalette />
    <AiChatPanel />
  </el-container>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from 'vue'
import { useMediaQuery } from '@vueuse/core'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/store/user'
import { useAppStore } from '@/store/app'
import { usePermissionStore } from '@/store/permission'
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus'
import { getMyProjects } from '@/api/project'
import type { ProjectVO } from '@/types'
import BreadcrumbNav from './BreadcrumbNav.vue'
import AdminBadge from '@/components/common/AdminBadge.vue'
import CommandPalette from '@/components/common/CommandPalette.vue'
import AiChatPanel from '@/components/common/AiChatPanel.vue'
import { useTour, abortTourOnNavigate, type TourTopic } from '@/composables/useTour'
import { useNotifications } from '@/composables/useNotifications'
import { useWebSocket } from '@/composables/useWebSocket'
import { useCommandPalette } from '@/composables/useCommandPalette'
// 侧边栏图标改用自有 SVG（frontend/src/assets/icons/）：导航配置里存的是**文件名**，
// 模板里用 <MimoIcon :name="item.icon" /> 渲染。
// 上面 Sun/Moon、下面的 ArrowLeft/Fold/Expand/Search/Bell 这些零散图标仍来自
// @element-plus/icons-vue —— 它们在 main.ts 里已全局注册，不需要逐个 import。
import MimoIcon from '@/components/common/MimoIcon.vue'
import { formatRelativeTime } from '@/utils/constants'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const appStore = useAppStore()
const { startTour, maybeAutoTour } = useTour()
const { unreadCount, notifications, loading: notifLoading, failed: notifFailed, fetchNotifications, handleMarkRead, handleMarkAllRead } = useNotifications()
const { connect: wsConnect, disconnect: wsDisconnect } = useWebSocket()
const { open: openCommandPalette } = useCommandPalette()

// 窄屏默认收起导航，给正文留出空间，临时展开导航不修改其他页面的偏好。
const narrowScreen = useMediaQuery('(max-width: 640px)')
const compactNavigation = computed(() => narrowScreen.value)
const mobileNavOpen = ref(false)
watch([compactNavigation, () => route.path], () => { mobileNavOpen.value = false })
const isCollapsed = computed(() => compactNavigation.value ? !mobileNavOpen.value : appStore.sidebarCollapsed)
function toggleSidebar() {
  if (compactNavigation.value) mobileNavOpen.value = !mobileNavOpen.value
  else appStore.toggleSidebar()
}
const sidebarWidth = computed(() => isCollapsed.value ? '64px' : '230px')

// 全局三层导航：我的工作 / 项目 / 团队 / 设置（管理类功能不再平铺在一级菜单）
const navGroups = [
  {
    key: 'work',
    label: '我的工作',
    items: [
      { label: '工作台', path: '/', icon: 'nav-home' },
      // v2.22.36：这一条以前不存在 —— 审批申请的「我的申请」页签藏在管理员的「审批管理」里，
      // 普通成员菜单上看不到；变更申请更是只有"回那张卡里翻"一条路。放在常用组第一屏。
      { label: '我的申请', path: '/my-requests', icon: 'nav-approval' },
      { label: '日历', path: '/calendar', icon: 'nav-calendar' },
      { label: '公告', path: '/announcements', icon: 'nav-megaphone' },
      { label: '收件箱', path: '/email/inbox', icon: 'nav-inbox' },
      { label: '邮箱绑定', path: '/email/accounts', icon: 'nav-mail-account' },
    ],
  },
  {
    key: 'project',
    label: '项目',
    items: [{ label: '项目列表', path: '/projects', icon: 'nav-folder' }],
  },
  {
    key: 'team',
    label: '团队',
    items: [{ label: '团队管理', path: '/teams', icon: 'nav-team' }],
  },
]

const adminNavGroup = {
  key: 'settings',
  label: '设置',
  items: [
    // 账号管理（v2.22.38）：停用 / 恢复 / 删除账号。anyManager —— 团队管理员能管自己团队里的人，
    // 但没有任何一个权限码能表达这件事，只按码藏就变成"后端放行、前端没入口"。
    { label: '账号管理', path: '/admin/users', icon: 'nav-team', anyManager: true },
    // 回收站（v2.22.41）：不加任何可见性条件 —— 项目负责人要能进来恢复自己删掉的东西，
    // 而他不是"管理员"。列出来的范围由后端按身份裁（管理员看全部 / 团队管理员看自己团队 /
    // 其余人只看自己是负责人的），所以普通成员进来看到空列表是**对的**，不是漏权限。
    { label: '回收站', path: '/admin/recycle-bin', icon: 'nav-trash' },
    { label: '等级管理', path: '/admin/levels', icon: 'nav-level', perm: 'level.manage' },
    { label: '角色权限', path: '/admin/roles', icon: 'nav-role', perm: 'role.manage' },
    // anyManager：团队管理员（adminScope=TEAM）没有 approval.manage 权限码，但后端允许他
    // 审批本团队的请求；只按权限码藏，他就"有功能、没入口"（v2.22.30 / BUG-207）。
    { label: '审批管理', path: '/admin/approvals', icon: 'nav-approval', perm: 'approval.manage', anyManager: true },
    { label: '操作审计', path: '/admin/audit-logs', icon: 'nav-audit', perm: 'audit.log.view' },
    { label: 'Webhook 集成', path: '/admin/webhooks', icon: 'nav-webhook', perm: 'settings.manage' },
    { label: '邮件发送日志', path: '/admin/email-send-logs', icon: 'nav-mail-log', perm: 'settings.manage' },
  ],
}

/**
 * 菜单可见性用 **RBAC 能力** 判断，不再看 `users.role`。
 *
 * 改这一处的理由：后端 v2.18.2 已经把"是不是管理员"收敛到 AccessControlService（RBAC 优先），
 * 前端却还在用旧字段 `role === 'ROLE_ADMIN'` 决定要不要显示整个「设置」分组 ——
 * 结果是"只在 RBAC 里有角色、旧字段没同步"的管理员根本看不到这些页面（后端放行、前端藏起来）。
 * 旧字段只保留一个用途：权限码还没拉回来时兜底，避免刷新瞬间菜单闪一下。
 */
const permissionStore = usePermissionStore()
const isLegacyAdmin = computed(() => userStore.userInfo?.role === 'ROLE_ADMIN')

/**
 * 顶栏身份标记（v2.19.8）。**只读后端给的 `adminScope`**，不再自己拼权限码 ——
 * 自己拼会漏掉旧字段兜底的团队管理员（`team_members.role = ROLE_ADMIN`），
 * 表现就是"后端让看、前端藏了入口"。前端只决定显示什么，隐藏徽标不等于没权限。
 */
const isAdminAccount = computed(() => userStore.isManager)
const adminLabel = computed(() => userStore.managerLabel)

const adminNavItems = computed(() =>
  adminNavGroup.items.filter(
    (item) =>
      (!!item.perm && permissionStore.has(item.perm)) ||
      isLegacyAdmin.value ||
      // 管理员 ∪ 团队管理员都能进的页面（后端已按团队授权），菜单别把它藏起来
      ((item as { anyManager?: boolean }).anyManager === true && userStore.isManager)
  )
)

const visibleNavGroups = computed(() => {
  const groups = [...navGroups]
  if (adminNavItems.value.length) {
    groups.push({ ...adminNavGroup, items: adminNavItems.value })
  }
  return groups
})

// 项目内导航：进入某个项目后，左侧只显示这个项目的功能
const projectNavItems = computed(() => {
  const id = currentProjectId.value
  if (!id) return []
  const base = `/projects/${id}`
  return [
    { label: '概览', path: base, icon: 'nav-overview' },
    { label: '看板', path: `${base}/board`, icon: 'nav-board' },
    { label: '迭代', path: `${base}/sprints`, icon: 'nav-sprint' },
    { label: '时间线', path: `${base}/gantt`, icon: 'nav-timeline' },
    { label: '报表', path: `${base}/reports`, icon: 'nav-report' },
    { label: '知识库', path: `${base}/wiki`, icon: 'nav-wiki' },
    { label: '交付分析', path: `${base}/analytics`, icon: 'nav-analysis' },
    { label: '工作流', path: `${base}/workflow`, icon: 'nav-workflow' },
    { label: '故事地图', path: `${base}/storymap`, icon: 'nav-storymap' },
  ]
})

const currentProjectName = computed(() => {
  const id = currentProjectId.value
  const hit = myProjects.value.find((p) => p.id === id)
  return hit?.name || '项目空间'
})

const activeMenu = computed(() => {
  const p = route.path
  if (currentProjectId.value) {
    // 命中最长的项目内路径，例如 /projects/1/sprints/1/burndown → /projects/1/sprints
    const hit = [...projectNavItems.value]
      .sort((a, b) => b.path.length - a.path.length)
      .find((item) => p === item.path || p.startsWith(item.path + '/'))
    return hit?.path || p
  }
  if (p.startsWith('/projects')) return '/projects'
  if (p.startsWith('/teams')) return '/teams'
  return p
})

const showNotifications = ref(false)

async function toggleNotifications() {
  showNotifications.value = !showNotifications.value
  if (showNotifications.value) await fetchNotifications()
}

async function handleNotifClick(n: any) {
  if (!n.isRead) await handleMarkRead(n.id)
  showNotifications.value = false
  const relatedId = n.relatedId
  if (!relatedId) {
    router.push('/')
    return
  }
  // 工作项类通知统一走 /issues/:id 落地页 —— 和邮件里的链接是同一个入口，
  // 免得同一件事在两个地方有两种行为（以前这里只认 ISSUE，审批类通知点了直接回工作台）。
  if (n.relatedType === 'ISSUE') {
    router.push(`/issues/${relatedId}`)
    return
  }
  if (n.relatedType === 'APPROVAL_REQUEST') {
    router.push(`/admin/approvals?id=${relatedId}`)
    return
  }
  router.push('/')
}
const myProjects = ref<ProjectVO[]>([])

const isProjectPage = computed(() => route.path.includes('/projects/'))
const currentProjectId = computed(() => {
  const id = route.params.id
  return id ? Number(id) : null
})

function switchProject(projectId: number) {
  const proj = myProjects.value.find(p => p.id === projectId)
  if (proj) {
    appStore.setCurrentProject(proj.id, proj.name)
    router.push(`/projects/${projectId}/board`)
  }
}

function handleCommand(command: string) {
  if (command === 'profile') router.push('/profile')
  else if (command.startsWith('tour:')) {
    showNotifications.value = false
    const topic = command.slice('tour:'.length) as TourTopic
    // 启动失败的原因由 startTour 自己提示（页面不匹配 / 没有可引导内容），这里不再补一条
    startTour(topic, { force: true })
  }
  else if (command === 'logout') {
    ElMessageBox.confirm('确定退出登录吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    }).then(() => { wsDisconnect(); userStore.logout() })
  }
}

async function fetchMyProjects() {
  try {
    const res = await getMyProjects()
    myProjects.value = res.data || []
  } catch { myProjects.value = [] }
}

function handleClickOutside(e: MouseEvent) {
  const target = e.target as HTMLElement
  if (!target.closest('.mimo-header__bell') && !target.closest('.notification-dropdown') && !target.closest('.el-notification')) {
    showNotifications.value = false
  }
}

function checkTourTrigger() {
  // 交给 useTour 决定：按路由选主题、等锚点渲染、同一会话只自动弹一次
  if (route.query.issue || route.query.create === '1') return
  maybeAutoTour(route.path)
}

onMounted(() => {
  fetchMyProjects()
  document.addEventListener('click', handleClickOutside)
  checkTourTrigger()
  // Connect WebSocket
  wsConnect()
  // 检查审批结果通知
  checkApprovalNotifications()
  // 拉一次当前用户的权限码：左侧「设置」分组按能力显示，不再依赖 users.role
  if (!permissionStore.loaded) permissionStore.fetch()
})

let activeLayout = true
let closeReminder: (() => void) | undefined
onBeforeUnmount(() => {
  activeLayout = false
  closeReminder?.()
  document.removeEventListener('click', handleClickOutside)
})

// 只汇总提醒一次。消息正文仍在通知列表，不改变已读状态。
async function checkApprovalNotifications() {
  await fetchNotifications()
  if (!activeLayout || notifFailed.value) return
  const approvals = notifications.value.filter(n => !n.isRead && n.type?.startsWith('APPROVAL_'))
  if (!approvals.length) return
  const key = 'mimo.approvals.' + (approvals[0].userId ?? userStore.userInfo?.id ?? 'session')
  const signature = approvals.map(n => n.id).join(',')
  if (sessionStorage.getItem(key) === signature) return
  sessionStorage.setItem(key, signature)
  const reminder = ElNotification({
    title: approvals.length === 1 ? approvals[0].title : '有 ' + approvals.length + ' 条未读审批通知',
    message: approvals.length === 1 ? approvals[0].content : '点击查看审批详情',
    type: 'info',
    duration: 5000,
    position: 'bottom-left',
    onClick: () => {
      reminder.close()
      showNotifications.value = true
      fetchNotifications()
    },
  })
  closeReminder = () => reminder.close()
}

watch(() => route.path, () => {
  abortTourOnNavigate()
  checkTourTrigger()
})
</script>

<style scoped lang="scss">
/* ═══════════════════════════════════════
   Header — Frosted Glass
   ═══════════════════════════════════════ */
.mimo-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 28px;
  background: rgba(255, 255, 255, 0.72);
  backdrop-filter: blur(24px) saturate(1.8);
  -webkit-backdrop-filter: blur(24px) saturate(1.8);
  border-bottom: 1px solid rgba(0, 0, 0, 0.06);
  z-index: 100;
  position: sticky;
  top: 0;
  transition: background 0.3s ease;

  :deep(.dark) &,
  .dark & {
    background: rgba(15, 17, 28, 0.78);
    border-bottom-color: rgba(255, 255, 255, 0.06);
  }

  &__left {
    display: flex;
    align-items: center;
    gap: 16px;
    flex: 1;
  }

  &__logo {
    display: flex;
    align-items: center;
    gap: 10px;
    cursor: pointer;
    transition: opacity 0.2s ease;

    &:hover { opacity: 0.8; }
  }

  &__logo-icon {
    width: 32px;
    height: 32px;
    box-shadow: 0 2px 4px rgb(15 23 42 / 10%);
    border-radius: 8px;
  }

  &__logo span {
    font-size: 20px;
    font-weight: 800;
    letter-spacing: -0.8px;
    background: var(--gradient-primary);
    -webkit-background-clip: text;
    -webkit-text-fill-color: transparent;
    background-clip: text;
  }

  &__center {
    flex: 0 0 auto;
  }

  &__right {
    display: flex;
    align-items: center;
    gap: 18px;
    flex: 1;
    justify-content: flex-end;
  }

  &__theme-toggle,
  &__bell {
    cursor: pointer;
    color: var(--text-secondary);
    transition: opacity 0.15s;
    padding: 6px;
    border-radius: 10px;

    &:hover {
      color: var(--text-primary);
      background: var(--bg-hover);
      opacity: 0.85;
    }
    &:active { transform: scale(0.95); }
  }

  &__user {
    display: flex;
    align-items: center;
    gap: 10px;
    cursor: pointer;
    padding: 5px 14px 5px 5px;
    border-radius: 12px;
    transition: background 0.15s;
    font-weight: 600;
    font-size: 14px;
    color: var(--text-primary);

    &:hover { background: var(--bg-hover); }

    /* 管理员头像加一圈金色描边：一眼能看出"这个账号权限不一样" */
    .el-avatar.is-admin {
      box-shadow: 0 0 0 2px var(--bg-card), 0 0 0 3.5px #f59e0b;
    }
  }

  &__username {
    max-width: 120px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.mimo-header__notification-badge {
  flex: none;

  :deep(.el-badge__content.is-fixed) {
    right: 4px;
    top: 3px;
    transform: translate(24%, -45%);
  }
}

/* Command trigger */
.cmd-trigger {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 18px;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  color: var(--text-placeholder);
  font-size: 13px;
  cursor: pointer;
  transition: border-color 0.15s;
  min-width: 220px;

  &:hover { border-color: var(--text-muted); }

  kbd {
    margin-left: auto;
    background: var(--bg-page);
    padding: 2px 8px;
    border-radius: 6px;
    /* 12px 起：导航 label 每页都出现，11px 在本站"小字"体检里计 1 处 */
    font-size: 12px;
    font-weight: 600;
    font-family: var(--font-mono);
    border: 1px solid var(--border-color);
  }
}

/* ═══════════════════════════════════════
   Sidebar — Premium Dark
   ═══════════════════════════════════════ */
.mimo-sidebar {
  background: var(--bg-card);
  border-right: 1px solid var(--border-color);
  transition: width 0.25s ease;
  overflow: hidden;

  &__wrapper {
    display: flex;
    flex-direction: column;
    height: 100%;
  }

  &__menu {
    flex: 1;
    overflow-y: auto;
    overflow-x: hidden;
    padding: 14px 10px;
    border-right: none !important;
    background: transparent !important;

    :deep(.el-menu-item),
    :deep(.el-sub-menu__title) {
      color: var(--text-regular);
      border-radius: 8px;
      margin-bottom: 4px;
      height: 40px;
      line-height: 40px;
      font-weight: 550;
      font-size: 14px;
      letter-spacing: -0.1px;
      transition: background 0.15s;

      .el-icon {
        font-size: 18px;
        transition: transform 0.2s ease;
      }

      /* 自有 SVG 图标：颜色靠 currentColor 继承菜单项，只需接管缩放与间距 */
      .mimo-icon {
        transition: transform 0.2s ease;
      }

      &:hover {
        background: var(--bg-subtle);
        color: var(--text-primary);

        .el-icon { transform: scale(1.1); }
        .mimo-icon { transform: scale(1.1); }
      }
    }

    :deep(.el-menu-item.is-active) {
      background: color-mix(in srgb, var(--color-primary) 12%, transparent) !important;
      color: var(--color-primary) !important;
      font-weight: 700;

      box-shadow: inset 3px 0 var(--color-primary);
      .el-icon { color: inherit; }
    }

    /* 展开态：图标与文字之间留 10px（原来是 el-icon 的 24px 盒 + 5px 外边距）；
       折叠态必须归零，否则图标会被挤得偏离正中 */
    &:not(.el-menu--collapse) :deep(.el-menu-item) .mimo-icon {
      margin-right: 10px;
    }

    /* 折叠态：Element 只把 `.el-icon` 设成 24px 居中（`.el-menu--collapse > .el-menu-item
       [class^=el-icon]`），我们的 .mimo-icon 不在那条选择器里，于是左边 20px 内边距
       把 18px 图标顶到右侧 —— 实测左右留白 20/2，图标几乎贴着右边线。
       折叠时去掉左右内边距并 flex 居中。 */
    &.el-menu--collapse :deep(.el-menu-item) {
      justify-content: center;
      padding-left: 0 !important;
      padding-right: 0 !important;
    }

    :deep(.el-sub-menu .el-menu-item) {
      padding-left: 52px !important;
      height: 40px;
      line-height: 40px;
      font-size: 13px;
    }
  }

  /* 三层导航：分组标题与项目内导航头部 */
  .mimo-nav-label {
    padding: 14px 20px 6px;
    /* 12px 起：分组标题虽然不算正文，但 <12px 在本站体检里统一计"小字" */
    font-size: 12px;
    font-weight: 600;
    letter-spacing: 0.06em;
    color: var(--text-secondary);
    text-transform: uppercase;
  }

  .mimo-nav-back {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 12px 20px 4px;
    font-size: 12px;
    color: var(--text-secondary);
    cursor: pointer;
    transition: color 0.2s ease;

    &:hover { color: var(--text-primary); }
  }

  .mimo-nav-project {
    padding: 2px 20px 10px;
    font-size: 14px;
    font-weight: 700;
    color: var(--text-primary);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  &__toggle {
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 16px;
    color: var(--text-secondary);
    cursor: pointer;
    transition: all 0.25s ease;
    border-top: 1px solid var(--border-color);

    &:hover {
      color: var(--text-secondary);
      background: var(--border-color);
    }
  }
}

/* ═══════════════════════════════════════
   Content
   ═══════════════════════════════════════ */
.mimo-content {
  background: var(--bg-page);
  padding: 28px 32px;
  min-height: calc(100vh - 56px);
}

.compact-profile {
  .mimo-header { padding: 0 12px; }
  .mimo-header__right { gap: 10px; }
  .mimo-header__username, .cmd-trigger span, .cmd-trigger kbd { display: none; }
  .cmd-trigger { min-width: 0; width: auto; padding: 8px; }
  .mimo-content { padding: 16px 12px; }
  .notification-dropdown { right: 8px; width: min(380px, 100vw - 16px); }
}

/* ═══════════════════════════════════════
   Notification Dropdown
   ═══════════════════════════════════════ */
.notification-dropdown {
  position: absolute;
  top: 52px;
  right: 60px;
  width: 380px;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-lg);
  z-index: 200;
  overflow: hidden;
  animation: notif-enter 0.25s ease;

  @keyframes notif-enter {
    from { opacity: 0; transform: translateY(-6px); }
    to { opacity: 1; transform: translateY(0); }
  }

  &__header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    padding: 16px 20px 12px;
    font-weight: 700;
    font-size: 15px;
    border-bottom: 1px solid var(--border-color-light);
    letter-spacing: -0.2px;
  }

  &__list {
    max-height: 360px;
    overflow-y: auto;
  }

  &__empty {
    padding: 28px 16px;
    text-align: center;
    color: var(--text-secondary);
    font-size: 14px;
  }
}

.notif-item {
  display: flex;
  padding: 14px 20px;
  cursor: pointer;
  transition: background 0.2s ease;
  border-bottom: 1px solid var(--border-color-light);
  gap: 12px;

  &:last-child { border-bottom: none; }
  &:hover { background: var(--bg-hover); }

  &--unread {
    background: var(--bg-subtle);
  }

  &__dot {
    width: 7px;
    height: 7px;
    border-radius: 50%;
    background: var(--color-primary);
    margin-top: 7px;
    flex-shrink: 0;
  }

  &__content {
    flex: 1;
    min-width: 0;
  }

  &__title {
    font-size: 13px;
    font-weight: 700;
    color: var(--text-primary);
    letter-spacing: -0.1px;
  }

  &__text {
    font-size: 12px;
    color: var(--text-secondary);
    margin-top: 3px;
    line-height: 1.5;
  }

  &__time {
    font-size: 12px;
    color: var(--text-placeholder);
    margin-top: 5px;
  }
}

/* Project switcher */
.project-switcher {
  :deep(.el-select) {
    .el-input__wrapper {
      border-radius: 10px;
      box-shadow: 0 0 0 1px var(--border-color);
      transition: border-color 0.15s;

      &:hover {
        border-color: var(--text-muted);
      }
    }
  }
}

@media (max-width: 1100px) {
  .mimo-content { padding: 20px 16px; }
  .mimo-header { padding: 0 16px; }
  .mimo-header__right { gap: 10px; }
  .cmd-trigger { min-width: 0; padding: 8px; }
  .cmd-trigger span, .cmd-trigger kbd { display: none; }
}
</style>
