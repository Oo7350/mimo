<template>
  <div class="team-detail-page">
      <!-- 团队详情 Hero -->
      <div class="td-hero">
        <div class="td-hero__bg" :style="{ background: avatarGradient(team?.name || 'T', 'team') }">
          <div class="td-hero__overlay" />
        </div>
        <div class="td-hero__body">
          <el-button class="td-hero__back" @click="$router.push('/teams')" text round>
            <el-icon><ArrowLeft /></el-icon> 返回
          </el-button>
          <div class="td-hero__avatar" :style="{ background: avatarGradient(team?.name || 'T', 'team') }">
            {{ (team?.name || '?').charAt(0).toUpperCase() }}
          </div>
        <div class="td-hero__info">
          <h1 class="td-hero__name">{{ team?.name || (teamFailed ? '团队不可用' : '加载中...') }}</h1>
          <p class="td-hero__desc">{{ team?.description || '暂无描述' }}</p>
        </div>
        <div class="td-hero__actions">

          <el-badge :value="unreadCount" :hidden="unreadCount === 0" :max="99" class="td-hero__badge">
            <el-button type="primary" round @click="scrollToChat">
              <el-icon><ChatDotRound /></el-icon> 群聊
            </el-button>
          </el-badge>
          <el-badge :value="pendingApprovals.length" :hidden="pendingApprovals.length === 0" :max="99" class="td-hero__badge">
            <el-button 
              v-if="isTeamAdmin" 
              type="warning" 
              round 
              @click="showApprovalDialog = true"
            >
              <el-icon><Bell /></el-icon> 审批
            </el-button>
          </el-badge>
          <el-button type="success" plain round @click="showInviteDialog = true">
            <el-icon><Plus /></el-icon> 邀请成员
          </el-button>
          <el-button 
            v-if="myTeamRole && !isTeamOwner"
            type="warning" 
            plain 
            round 
            @click="handleLeaveTeam"
          >
            退出团队
          </el-button>
        </div>
      </div>
    </div>

    <el-alert v-if="teamFailed" type="error" :closable="false">
      团队加载失败 <el-button type="primary" link @click="openTeam">重试</el-button>
    </el-alert>
    <nav v-if="team" class="team-jumps" aria-label="团队快捷入口">
      <button @click="memberSection?.scrollIntoView({ block: 'nearest' })">团队成员 <b>{{ members.length }}</b></button>
      <button @click="projectSection?.scrollIntoView({ block: 'start' })">关联项目 <b>{{ projects.length }}</b></button>
      <el-button link type="primary" @click="showCreateProject = true"><el-icon><Plus /></el-icon>创建项目</el-button>
    </nav>
    <!-- 主内容区：左栏信息 + 右栏聊天 -->
    <div class="td-grid">
      <!-- 左侧：成员 & 项目 -->
      <div class="td-left">
        <!-- 成员列表 -->
        <div class="td-section" ref="memberSection">
          <div class="td-section__header">
            <div class="td-section__icon td-section__icon--member">
              <el-icon><UserFilled /></el-icon>
            </div>
            <h2>团队成员</h2>
            <span class="td-section__count">{{ members.length }}</span>
          </div>
          <div class="member-tools">
            <el-input v-model="memberQuery" clearable placeholder="搜索成员姓名或邮箱" aria-label="搜索团队成员" />
            <el-select v-model="memberScope" aria-label="按身份筛选">
              <el-option value="all" label="全部成员" />
              <el-option value="admins" label="群主和管理员" />
              <el-option value="online" label="当前在线" />
            </el-select>
          </div>
          <div class="td-member-list">
            <div v-for="m in visibleMembers" :key="m.userId" class="td-member">
              <div class="td-member__avatar" :style="{ background: avatarGradient(m.username, 'user') }">
                {{ m.username.charAt(0).toUpperCase() }}
                <span
                  v-if="onlineUserIds.has(m.userId)"
                  class="td-member__online-dot"
                  title="当前在线"
                />
              </div>
              <div class="td-member__info">
                <span class="td-member__name">{{ m.username }}</span>
                <span class="td-member__email">{{ m.email }}</span>
              </div>
              <el-tag
                :type="team?.ownerId === m.userId ? 'warning' : (m.role === 'ROLE_ADMIN' ? 'danger' : 'primary')"
                size="small"
                round
                effect="plain"
              >
                {{ team?.ownerId === m.userId ? '群主' : (m.role === 'ROLE_ADMIN' ? '管理员' : '成员') }}
              </el-tag>
              <el-dropdown v-if="(canManageOwner || (isTeamAdmin && m.role !== 'ROLE_ADMIN')) && m.userId !== userStore.userInfo?.id && m.userId !== team?.ownerId"
                trigger="click" @command="(action: string) => manageMember(m, action)">
                <el-button size="small" :disabled="memberBusy" :aria-label="'管理 ' + m.username">管理</el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item v-if="canManageOwner" command="transfer">转让群主</el-dropdown-item>
                    <el-dropdown-item v-if="canManageOwner" command="admin">{{ m.role === 'ROLE_ADMIN' ? '取消管理员' : '设为管理员' }}</el-dropdown-item>
                    <el-dropdown-item v-if="isTeamAdmin && m.role !== 'ROLE_ADMIN'" command="remove" :divided="!!canManageOwner">移除</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
            <div v-if="!members.length && team" class="td-member-empty">暂无成员，邀请你的队友加入吧</div>
            <div v-else-if="team && !visibleMembers.length" class="td-member-empty">
              没有符合条件的成员 <el-button link type="primary" @click="memberQuery = ''; memberScope = 'all'">清空筛选</el-button>
            </div>
          </div>
        </div>

        <!-- 项目列表 -->
        <div class="td-section" ref="projectSection">
          <div class="td-section__header">
            <div class="td-section__icon td-section__icon--project">
              <el-icon><Folder /></el-icon>
            </div>
            <h2>关联项目</h2>
            <span class="td-section__count">{{ projects.length }}</span>
          </div>
          <div v-if="projects.length" class="td-project-grid">
            <div
              v-for="p in projects"
              :key="p.id"
              class="td-project-card"
            >
              <router-link class="td-project-card__main" :to="`/projects/${p.id}/board`">
                <div class="td-project-card__key">{{ p.key }}</div>
                <div class="td-project-card__name">{{ p.name }}</div>
                <el-icon class="td-project-card__arrow"><ArrowRight /></el-icon>
              </router-link>
              <el-button
                class="td-project-card__del"
                :aria-label="(needsApproval ? '申请删除项目 ' : '删除项目 ') + p.name"
                :disabled="deletingId !== null"
                type="danger"
                size="small"
                text
                :icon="Delete"
                @click.stop="handleDeleteProject(p)"
              >{{ needsApproval ? '申请删除' : '删除' }}</el-button>
            </div>
          </div>
          <div v-else class="td-project-empty">
            <p>团队还没有项目</p>
            <el-button size="small" type="success" round @click="showCreateProject = true">创建第一个项目</el-button>
          </div>
        </div>
      </div>

      <!-- 右侧：群聊面板 -->
      <div ref="chatPanelRef" class="td-chat-panel">
        <div class="td-chat-header">
          <div class="td-chat-header__icon">
            <el-icon><ChatDotRound /></el-icon>
          </div>
          <div>
            <h3>团队群聊</h3>
            <!-- 在线数只在"跨实例共享"时才敢写成全站口径；否则注明只算本实例（KNOWN-002） -->
            <span class="td-chat-header__online">
              {{ onlineCount }} 人在线<template v-if="!presenceShared">（仅本实例）</template>
              · {{ members.length }} 位成员
            </span>
            <el-tooltip v-if="!presenceShared" :content="presenceNote" placement="bottom">
              <el-icon class="td-chat-header__hint"><QuestionFilled /></el-icon>
            </el-tooltip>
          </div>
        </div>

        <!-- 消息列表 -->
        <div ref="chatMsgListRef" class="td-chat-messages" @scroll="onChatScroll">
          <div v-if="messages.length === 0 && !loadingChat" class="td-chat-empty">
            <el-icon :size="36" color="#10b981"><ChatDotRound /></el-icon>
            <p>暂无消息</p>
            <span>发送第一条消息吧~</span>
          </div>
          <template v-for="(msg, idx) in messages" :key="msg.id">
            <!-- 时间分隔 -->
            <div v-if="shouldShowDateDivider(idx)" class="td-chat-divider">
              {{ formatDate(msg.createdAt) }}
            </div>
            <!-- 消息气泡 -->
            <div class="td-msg" :class="{ 'td-msg--mine': msg.isMine, 'td-msg--recalled': msg.recalled }">
              <div
                class="td-msg__avatar"
                :style="{ background: msg.isMine ? undefined : avatarGradient(msg.senderName, 'user') }"
              >
                {{ msg.senderName.charAt(0).toUpperCase() }}
              </div>
              <div class="td-msg__body">
                <span class="td-msg__sender">{{ msg.senderName }}</span>
                <!-- 已撤回消息 -->
                <div v-if="msg.recalled" class="td-msg__bubble td-msg__bubble--recalled">
                  [消息已撤回]
                </div>
                <!-- 正常消息 + 撤回按钮 -->
                <template v-else>
                  <div class="td-msg__bubble td-msg__content-wrap">
                    <span v-html="renderMention(msg.content)"></span>
                    <el-button
                      v-if="msg.isMine && canRecall(msg.createdAt)"
                      class="td-msg__recall-btn"
                      type="info"
                      size="small"
                      text
                      @click.stop="handleRecall(msg)"
                    >撤回</el-button>
                  </div>
                </template>
                <span class="td-msg__time">{{ formatTime(msg.createdAt) }}</span>
              </div>
            </div>
          </template>
          <div v-if="loadingChat" class="td-chat-loading">
            <el-icon class="is-loading"><Loading /></el-icon>
          </div>
        </div>

        <!-- 输入框 -->
        <div class="td-chat-input-wrap">
          <el-popover trigger="click" placement="top-start" :width="320" :show-after="0">
            <template #reference>
              <el-button class="td-chat-emoji-btn" circle size="small" text>
                <span style="font-size: 18px">😊</span>
              </el-button>
            </template>
            <div class="emoji-picker">
              <div v-for="group in emojiGroups" :key="group.label" class="emoji-group">
                <div class="emoji-group__label">{{ group.label }}</div>
                <div class="emoji-grid">
                  <span
                    v-for="e in group.items"
                    :key="e"
                    class="emoji-item"
                    @click="insertEmoji(e)"
                  >{{ e }}</span>
                </div>
              </div>
            </div>
          </el-popover>
          <div class="td-chat-input-main">
            <el-input
              ref="chatInputRef"
              v-model="chatInput"
              type="textarea"
              :autosize="{ minRows: 1, maxRows: 4 }"
              placeholder="输入消息... Enter 发送"
              resize="none"
              @input="onChatInput"
              @keydown.enter.exact.prevent="sendChatMessage"
            />
            <!-- @提及成员下拉 -->
            <div v-if="mentionList.length > 0" class="td-mention-dropdown">
              <div
                v-for="(m, i) in mentionList"
                :key="m.userId"
                class="td-mention-item"
                :class="{ 'td-mention-item--active': i === mentionActiveIndex }"
                @click="selectMention(m)"
              >
                <div class="td-mention-item__avatar" :style="{ background: avatarGradient(m.username, 'user') }">
                  {{ m.username.charAt(0).toUpperCase() }}
                </div>
                <span>{{ m.username }}</span>
              </div>
            </div>
          </div>
          <el-button
            type="primary"
            circle
            :disabled="!chatInput.trim()"
            :loading="sendingChat"
            @click="sendChatMessage"
          >
            <el-icon><Promotion /></el-icon>
          </el-button>
        </div>
      </div>
    </div>

    <!-- 邀请成员 Dialog -->
    <el-dialog v-model="showInviteDialog" title="邀请成员" width="min(420px, 94vw)" @closed="resetInvite" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="搜索用户">
          <el-select
            v-model="inviteUserId"
            filterable
            remote
            clearable
            no-match-text="未找到用户"
            no-data-text="没有匹配的用户"
            placeholder="输入用户名或邮箱搜索..."
            :remote-method="searchUserOptions"
            :loading="searchingUsers"
            style="width: 100%"
          >
            <el-option
              v-for="u in userSearchResults"
              :key="u.id"
              :disabled="memberIds.has(u.id)"
              :label="`${u.username} (${u.email})`"
              :value="u.id"
            >
              <div style="display: flex; align-items: center; gap: 8px">
                <div class="td-search-avatar" :style="{ background: avatarGradient(u.username, 'user') }">
                  {{ u.username.charAt(0).toUpperCase() }}
                </div>
                <span>{{ u.username }}</span>
                <el-tag v-if="memberIds.has(u.id)" size="small" type="info">已加入</el-tag>
                <span style="color: var(--text-secondary); font-size: 12px">{{ u.email }}</span>
              </div>
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="inviteRole" style="width: 100%">
            <el-option label="成员" value="ROLE_MEMBER" />
            <el-option label="管理员" value="ROLE_ADMIN" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showInviteDialog = false">取消</el-button>
        <el-button type="primary" :loading="inviting" :disabled="!inviteUserId || memberIds.has(inviteUserId)" @click="handleInvite">邀请</el-button>
      </template>
    </el-dialog>

    <!-- 创建项目 Dialog -->
    <el-dialog v-model="showCreateProject" class="project-creator" title="创建项目" width="min(560px, 94vw)"
      :close-on-click-modal="false" :show-close="!savingProject" :close-on-press-escape="!savingProject">
      <div class="project-owner">
        <strong>{{ team?.name }}</strong>
        <span>{{ needsApproval ? '提交后由管理员审批' : '创建后团队成员即可参与' }}</span>
      </div>
      <el-form :model="projectForm" label-position="top" :disabled="savingProject" @submit.prevent>
        <div class="project-fields">
          <el-form-item label="项目名称" required>
            <el-input v-model="projectForm.name" @input="suggestKey" placeholder="如: Mimo敏捷管理" />
          </el-form-item>
          <el-form-item label="项目 Key" required>
            <el-input v-model="projectForm.key" @input="keyEdited = true" placeholder="如: MIMO" />
          </el-form-item>
        </div>
        <div class="project-preview">
          <span>工作项编号示例 <b>{{ projectForm.key.trim().toUpperCase() || 'MIMO' }}-1</b></span>
          <el-button v-if="keyEdited && /[a-z0-9]/i.test(projectForm.name)" link type="primary"
            @click="keyEdited = false; suggestKey(projectForm.name)">恢复自动生成</el-button>
        </div>
        <fieldset class="templates">
          <legend>项目模板</legend>
          <label v-for="option in templates" :key="option.key">
            <input type="radio" v-model="projectForm.template" :value="option.key" :disabled="savingProject" />
            <b>{{ option.name }}</b>
            <span>{{ option.hint }}</span>
          </label>
        </fieldset>
      </el-form>
      <template #footer>
        <el-button :disabled="savingProject" @click="showCreateProject = false">取消</el-button>
        <el-button v-if="!needsApproval" :disabled="savingProject || !team" @click="handleCreateProject(true)">创建并建卡</el-button>
        <el-button type="primary" :loading="savingProject" :disabled="!team" @click="handleCreateProject()">{{ needsApproval ? '提交申请' : '创建' }}</el-button>
      </template>
    </el-dialog>

    <!-- 审批请求 Dialog (仅管理员可见) -->
    <el-dialog v-model="showApprovalDialog" title="待审批请求" width="min(600px, 94vw)" @open="fetchPendingApprovals">
        <el-alert v-for="r in failures" :key="r.id" type="error" :closable="false" show-icon>
          <template #title>申请 #{{ r.id }} 已通过，但执行失败</template>
          {{ approvalImpact(r) }}
          <el-button link type="primary" :disabled="actingId !== null" @click="handleDecision(r,true,true)">重新执行</el-button>
        </el-alert>
      <el-skeleton v-if="approvalBusy" :rows="3" animated />
      <div v-else-if="approvalFailed" role="alert">待审批请求加载失败 <el-button link type="primary" @click="fetchPendingApprovals">重试</el-button></div>
      <div v-else-if="pendingApprovals.length === 0" style="text-align: center; padding: 40px; color: var(--text-secondary)">
        暂无待审批请求
      </div>
      <div v-else class="approval-list">
        <div v-for="item in pendingApprovals" :key="item.id" class="approval-item">
          <div class="approval-item__header">
            <el-tag :type="getApprovalTypeColor(item.targetType)" size="small">{{ getApprovalTypeName(item.targetType) }}</el-tag>
            <span class="approval-item__title">{{ item.title }}</span>
            <span class="approval-item__time">{{ formatTime(item.createdAt) }}</span>
          </div>
          <div class="approval-item__body">
            <span>申请人：{{ item.requesterUsername || '未知' }}</span>
            <span v-if="item.description" class="approval-item__desc">{{ item.description }}</span>
          </div>
          <p :class="{ 'danger-impact':item.targetType === 'PROJECT_DELETE' }">{{ approvalImpact(item) }}</p>
          <div class="approval-item__actions">
            <el-button size="small" :type="item.targetType === 'PROJECT_DELETE' ? 'danger' : 'primary'" :disabled="actingId !== null" @click="handleDecision(item,true)">{{ item.targetType === 'ISSUE_CLAIM' ? '同意认领' : item.targetType === 'PROJECT_DELETE' ? '审核删除' : '通过' }}</el-button>
            <el-button size="small" plain :disabled="actingId !== null" @click="handleDecision(item,false)">拒绝</el-button>
          </div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { wasReported } from '@/api/request'

import { ref, reactive, computed, watch, nextTick, onMounted, onUnmounted } from "vue"
import { useRoute, useRouter } from "vue-router"
import { getTeamById, getMembers, getTeamPresence, inviteMember, removeMember, getTeamRole, leaveTeam, transferOwner, setMemberAdmin, unsetMemberAdmin } from "@/api/team"
import { getProjectsByTeam, createProject, deleteProject } from "@/api/project"
import { searchUsers } from "@/api/user"
import { sendChatMessage as apiSendChat, getChatHistory, recallMessage } from "@/api/chat"
import { approvalImpact, useApprovalDecision } from "@/composables/useApprovalDecision"
import { createApproval, getPendingApprovals } from "@/api/approval"
import { useWebSocket } from "@/composables/useWebSocket"
import { useUserStore } from "@/store/user"
import { ElMessage, ElMessageBox } from "element-plus"
import {
  Plus, ArrowLeft, UserFilled, Folder, ArrowRight,
  ChatDotRound, Promotion, Loading, Delete, Bell,
  QuestionFilled,
} from "@element-plus/icons-vue"
import { avatarGradient } from "@/utils/color"

const route = useRoute()
const router = useRouter()
const teamId = Number(route.params.id)

// ========== 基础数据 ==========
const team = ref<any>(null)
const members = ref<any[]>([])
const memberSection = ref<HTMLElement>()
const projectSection = ref<HTMLElement>()
const teamFailed = ref(false)
const memberBusy = ref(false)
const memberQuery = ref('')
const memberScope = ref('all')
watch(() => route.query.member, name => {
  if (typeof name !== 'string') return
  memberQuery.value = name
  memberScope.value = 'all'
  nextTick(() => memberSection.value?.scrollIntoView({block:'nearest'}))
}, { immediate:true })
const visibleMembers = computed(() => {
  const term = memberQuery.value.trim().toLowerCase()
  return members.value.filter(m => {
    if (memberScope.value === 'online' && !onlineUserIds.value.has(m.userId)) return false
    if (memberScope.value === 'admins' && team.value?.ownerId !== m.userId && m.role !== 'ROLE_ADMIN') return false
    return !term || [m.username, m.email].some(text => text?.toLowerCase().includes(term))
  })
})
const projects = ref<any[]>([])
const memberIds = computed(() => new Set(members.value.map(m => m.userId)))
const inviting = ref(false)
let searchSequence = 0
function resetInvite() {
  searchSequence++
  searchingUsers.value = false
  userSearchResults.value = []
  inviteUserId.value = null
  inviteRole.value = "ROLE_MEMBER"
}

const showInviteDialog = ref(false)
const inviteUserId = ref<number | null>(null)
const inviteRole = ref("ROLE_MEMBER")
const showCreateProject = ref(false)
const templates = [
  { key: 'SCRUM', name: 'Scrum · 迭代', hint: '按周期规划任务，用故事点和燃尽图跟踪进度。' },
  { key: 'KANBAN', name: 'Kanban · 看板', hint: '按状态推进任务，适合持续交付和日常运维。' },
]
const projectForm = reactive({ name: "", key: "", template: "SCRUM" })
const userSearchResults = ref<any[]>([])
const searchingUsers = ref(false)

// ========== 权限控制 ==========
const myTeamRole = ref<string | null>(null)
const isTeamAdmin = computed(() => {
  // 系统管理员
  if (userStore.userInfo?.role === 'ROLE_ADMIN') return true
  // 团队管理员
  return myTeamRole.value === 'ROLE_ADMIN'
})

// 系统管理员可代办交接，退出团队仍按实际群主身份判断。
const canManageOwner = computed(() => team.value?.canManageOwner === true)
const isTeamOwner = computed(() => {
  return team.value && team.value.ownerId === userStore.userInfo?.id
})

// ========== 审批请求 ==========
const pendingApprovals = ref<any[]>([])
const showApprovalDialog = ref(false)

const approvalBusy = ref(false)
const approvalFailed = ref(false)
const { actingId, failures, handleDecision } = useApprovalDecision(async () => {
  await fetchPendingApprovals()
  await fetchData()
})

async function fetchPendingApprovals() {
  if (!isTeamAdmin.value || approvalBusy.value) return
  approvalBusy.value = true
  approvalFailed.value = false
  try {
    const res = await getPendingApprovals(teamId)
    pendingApprovals.value = res.data || []
  } catch {
    pendingApprovals.value = []
    approvalFailed.value = true
  } finally {
    approvalBusy.value = false
  }
}

// 创建审批请求（非管理员操作项目时调用）
async function requestApproval(targetType: string, title: string, dataJson: any) {
  try {
    await createApproval({
      teamId,
      targetType,
      title,
      description: `用户 ${userStore.username} 申请${title}`,
      dataJson: JSON.stringify(dataJson),
    })
    ElMessage.success('审批请求已提交，等待管理员审核')
    return true
  } catch (error) {
    if (!wasReported(error)) ElMessage.error('申请提交失败，请重试')
    return false
  }
}

// 审批类型名称映射
function getApprovalTypeName(type: string): string {
  const map: Record<string, string> = {
    'ISSUE_CLAIM': '认领任务',
    'PROJECT_CREATE': '创建项目',
    'PROJECT_UPDATE': '修改项目',
    'PROJECT_DELETE': '删除项目',
    'PROJECT_MEMBER_ADD': '添加成员',
  }
  return map[type] || type
}

// 审批类型颜色映射
type TagType = 'primary' | 'success' | 'warning' | 'danger' | 'info'
function getApprovalTypeColor(type: string): TagType {
  const map: Record<string, TagType> = {
    'PROJECT_CREATE': 'success',
    'PROJECT_UPDATE': 'warning',
    'PROJECT_DELETE': 'danger',
    'PROJECT_MEMBER_ADD': 'primary',
  }
  return map[type] || 'info'
}

// ========== 团队管理（群主专属功能） ==========

// 退出团队
async function handleLeaveTeam() {
  try {
    await ElMessageBox.confirm('确定要退出该团队吗？退出后需要重新邀请才能加入。', '退出团队', {
      confirmButtonText: '确定退出',
      cancelButtonText: '取消',
      type: 'warning',
    })
    await leaveTeam(teamId)
    ElMessage.success('已退出团队')
    // 跳转到团队列表
    router.push('/teams')
  } catch (e: any) {
    if (e !== 'cancel' && e !== 'close' && !wasReported(e)) throw e
  }
}

// 转让群主
async function manageMember(member: any, action: string) {
  if (memberBusy.value || member.userId === userStore.userInfo?.id || member.userId === team.value?.ownerId) return
  const expectedOwnerId = team.value?.ownerId
  const remove = action === 'remove'
  if (remove ? (!isTeamAdmin.value || member.role === 'ROLE_ADMIN') : !canManageOwner.value) return
  const isAdmin = member.role === 'ROLE_ADMIN'
  const title = remove ? '移除成员' : action === 'transfer' ? '转让群主' : isAdmin ? '取消管理员' : '设为管理员'
  memberBusy.value = true
  try {
    const note = action === 'transfer'
      ? `团队「${team.value.name}」的现任群主是「${team.value.ownerName}」。交接后原群主保留原团队角色，接手人可设置管理员、转让群主或解散团队。`
      : ''
    await ElMessageBox.confirm(`确认对「${member.username}」执行「${title}」？${note}`, title, {
      confirmButtonText: action === 'transfer' ? '确定转让' : '确认', cancelButtonText: '取消', type: 'warning',
    })
    if (remove) await removeMember(teamId, member.userId)
    else if (action === 'transfer') await transferOwner(teamId, member.userId, expectedOwnerId)
    else if (action === 'admin') await (isAdmin ? unsetMemberAdmin : setMemberAdmin)(teamId, member.userId)
    else return
    ElMessage.success(`${title}成功`)
    await fetchData()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    if (!wasReported(error)) ElMessage.error('操作失败，请刷新后重试')
    if (action === 'transfer') void refreshTeamAccess()
  } finally {
    memberBusy.value = false
  }
}

// ========== 聊天 ==========
interface ChatMsg {
  id: number; teamId: number; senderId: number;
  senderName: string; senderAvatar: string; content: string;
  createdAt: string; isMine: boolean; recalled?: boolean;
}
const userStore = useUserStore()
// 立即获取当前用户 ID（确保 WS 消息到达时能正确判断是否为自己）
function getMyUserId(): number | null {
  // 优先从 Pinia store 获取
  const storeId = userStore.userInfo?.id
  if (storeId) return storeId
  // 其次从 localStorage 获取
  const stored = localStorage.getItem("user")
  if (stored) {
    try { return JSON.parse(stored).id } catch { /* ignore */ }
  }
  return null
}
let myUserId = getMyUserId()

const messages = ref<ChatMsg[]>([])
const chatInput = ref("")
const sendingChat = ref(false)
const loadingChat = ref(true)
const unreadCount = ref(0)
// 在线人数 = 真连着 WebSocket 的人（后端 /teams/{id}/presence）——
// 以前这里写的是 members.value.length，等于把"成员总数"当"在线人数"显示。
// v2.21.0（KNOWN-002）起后端还会告诉我们这个数字是跨实例共享的、还是只算本实例，
// 界面据此把口径写出来：看不到"准不准"的数字，比看到一个不准的数字更糟。
const presence = ref<{
  onlineCount: number
  totalMembers: number
  onlineUserIds: number[]
  presenceStore?: string
  presenceShared?: boolean
  presenceNote?: string
}>({
  onlineCount: 0,
  totalMembers: 0,
  onlineUserIds: [],
})
const onlineCount = computed(() => presence.value.onlineCount)
const presenceShared = computed(() => presence.value.presenceShared !== false)
const presenceNote = computed(
  () =>
    presence.value.presenceNote ||
    '在线状态只统计本实例，多实例部署时其他人的在线情况可能看不到',
)
const onlineUserIds = computed(() => new Set(presence.value.onlineUserIds || []))
let presenceTimer: number | undefined

async function refreshPresence() {
  try {
    const res = await getTeamPresence(teamId)
    presence.value = res.data || { onlineCount: 0, totalMembers: 0, onlineUserIds: [] }
  } catch {
    // 在线人数是锦上添花，取不到就不显示绿点，别打断团队页
  }
}
const chatPanelRef = ref<HTMLElement>()
const chatMsgListRef = ref<HTMLElement>()
const chatInputRef = ref<any>()
let lastReadTime = Date.now()

// @提及
const mentionList = ref<any[]>([])
const mentionActiveIndex = ref(0)
let mentionStartPos = -1  // @ 符号在输入框中的位置

// Emoji 数据
const emojiGroups = [
  { label: '表情', items: ['😀','😃','😄','😁','😆','😅','🤣','😂','🙂','🙃','😉','😊','😇','🥰','😍','🤩','😘','😗','😚','😙','🥲','😋','😛','😜','🤪','😝','🤑','🤗','🤭','🫢','🫣','🤫','🤔','🫡','🤐','🤨','😐','😑','😶','🫥','😏','😒','🙄','😬','🤥','😌','😔','😪','🤤','😴','😷','🤒','🤕','🤢','🤮','🥵','🥶','🥴','😵','🤯','🤠','🥳','🥸','😎','🤓','🧐','😕','🫤','😟','🙁','☹️','😮','😯','😲','😳','🥺','🥹','😦','😧','😨','😰','😥','😢','😭','😱','😖','😣','😞','😓','😩','😫','🥱','😤','😡','😠','🤬','😈','👿','💀','☠️','💩','🤡','👹','👺','👻','👽','👾','🤖'] },
  { label: '手势', items: ['👋','🤚','🖐️','✋','🖖','👌','🤏','✌️','🤞','🤟','🤘','🤙','👈','👉','👆','🖕','👇','☝️','👍','👎','✊','👊','🤛','🤜','👏','🙌','👐','🤲','🤝','🙏','✍️','💪','🦾','🦿','🦵','🦶','👂','🦻','👃','🧠','🫀','🫁','🦷','🦴','👀','👁️','👅','👄'] },
  { label: '物品', items: ['❤️','🧡','💛','💚','💙','💜','🖤','🤍','🤎','💔','❤️‍🔥','❤️‍🩹','💯','💢','💥','💫','💦','💨','🕳️','💣','💬','👁️‍🗨️','🗨️','🗯️','💭','💤','👋','🤚','✋','🖖','👌','🤞','🤟','🤘','🤙','👈','👉','👆','🖕','👇','☝️','👍','👎','✊','👊','🤛','🤜','👏','🙌','👐','🤲','🤝','🙏','✍️','💪','🦾','🦿','🦵','🦶','👂','🦻','👃','🧠','🫀','🫁','🦷','🦴','👀','👁️','👅','👄'] },
  { label: '符号', items: ['⭐','🌟','✨','⚡','🔥','💥','🎉','🎊','🎈','🎁','🏆','🥇','🥈','🥉','👑','💎','🔔','📢','📣','🎯','🚀','💡','🔧','🛠️','📝','📋','📌','📍','🔒','🔓','🔑','⚠️','❓','❗','✅','❌','➕','➖','✖️','➗','♾️','💯','🔄','↔️','⬆️','⬇️','➡️','⬅️','↩️','↪️','⤴️','⤵️','#️⃣','*️⃣','0️⃣','1️⃣','2️⃣','3️⃣','4️⃣','5️⃣','6️⃣','7️⃣','8️⃣','9️⃣','🔟','🔠','🔡','🔢','🔣','🔤','🅰️','🆎','🅱️','🆑','🆒','🆓','ℹ️','🆗','🆙','🆘','🆔','🚫','🔞','📵','🚯','🚱','🚳','🚷','🚼','🚽','🚾','🛂','🛃','🛄','🛅','🚹','🚺','🚻','🚼','🚽','🚾','🛂','🛃','🛄','🛅','🚹','🚺','🚻'] },
]

function insertEmoji(emoji: string) {
  const textarea = chatInputRef.value?.$el?.querySelector('textarea')
  if (textarea) {
    const start = textarea.selectionStart
    const end = textarea.selectionEnd
    chatInput.value = chatInput.value.slice(0, start) + emoji + chatInput.value.slice(end)
    // 恢复光标位置
    nextTick(() => {
      textarea.focus()
      textarea.setSelectionRange(start + emoji.length, start + emoji.length)
    })
  } else {
    chatInput.value += emoji
  }
}

// WebSocket 实时接收消息
const ws = useWebSocket()
watch(ws.connected, online => {
  if (online && team.value) void refreshTeamAccess()
})
ws.subscribe(`/topic/team-chat/${teamId}`, (data: any) => {
  if (data.type === "TEAM_OWNER_CHANGED") {
    void refreshTeamAccess()
    return
  }
  if (data.type === "CHAT_MESSAGE" && data.message) {
    const msg: ChatMsg = data.message
    msg.isMine = msg.senderId === myUserId
    messages.value.push(msg)
    if (!msg.isMine) unreadCount.value++
    nextTick(scrollToBottom)
  }
  // 处理撤回事件：更新本地消息列表中对应的消息
  if (data.type === "CHAT_RECALL" && data.message) {
    const idx = messages.value.findIndex((m: ChatMsg) => m.id === data.message.id)
    if (idx >= 0) {
      messages.value[idx].recalled = true
      messages.value[idx].content = "[消息已撤回]"
    }
  }
})

// 加载历史消息
async function loadChatHistory() {
  loadingChat.value = true
  try {
    const res = await getChatHistory(teamId)
    const list: ChatMsg[] = res.data || []
    // 确保有 myUserId（可能 store 已在页面加载期间完成 hydration）
    if (!myUserId) myUserId = getMyUserId()
    messages.value = list.map((m: ChatMsg) => ({
      ...m,
      isMine: m.senderId === myUserId,
    }))
    lastReadTime = Date.now()
  } finally {
    loadingChat.value = false
    nextTick(scrollToBottom)
  }
}

// 发送消息
async function sendChatMessage() {
  const text = chatInput.value.trim()
  if (!text) return
  sendingChat.value = true
  try {
    await apiSendChat({ teamId, content: text })
    chatInput.value = ""
    mentionList.value = []
    nextTick(scrollToBottom)
  } catch {
    // 错误由拦截器处理
  } finally {
    sendingChat.value = false
  }
}

// 撤回消息（2分钟内）
function canRecall(createdAt: string): boolean {
  if (!createdAt) return false
  const msgTime = new Date(createdAt).getTime()
  return Date.now() - msgTime < 2 * 60 * 1000
}

async function handleRecall(msg: ChatMsg) {
  try {
    await recallMessage(msg.id)
    // 本地更新
    msg.recalled = true
    msg.content = "[消息已撤回]"
    ElMessage.success("消息已撤回")
  } catch { /* 错误由拦截器处理 */ }
}

// @提及：输入时检测 @ 并弹出成员列表
function onChatInput(val: string) {
  const textarea = chatInputRef.value?.$el?.querySelector('textarea')
  if (!textarea) { mentionList.value = []; return }

  const cursorPos = textarea.selectionStart
  // 找光标前最近的 @ 符号
  let atIdx = -1
  for (let i = cursorPos - 1; i >= 0; i--) {
    if (val[i] === '@') { atIdx = i; break }
    if (val[i] === ' ' && i < cursorPos - 1) break  // 遇到空格且不是紧跟@后，停止搜索
  }

  if (atIdx >= 0) {
    const query = val.substring(atIdx + 1, cursorPos).toLowerCase()
    mentionStartPos = atIdx
    mentionActiveIndex.value = 0
    mentionList.value = members.value.filter((m: any) =>
      m.username.toLowerCase().includes(query)
    ).slice(0, 8)
  } else {
    mentionList.value = []
  }
}

// 选择 @ 成员
function selectMention(m: any) {
  if (mentionStartPos < 0) return
  const before = chatInput.value.slice(0, mentionStartPos)
  const after = chatInput.value.slice(mentionStartPos + 1)  // 跳过 @
  // 找到 @ 后面到光标位置的内容并替换
  const cursorEnd = chatInputRef.value?.$el?.querySelector('textarea')?.selectionStart ?? chatInput.value.length
  const afterAt = chatInput.value.slice(cursorEnd)
  chatInput.value = before + `@${m.username} ` + afterAt
  mentionList.value = []
  mentionStartPos = -1
}

// 滚动到底部
function scrollToBottom() {
  if (!chatMsgListRef.value) return
  chatMsgListRef.value.scrollTop = chatMsgListRef.value.scrollHeight
}

// 滚动到聊天区域
function scrollToChat() {
  chatPanelRef.value?.scrollIntoView({ behavior: "smooth", block: "start" })
  unreadCount.value = 0
  lastReadTime = Date.now()
}

// 滚动时清除未读
function onChatScroll() {
  const el = chatMsgListRef.value
  if (!el) return
  const atBottom = el.scrollHeight - el.scrollTop - el.clientHeight < 40
  if (atBottom && unreadCount.value > 0) {
    unreadCount.value = 0
    lastReadTime = Date.now()
  }
}

// 时间分隔线判断
function shouldShowDateDivider(idx: number): boolean {
  if (idx === 0) return true
  const prev = messages.value[idx - 1]?.createdAt?.split(" ")[0]
  const curr = messages.value[idx]?.createdAt?.split(" ")[0]
  return prev !== curr
}

// 格式化日期/时间
function formatDate(dt?: string) {
  if (!dt) return ""
  return dt.split(" ")[0] || ""
}
function formatTime(dt?: string) {
  if (!dt) return ""
  return dt.split(" ")[1]?.substring(0, 5) || ""
}

// 渲染消息中的 @提及（高亮显示）
function renderMention(content: string): string {
  if (!content) return ""
  // 先转义 HTML 防止 XSS，再做 @mention 高亮
  const escaped = content
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
  return escaped.replace(/@(\S+)/g, '<span class="td-mention-highlight">@$1</span>')
}

// ========== 基础操作 ==========
async function searchUserOptions(query: string) {
  const sequence = ++searchSequence
  userSearchResults.value = []
  searchingUsers.value = Boolean(query.trim())
  if (!searchingUsers.value) return
  try {
    const res = await searchUsers(query.trim())
    if (sequence === searchSequence) userSearchResults.value = res.data || []
  } catch (error) {
    if (!wasReported(error)) ElMessage.error('搜索失败，请重试')
  } finally {
    if (sequence === searchSequence) searchingUsers.value = false
  }
}

async function refreshTeamAccess() {
  try {
    await fetchData()
    await fetchPendingApprovals()
  } catch {
    teamFailed.value = true
  }
}

let fetchVersion = 0
async function fetchData() {
  const version = ++fetchVersion
  const [teamRes, membersRes, projectsRes, roleRes] = await Promise.all([
    getTeamById(teamId),
    getMembers(teamId),
    getProjectsByTeam(teamId),
    getTeamRole(teamId).catch(() => ({ data: null })), // 获取用户角色，失败则忽略
  ])
  if (version !== fetchVersion) return
  teamFailed.value = false
  team.value = teamRes.data
  members.value = membersRes.data || []
  projects.value = projectsRes.data || []
  if (roleRes.data === 'ROLE_ADMIN' && userStore.adminScope === 'NONE') void userStore.fetchUserInfo()
  myTeamRole.value = roleRes.data
}

async function handleInvite() {
  if (inviting.value || !inviteUserId.value || memberIds.value.has(inviteUserId.value)) return
  inviting.value = true
  try {
    await inviteMember({ teamId, userId: inviteUserId.value, role: inviteRole.value })
    ElMessage.success("邀请成功")
    showInviteDialog.value = false
    await fetchData()
  } catch (error) {
    if (!wasReported(error)) ElMessage.error(showInviteDialog.value ? '邀请失败，请重试' : '成员列表刷新失败')
  } finally {
    inviting.value = false
  }
}

const savingProject = ref(false)
const approvalOnly = ref(false)
const needsApproval = computed(() => !isTeamAdmin.value || approvalOnly.value)
const keyEdited = ref(false)

function suggestKey(name: string) {
  if (keyEdited.value) return
  const words = name.match(/[a-z0-9]+/gi) || []
  const base = words.length > 1 ? words.map(w => w[0]).join('') : words[0]
  projectForm.key = base?.slice(0, 8).toUpperCase() || ''
}

async function handleCreateProject(startCard = false) {
  let createdProjectId: number | undefined
  if (savingProject.value || !team.value) return
  const name = projectForm.name.trim()
  const key = projectForm.key.trim().toUpperCase()
  if (!name || !key) { ElMessage.warning("请填写项目名称和 Key"); return }
  const data = { name, key, template: projectForm.template }
  savingProject.value = true
  try {
    if (needsApproval.value) {
      if (!await requestApproval('PROJECT_CREATE', `创建项目: ${name}`, data)) return
    } else {
      try {
        const result = await createProject({ ...data, teamId })
        createdProjectId = result.data?.id
      } catch (error: any) {
        // 权限变化后允许手动申请。服务异常时不能另发一份审批。
        if (error?.response?.status === 403 || error?.response?.data?.code === 403) approvalOnly.value = true
        throw error
      }
      ElMessage.success("项目创建成功")
    }
    showCreateProject.value = false
    projectForm.name = ""
    projectForm.key = ""
    keyEdited.value = false
    if (startCard && createdProjectId) {
      const failure = await router.push(`/projects/${createdProjectId}/board?create=1`)
      if (!failure) return
    }
    if (!needsApproval.value) await fetchData()
  } catch (error) {
    if (!wasReported(error)) ElMessage.error(showCreateProject.value ? '创建失败，请重试' : '项目列表刷新失败')
  } finally {
    savingProject.value = false
  }
}

const deletingId = ref<number | null>(null)
async function handleDeleteProject(p: any) {
  if (deletingId.value !== null) return
  deletingId.value = p.id
  const apply = needsApproval.value
  try {
    await ElMessageBox.confirm(
      apply ? `申请删除「${p.name}」？管理员通过后，项目、工作项和迭代将移入回收站。`
        : `删除「${p.name}」？项目、工作项和迭代将一并移入回收站。`,
      apply ? '申请删除项目' : '确认删除项目', {
        confirmButtonText: apply ? '提交申请' : '确认删除', cancelButtonText: '取消', type: 'warning',
      })
    if (apply) {
      await requestApproval('PROJECT_DELETE', `删除项目: ${p.name}`, { projectId: p.id })
      return
    }
    try {
      await deleteProject(p.id)
    } catch (error: any) {
      if (error?.response?.status === 403 || error?.response?.data?.code === 403) approvalOnly.value = true
      throw error
    }
    ElMessage.success('项目已移入回收站')
    await fetchData()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close' && !wasReported(error)) ElMessage.error('操作失败，请刷新后核对项目状态')
  } finally {
    deletingId.value = null
  }
}

function openTeam() {
  teamFailed.value = false
  const action = route.query.action
  void fetchData().then(() => {
    if (Number(route.params.id) !== teamId) return
    if (action === 'project' || action === 'invite') {
      if (action === 'project') showCreateProject.value = true
      else showInviteDialog.value = true
      const query = { ...route.query }
      delete query.action
      void router.replace({ query })
    }
    void fetchPendingApprovals()
  }).catch(error => {
    teamFailed.value = true
    if (!wasReported(error)) ElMessage.error('团队加载失败，请刷新重试')
  })
}
onMounted(() => {
  openTeam()
  loadChatHistory()
  // 在线人数：首次很可能在 WebSocket 连上之前就查完了（会显示 0 人在线），
  // 所以补两次短延时刷新，之后每 30 秒一次——在线状态本来允许几十秒滞后。
  refreshPresence()
  window.setTimeout(refreshPresence, 2500)
  window.setTimeout(refreshPresence, 7000)
  presenceTimer = window.setInterval(refreshPresence, 30000)
})

onUnmounted(() => {
  if (presenceTimer) window.clearInterval(presenceTimer)
})
</script>

<style scoped lang="scss">
.team-detail-page {
  container-type: inline-size;
  max-width: 1100px;
  margin: 0 auto;
}

// ========== Hero ==========
.td-hero {
  position: relative;
  margin-bottom: 24px;
  border-radius: 18px;
  overflow: hidden;

  &__bg {
    position: absolute;
    inset: 0;
    opacity: 0.08;
  }

  &__overlay {
    position: absolute;
    inset: 0;
    background: linear-gradient(135deg, rgba(6,95,70,0.92), rgba(4,120,87,0.85));
  }

  &__top-bar {
    display: none; /* 已移除，返回按钮移入 body 内 */
  }

  &__back {
    color: rgba(255,255,255,0.8);
    font-weight: 600;
    align-self: flex-start;

    &:hover { color: #fff; }
  }

  &__body {
    position: relative;
    z-index: 1;
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 16px;
    padding: 20px 24px 24px;
  }

  &__avatar {
    width: 56px;
    height: 56px;
    border-radius: 16px;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #fff;
    font-weight: 800;
    font-size: 22px;
    flex-shrink: 0;
    box-shadow: 0 8px 24px rgba(0,0,0,0.2);
  }

  &__info {
    flex: 1;
    min-width: 160px;
  }

  &__name {
    font-size: 20px;
    font-weight: 800;
    color: #fff;
    margin: 0 0 4px;
    letter-spacing: -0.3px;
  }

  &__desc {
    font-size: 13px;
    color: rgba(255,255,255,0.7);
    margin: 0;
  }

  &__actions {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-shrink: 0;
  }

  &__badge {
    margin-right: 4px;
  }
}

// ========== 网格布局 ==========
.td-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 380px;
  gap: 18px;
  align-items: start;
}

.td-left {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

// ========== Section 通用 ==========
.td-section {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: 14px;
  overflow: hidden;

  &__header {
    display: flex;
    align-items: center;
    gap: 9px;
    padding: 14px 18px;
    border-bottom: 1px solid var(--border-color);

    h2 {
      font-size: 14px;
      font-weight: 700;
      margin: 0;
      color: var(--text-primary);
      flex: 1;
    }
  }

  &__count {
    font-size: 12px;
    color: var(--text-secondary);
    background: var(--bg-hover);
    padding: 2px 8px;
    border-radius: 10px;
  }

  &__icon {
    width: 30px;
    height: 30px;
    border-radius: 9px;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 14px;
    flex-shrink: 0;

    &--member {
      background: rgba(16,185,129,0.12);
      color: #059669;
    }

    &--project {
      background: rgba(245,158,11,0.12);
      color: #d97706;
    }
  }
}

// ========== 成员列表 ==========
.td-member-list {
  padding: 6px 0;
}

.td-member {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 18px;
  transition: background 0.15s;

  &:hover { background: var(--bg-hover); }

  &__avatar {
    width: 32px;
    height: 32px;
    border-radius: 9px;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #fff;
    font-weight: 700;
    font-size: 13px;
    flex-shrink: 0;
    position: relative;
  }

  /* 在线绿点：只有真连着 WebSocket 的人才有（数据来自 /teams/{id}/presence） */
  &__online-dot {
    position: absolute;
    right: -2px;
    bottom: -2px;
    width: 9px;
    height: 9px;
    border-radius: 50%;
    background: #22c55e;
    border: 2px solid var(--bg-card);
  }

  &__info {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
  }

  &__name {
    font-size: 13px;
    font-weight: 600;
    color: var(--text-primary);
  }

  &__email {
    font-size: 12px;
    color: var(--text-secondary);
  }
}

.td-member-empty {
  padding: 20px 18px;
  text-align: center;
  color: var(--text-secondary);
  font-size: 13px;
}

// ========== 项目卡片 ==========
.td-project-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 255px), 1fr));
  gap: 8px;
  padding: 14px 18px;
}

.td-project-card {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid var(--border-color);
  transition: all 0.2s;
  flex-wrap: wrap;

  &:hover {
    border-color: rgba(16,185,129,0.35);
    box-shadow: 0 2px 12px rgba(16,185,129,0.08);

    .td-project-card__arrow { color: #10b981; transform: translateX(2px); }
  }

  &__main {
    display: flex;
    align-items: center;
    gap: 8px;
    flex: 1;
    min-width: 0;
    flex-basis: 170px;
    cursor: pointer;
  }

  &__del {
    margin-left: auto;
    flex-shrink: 0;
  }

  &__key {
    font-family: monospace;
    font-weight: 700;
    font-size: 12px;
    color: #059669;
    background: rgba(16,185,129,0.1);
    padding: 2px 7px;
    border-radius: 5px;
    flex-shrink: 0;
  }

  &__name {
    font-size: 12px;
    font-weight: 600;
    color: var(--text-primary);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    /* 字号抬到 12px 后被右侧的 key/删除按钮挤成 46px 宽，省略号吃掉半个项目名 ——
       flex:1 + min-width:0 让它先占满剩余宽度，实在不够再省略 */
    flex: 1;
    min-width: 0;
  }

  &__arrow {
    margin-left: auto;
    color: var(--text-placeholder);
    transition: all 0.2s;
    flex-shrink: 0;
  }
}

.td-project-empty {
  padding: 20px 18px;
  text-align: center;
  p {
    color: var(--text-secondary);
    font-size: 13px;
    margin: 0 0 10px;
  }
}

// ========== 群聊面板 ==========
.td-chat-panel {
  position: sticky;
  top: 72px;
  display: flex;
  flex-direction: column;
  height: calc(100vh - 140px);
  min-height: 480px;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: 14px;
  overflow: hidden;
  box-shadow: var(--shadow-sm);
}

.td-chat-header {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 16px;
  border-bottom: 1px solid var(--border-color);
  background: linear-gradient(135deg, rgba(16,185,129,0.06), rgba(245,158,11,0.04));

  h3 {
    font-size: 14px;
    font-weight: 700;
    margin: 0;
    color: var(--text-primary);
  }

  &__icon {
    width: 32px;
    height: 32px;
    border-radius: 10px;
    background: rgba(16,185,129,0.12);
    color: #059669;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 15px;
    flex-shrink: 0;
  }

  &__online {
    font-size: 12px;
    color: var(--text-secondary);
  }

  /* "仅本实例"的说明图标：点开是一句话解释，避免把局部数字当成全站事实 */
  &__hint {
    margin-left: 4px;
    font-size: 12px;
    color: var(--text-secondary);
    cursor: help;
    vertical-align: middle;
  }
}

// 消息列表
.td-chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 4px;

  &::-webkit-scrollbar { width: 4px; }
  &::-webkit-scrollbar-thumb { background: transparent; border-radius: 4px; }
  &:hover::-webkit-scrollbar-thumb { background: var(--border-color); }
}

.td-chat-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 48px 0;
  color: var(--text-secondary);

  p {
    font-size: 14px;
    font-weight: 600;
    margin: 0;
  }

  span {
    font-size: 12px;
  }
}

.td-chat-loading {
  display: flex;
  justify-content: center;
  padding: 8px;
  color: var(--text-placeholder);
}

// 时间分隔线
.td-chat-divider {
  text-align: center;
  font-size: 12px;
  color: var(--text-placeholder);
  padding: 8px 0;
  position: relative;

  &::before, &::after {
    content: "";
    position: absolute;
    top: 50%;
    width: 28%;
    height: 1px;
    background: var(--border-color);
  }
  &::before { left: 0; }
  &::after { right: 0; }
}

// 消息气泡
.td-msg {
  display: flex;
  gap: 8px;
  max-width: 85%;
  padding: 4px 0;

  &--mine {
    align-self: flex-end;
    margin-left: auto;  // 确保右对齐
    flex-direction: row-reverse;

    .td-msg__bubble {
      background: linear-gradient(135deg, #059669, #10b981);
      color: #fff;
      border-bottom-right-radius: 4px;
    }
    .td-msg__sender { display: none; }
    .td-msg__time { text-align: right; }
  }

  &--recalled {
    opacity: 0.6;

    .td-msg__bubble--recalled {
      font-style: italic;
      color: var(--text-secondary);
      background: transparent;
      padding: 4px 8px;
      font-size: 12px;
    }
  }

  &__avatar {
    width: 30px;
    height: 30px;
    border-radius: 8px;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #fff;
    font-weight: 700;
    font-size: 12px;
    flex-shrink: 0;
    margin-top: 2px;
  }

  &__body {
    display: flex;
    flex-direction: column;
    min-width: 0;
  }

  &__sender {
    font-size: 12px;
    font-weight: 600;
    color: var(--text-secondary);
    margin-bottom: 2px;
    padding-left: 2px;
  }

  &__bubble {
    padding: 8px 12px;
    border-radius: 12px;
    background: var(--bg-hover);
    color: var(--text-primary);
    font-size: 13px;
    line-height: 1.5;
    word-break: break-word;
    border-bottom-left-radius: 4px;
  }

  &__content-wrap {
    position: relative;
    display: inline-flex;
    align-items: center;
    gap: 6px;
    flex-wrap: wrap;
  }

  &__recall-btn {
    opacity: 0;
    transition: opacity 0.2s;
    font-size: 12px;
    flex-shrink: 0;
    padding: 2px 6px;
  }

  &:hover &__recall-btn {
    opacity: 1;
  }

  &__time {
    font-size: 12px;
    color: var(--text-placeholder);
    margin-top: 2px;
    padding: 0 4px;
  }
}

// 输入框
.td-chat-input-wrap {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  padding: 10px 12px;
  border-top: 1px solid var(--border-color);
  background: var(--bg-card);

  .el-textarea {
    flex: 1;
  }

  .el-button {
    flex-shrink: 0;
    width: 36px;
    height: 36px;
  }

  &__emoji-btn {
    flex-shrink: 0;
    width: 36px;
    height: 36px;

    &:hover { background: var(--bg-hover); }
  }
}

.td-chat-input-main {
  position: relative;
  flex: 1;
}

// Emoji 选择器
.emoji-picker {
  max-height: 280px;
  overflow-y: auto;
}

.emoji-group {
  &:not(:last-child) {
    margin-bottom: 8px;
    padding-bottom: 8px;
    border-bottom: 1px solid var(--border-color);
  }

  &__label {
    font-size: 12px;
    color: var(--text-secondary);
    font-weight: 600;
    margin-bottom: 4px;
    text-transform: uppercase;
    letter-spacing: 0.5px;
  }
}

.emoji-grid {
  display: grid;
  grid-template-columns: repeat(10, 1fr);
  gap: 2px;
}

.emoji-item {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  aspect-ratio: 1;
  font-size: 18px;
  cursor: pointer;
  border-radius: 6px;
  transition: background 0.15s, transform 0.1s;

  &:hover {
    background: rgba(16,185,129,0.12);
    transform: scale(1.2);
  }

  &:active {
    transform: scale(0.9);
  }
}

// 搜索头像
.td-search-avatar {
  width: 22px;
  height: 22px;
  border-radius: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-weight: 700;
  font-size: 12px;
  flex-shrink: 0;
}

// 响应式：窄屏时聊天面板下移
@container (max-width: 940px) {
  .td-hero__body, .td-hero__actions, .td-member { flex-wrap: wrap; }
  .td-member__info { min-width: 125px; overflow-wrap: anywhere; }
  .td-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .td-chat-panel {
    position: static;
    height: 420px;
    min-height: unset;
  }
}

// @提及下拉
.td-mention-dropdown {
  position: absolute;
  bottom: 100%;
  left: 0;
  right: 0;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: 8px;
  box-shadow: 0 4px 16px rgba(0,0,0,0.12);
  max-height: 200px;
  overflow-y: auto;
  z-index: 10;
  margin-bottom: 4px;
}

.td-mention-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  cursor: pointer;
  transition: background 0.15s;

  &:hover, &--active {
    background: rgba(16,185,129,0.1);
  }

  &__avatar {
    width: 22px;
    height: 22px;
    border-radius: 6px;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #fff;
    font-weight: 700;
    font-size: 12px;
    flex-shrink: 0;
  }

  span {
    font-size: 13px;
  }
}

// @提及高亮（消息内容中）
.td-mention-highlight {
  color: #059669;
  font-weight: 600;
  background: rgba(16,185,129,0.1);
  padding: 0 2px;
  border-radius: 3px;
}

// ========== 审批列表 ==========
.danger-impact { color:var(--el-color-danger); overflow-wrap:anywhere }
.approval-list {
  max-height: 400px;
  overflow-y: auto;
}

.approval-item {
  overflow-wrap:anywhere;
  p { margin:8px 0 12px; line-height:1.6 }
  padding: 16px;
  border-bottom: 1px solid var(--border-color-light);
  
  &:last-child { border-bottom: none; }
  
  &__header {
    display: flex;
    align-items: center;
    gap: 10px;
    margin-bottom: 8px;
    
    flex-wrap: wrap;
    .approval-item__title {
      min-width:110px;
      font-weight: 600;
      color: var(--text-primary);
      flex: 1;
    }
    
    .approval-item__time {
      font-size: 12px;
      color: var(--text-placeholder);
      flex-shrink: 0;
    }
  }
  
  &__body {
    display: flex;
    flex-direction: column;
    gap: 4px;
    font-size: 13px;
    color: var(--text-secondary);
    margin-bottom: 12px;
    
    .approval-item__desc {
      font-size: 12px;
      color: var(--text-placeholder);
      margin-top: 4px;
    }
  }
  
  &__actions {
    display: flex;
    justify-content: flex-end;
    gap: 8px;
  }
}

.project-owner,.project-preview { display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; gap:6px; font-size:13px; color:var(--text-regular) }
.project-owner { background:var(--bg-subtle); border-radius:10px; padding:12px; margin-bottom:18px }
.project-owner strong,.project-preview b { color:var(--el-color-primary); overflow-wrap:anywhere }
.project-fields,.templates { display:grid; grid-template-columns:1.6fr 1fr; gap:12px }
.project-fields .el-form-item { min-width:0; margin-bottom:8px }
.templates { border:0; padding:0; margin:20px 0 6px; grid-template-columns:1fr 1fr; min-width:0 }
.templates legend { margin-bottom:9px }
.templates label { display:grid; grid-template-columns:auto 1fr; align-items:center; gap:8px; border:1px solid var(--border-color); border-radius:12px; padding:14px; cursor:pointer }
.templates input { accent-color:var(--el-color-primary); margin:0 }
.templates label:has(:checked) { border-color:var(--el-color-primary); background:var(--el-color-primary-light-9) }
.templates span { grid-column:1/-1; font-size:13px; line-height:1.6; color:var(--text-regular) }
@media(max-width:520px) { .templates,.project-fields { grid-template-columns:100%; gap:8px } }

.team-jumps,.member-tools { display:flex; gap:10px; align-items:center; flex-wrap:wrap }
.team-jumps { margin:-8px 0 16px; padding:0 2px }
.team-jumps > button:not(.el-button) { cursor:pointer; border:none; background:none; color:var(--text-regular); font-weight:600; padding:7px 4px }
.team-jumps b { margin-left:4px; color:var(--el-color-primary) }
.team-jumps .el-button { margin-left:auto }
.member-tools { padding:14px 16px 6px }
.member-tools .el-input { flex:1 1 140px }
.member-tools .el-select { width:144px }
.td-member-list { max-height:360px; overflow-y:auto; scrollbar-width:thin }
.td-member__info { overflow-wrap:anywhere }
.td-member__email { overflow:hidden; text-overflow:ellipsis; white-space:nowrap }
.td-section { scroll-margin-top:72px }
@container(max-width:460px) {
  .member-tools .el-select { width:100% }
  .td-member { padding:10px; gap:6px }
  .td-member__info { min-width:0 }
  .td-hero__body { padding:16px; gap:10px }
  .td-hero__actions { gap:6px }
  .team-jumps { gap:6px }
}
.td-project-card__main { text-decoration:none }
</style>
