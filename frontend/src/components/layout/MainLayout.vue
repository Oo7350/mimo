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
        <div v-if="showNotifications" class="notification-dropdown" @click.stop @keydown.esc="showNotifications = false">
          <div class="notification-dropdown__header">
            <span>消息中心 <small>{{ unreadCount }} 未读</small></span>
            <button type="button" class="quiet-mode" :aria-pressed="quiet" @click="toggleQuiet">{{ quiet ? '免打扰中' : '免打扰' }}</button>
            <el-button v-if="unreadCount > 0 && section === '动态'" text size="small" :disabled="marking" @click="markEveryNotification">
              全部已读
            </el-button>
          </div>
          <div v-if="quiet" class="quiet-copy">本机已暂停审批弹窗，消息和未读数照常更新。</div>
          <nav class="notif-tabs" aria-label="消息视图">
            <button type="button" v-for="tab in ['动态','待处理','逾期','风险']" :key="tab"
              :aria-pressed="section === tab" @click="section = tab">
              {{ tab }}<span v-if="tab === '风险' && riskCount" class="risk-total">{{ riskCount > 99 ? '99+' : riskCount }}</span>
            </button>
          </nav>
          <DeliveryQueue ref="deliveryQueue" v-show="section === '风险'" :key="'risk-'+userStore.userInfo?.id"
            :visible="section === '风险'" :revision="revision" @count="riskCount = $event" @open="openIssueNotice" />
          <NotificationQueue v-if="section === '逾期' || section === '待处理'" :key="userStore.userInfo?.id"
            :overdue="section === '逾期'" :revision="revision" @open="openIssueNotice" />
          <template v-else-if="section === '动态'">
          <div class="notif-search">
            <el-input v-model="keyword" clearable placeholder="搜索已加载的消息" aria-label="搜索已加载的消息" />
            <el-button :aria-pressed="grouped" :type="grouped ? 'primary' : 'default'" @click="grouped = !grouped">按工作项合并</el-button>
          </div>
          <div class="notif-filters">
            <button v-for="group in groups" :key="group" type="button" :aria-pressed="group === category"
              @click="category = group">{{ group }}</button>
          </div>
          <div class="notif-tools">
            <el-checkbox v-model="unreadOnly" :disabled="marking">只看未读</el-checkbox>
            <el-button v-if="shownUnread.length" link type="primary" :disabled="marking" @click="toggleSelection">
              {{ allSelected ? '取消全选' : '全选未读' }}
            </el-button>
            <el-button size="small" :disabled="!selected.length || marking" @click="handleMarkSelected([...selected])">
              标为已读{{ selected.length ? ' (' + selected.length + ')' : '' }}
            </el-button>
          </div>
          <div v-if="notifLoading" class="notification-dropdown__empty">
            加载中...
          </div>
          <div v-else-if="notifFailed" class="notification-dropdown__empty">
            通知加载失败 <el-button link type="primary" @click="fetchNotifications()">重试</el-button>
          </div>
          <div v-else-if="!notifications.length" class="notification-dropdown__empty">
            <el-empty description="暂无通知" :image-size="60" />
          </div>
          <div v-else class="notification-dropdown__list">
            <template v-for="thread in threads" :key="thread.key">
              <button v-if="thread.items.length > 1" type="button" class="thread-toggle"
                :aria-expanded="expanded.has(thread.key)" @click="toggleThread(thread.key)">
                <strong>工作项 #{{ thread.items[0].relatedId }} · {{ thread.items.length }} 条</strong>
                <span>{{ thread.items.filter(n=>!n.isRead).length }} 未读 · {{ expanded.has(thread.key) ? '收起' : '展开' }}</span>
              </button>
            <div
              v-for="n in (expanded.has(thread.key) ? thread.items : thread.items.slice(0,1))"
              :key="n.id"
              :class="['notif-item', { 'notif-item--unread': !n.isRead }]"
              @click="handleNotifClick(n)"
            >
              <span v-if="!n.isRead" class="notif-select" @click.stop>
                <input type="checkbox" :aria-label="'选择通知 ' + n.title" v-model="selected" :value="n.id" :disabled="marking" />
              </span>
              <div class="notif-item__content" role="button" tabindex="0"
                @keydown.enter.prevent="handleNotifClick(n)" @keydown.space.prevent="handleNotifClick(n)">
                <div class="notif-item__title">{{ n.title }}</div>
                <div class="notif-item__text">{{ n.content }}</div>
                <div class="notif-item__time">{{ notificationGroup(n) }} · {{ formatRelativeTime(n.createdAt) }}
                  <b>{{ noticeAction(n) }} →</b></div>
              </div>
              <div v-if="!n.isRead || isRiskReminder(n)" class="notif-actions">
                <el-button v-if="isRiskReminder(n)" link type="primary" size="small" @click.stop="showReminder(n.id)">查看跟进</el-button>
                <el-button v-if="!n.isRead" link size="small" :disabled="marking" @click.stop="handleMarkRead(n.id)">标已读</el-button>
              </div>
            </div>
            </template>
            <div v-if="!visibleNotifications.length" class="notification-dropdown__empty">已加载的通知中没有匹配项</div>
            <el-button v-if="notifications.length >= notificationLimit && notificationLimit < 200" class="notif-more"
              text type="primary" :disabled="marking" @click="loadMore">加载更多通知</el-button>
          </div>
          </template>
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
import DeliveryQueue from './DeliveryQueue.vue'
import NotificationQueue from './NotificationQueue.vue'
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
const { unreadCount, notifications, revision, loading: notifLoading, failed: notifFailed, fetchNotifications, handleMarkRead,
  handleMarkAllRead, marking, handleMarkSelected, limit: notificationLimit, loadMore } = useNotifications()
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
      { label: '总知识库', path: '/knowledge', icon: 'nav-wiki' },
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

const riskCount = ref(0)
const section = ref('动态')
const deliveryQueue = ref<InstanceType<typeof DeliveryQueue>>()
function isRiskReminder(n: { type: string }) {
  return n.type === 'DELIVERY_TASK' || n.type === 'TASK_REVIEW_NUDGE'
}
function showReminder(id: number) {
  section.value = '风险'
  deliveryQueue.value?.showReminder(id)
}
const keyword = ref('')
const grouped = ref(false)
const expanded = ref(new Set<string>())
const quiet = ref(false)
const quietKey = computed(() => 'mimo.notifications.quiet.' + userStore.userInfo?.id)
function readQuiet() {
  quiet.value = localStorage.getItem(quietKey.value) === '1'
  if (quiet.value) closeReminder?.()
}
function toggleQuiet() {
  localStorage.setItem(quietKey.value, quiet.value ? '0' : '1')
  readQuiet()
}
function toggleThread(key: string) {
  if (expanded.value.has(key)) expanded.value.delete(key)
  else expanded.value.add(key)
}
const groups = ['全部', '任务', '指派', '审批', '验收', '评论', '提及', '其他']
const category = ref('全部')
const unreadOnly = ref(false)
const selected = ref<number[]>([])
function notificationGroup(n: any) {
  if (n.relatedType === 'ISSUE' && (n.type === 'COMMENT' || (n.type === 'STATUS_CHANGED' && n.title === '新评论'))) return '评论'
  if (n.type === 'MENTION') return '提及'
  if (n.type?.startsWith('TASK_REVIEW_')) return '验收'
  if (n.relatedType === 'APPROVAL_REQUEST' || n.type?.startsWith('APPROVAL_') || n.type?.startsWith('ISSUE_CHANGE_')) return '审批'
  return n.relatedType === 'ISSUE' ? '任务' : '其他'
}
function noticeAction(n: any) {
  const group = notificationGroup(n)
  if (group === '评论' || group === '提及') return '看评论'
  if (group === '审批') return '看审批'
  if (group === '验收') return '看验收'
  return n.relatedType === 'ISSUE' ? '打开任务' : '查看'
}
const visibleNotifications = computed(() => notifications.value.filter(n =>
  [n.title,n.content,n.relatedId].some(v => String(v ?? '').toLowerCase().includes(keyword.value.trim().toLowerCase())) &&
  (!unreadOnly.value || !n.isRead) && (category.value === '全部' || (category.value === '指派' && n.type === 'ASSIGNED') || category.value === notificationGroup(n))))
const threads = computed(() => {
  const index = new Map<string, any[]>()
  for (const item of visibleNotifications.value) {
    const key = grouped.value && item.relatedType === 'ISSUE' && item.relatedId ? 'issue-'+item.relatedId : 'n-'+item.id
    if (!index.has(key)) index.set(key, [])
    index.get(key)!.push(item)
  }
  return Array.from(index, ([key,items]) => ({key,items}))
})
const shownUnread = computed<number[]>(() => visibleNotifications.value.filter(n => !n.isRead).map(n => n.id))
const allSelected = computed(() => shownUnread.value.length > 0 && shownUnread.value.every(id => selected.value.includes(id)))
function toggleSelection() {
  selected.value = allSelected.value ? [] : [...shownUnread.value]
}
watch(shownUnread, ids => { selected.value = selected.value.filter(id => ids.includes(id)) })
watch(showNotifications, open => {
  if (!open) { selected.value = []; riskCount.value = 0 }
})
watch(() => userStore.userInfo?.id, () => {
  showNotifications.value = false
  section.value = '动态'
  keyword.value = ''
  grouped.value = false
  expanded.value.clear()
  readQuiet()
  category.value = '全部'
  unreadOnly.value = false
})
async function markEveryNotification() {
  const account = userStore.userInfo?.id
  try {
    await ElMessageBox.confirm('包括未加载和已筛除的通知，全部标为已读？', '全部已读', {
      confirmButtonText: '全部已读', cancelButtonText: '取消',
    })
  } catch { return }
  if (userStore.userInfo?.id === account) await handleMarkAllRead()
}

async function toggleNotifications() {
  showNotifications.value = !showNotifications.value
  if (showNotifications.value) {
    closeReminder?.()
    await fetchNotifications()
  }
}

function openIssueNotice(id: number, tab?: string) {
  showNotifications.value = false
  return router.push({ path: `/issues/${id}`, query: { tab } })
}

async function handleNotifClick(n: any) {
  if (marking.value) return
  const id = n.relatedId
  const account = userStore.userInfo?.id
  if (!n.isRead) await handleMarkRead(n.id)
  if (account !== userStore.userInfo?.id) return
  showNotifications.value = false
  if (id && n.relatedType === 'WIKI') {
    const {default:request}=await import('@/api/request')
    const project=(await request.get('/wiki/pages/'+id+'/project')).data
    return router.push('/projects/'+project+'/wiki?page='+id)
  }
  if (id && n.relatedType === 'ISSUE') {
    const group = notificationGroup(n)
    const tab = group === '审批' ? 'governance' : group === '验收' ? 'reviews' : (group === '提及' || group === '评论') ? 'comments' : undefined
    return openIssueNotice(id, tab)
  }
  if (id && n.relatedType === 'APPROVAL_REQUEST') return router.push(`/admin/approvals?id=${id}`)
  if (id && n.relatedType === 'PROJECT') return router.push(`/projects/${id}`)
  if (id && n.relatedType === 'TEAM') return router.push(`/teams/${id}`)
  await ElMessageBox.alert(n.content || n.title, n.title, { confirmButtonText: '关闭' }).catch(() => {})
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
  readQuiet()
  window.addEventListener('storage', readQuiet)
  checkApprovalNotifications()
  // 拉一次当前用户的权限码：左侧「设置」分组按能力显示，不再依赖 users.role
  if (!permissionStore.loaded) permissionStore.fetch()
})

let activeLayout = true
let closeReminder: (() => void) | undefined
onBeforeUnmount(() => {
  window.removeEventListener('storage', readQuiet)
  activeLayout = false
  closeReminder?.()
  document.removeEventListener('click', handleClickOutside)
})

// 只汇总提醒一次。消息正文仍在通知列表，不改变已读状态。
async function checkApprovalNotifications() {
  await fetchNotifications()
  if (!activeLayout || quiet.value || notifFailed.value || showNotifications.value) return
  const approvals = notifications.value.filter(n => !n.isRead && notificationGroup(n) === '审批')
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
      section.value = '动态'
      keyword.value = ''
      category.value = '审批'
      unreadOnly.value = true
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
  z-index: 1999;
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
  width: min(468px, calc(100vw - 16px));
  display: flex;
  flex-direction: column;
  max-height: calc(100dvh - 78px);
  @media (max-width: 680px) { position: fixed; right: 8px; top: 62px; }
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
    max-height: 430px;
    overflow-y: auto;
  }

  &__empty {
    padding: 28px 16px;
    text-align: center;
    color: var(--text-secondary);
    font-size: 14px;
  }
}

.notification-dropdown__header { gap:8px; flex-wrap:wrap; }
.notification-dropdown__header small { margin-left:6px; color:var(--text-secondary); font-weight:400; }
.quiet-mode,.notif-tabs button,.thread-toggle { cursor:pointer; border:0; background:none; color:var(--text-secondary); font:inherit; font-size:13px; }
.quiet-mode { margin-left:auto; padding:6px; white-space:nowrap; }
.quiet-mode[aria-pressed=true],.notif-item__time b { color:var(--color-primary); }
.quiet-copy { background:var(--bg-subtle); padding:8px 16px; color:var(--text-secondary); font-size:12px; }
.notif-tabs,.notif-search,.thread-toggle { display:flex; align-items:center; gap:8px; padding:0 14px; }
.notif-tabs { border-bottom:1px solid var(--border-color); }
.notif-tabs button { flex:1; padding:12px 0; white-space:nowrap; border-bottom:2px solid transparent; font-weight:600; }
.risk-total { display:inline-block; margin-left:4px; padding:1px 5px; border-radius:8px; color:var(--el-color-warning-dark-2); background:var(--el-color-warning-light-9); font-size:11px }
.notif-tabs button[aria-pressed=true] { color:var(--color-primary); border-color:currentColor; }
.notif-search { padding-top:12px; }
.thread-toggle { width:100%; justify-content:space-between; padding:11px 16px; background:var(--bg-page); }
.notif-item__time b { margin-left:8px; }
.notif-filters, .notif-tools {
  display:flex; align-items:center; flex-wrap:wrap; gap:8px; padding:8px 14px;
}
.notif-filters button {
  border:0; background:transparent; color:var(--text-secondary); font:inherit;
  font-size:13px; padding:6px 7px; border-radius:8px; cursor:pointer;
  @media (max-width:420px) { padding:6px 4px; }
  &[aria-pressed="true"] { background:var(--color-primary); color:var(--bg-card); }
}
.notif-tools { padding-top:0; border-bottom:1px solid var(--border-color); }
.notif-tools .el-checkbox { margin-right:auto; }
.notif-tools .el-button { margin:0; }
.notif-select input { width:16px; height:16px; accent-color:var(--color-primary); cursor:pointer; }
.notif-more { width:100%; }
.notif-actions { display:flex; flex-direction:column; justify-content:center; gap:8px; }
.notif-actions .el-button { min-height:28px; margin:0; }
.notif-item {
  overflow-wrap:anywhere;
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
