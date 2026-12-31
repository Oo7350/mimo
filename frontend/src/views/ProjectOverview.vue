<template>
  <div class="overview">
    <!-- 项目头部 -->
    <div class="overview__hero">
      <div class="overview__hero-left">
        <el-button @click="$router.push('/')" text class="overview__back" aria-label="返回工作台">
          <el-icon><ArrowLeft /></el-icon>
        </el-button>
        <div class="overview__project-avatar" :style="{ background: avatarGradient(projectName, 'project') }">
          {{ projectName.charAt(0).toUpperCase() }}
        </div>
        <div>
          <h2 class="overview__title">{{ projectName }}</h2>
          <p class="overview__subtitle">项目概览 · 数据仪表盘</p>
        </div>
      </div>
      <div class="overview__hero-actions">
        <!-- 交付分析/甘特图/工作流/知识库已收进左侧「项目内导航」，这里只保留动作按钮 -->
        <el-button @click="showCreateCalendarEvent = true">
          <el-icon><Calendar /></el-icon>新建日程
        </el-button>
        <el-button id="create-task-btn" type="primary" @click="startIssue()">
          <el-icon><Plus /></el-icon>新建工作项
        </el-button>
        <el-dropdown @command="(cmd: string) => onExport(cmd as 'xlsx' | 'csv' | 'json')" style="margin-left: 8px">
          <el-button>导出<el-icon class="el-icon--right"><ArrowDown /></el-icon></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="xlsx">Excel (.xlsx)</el-dropdown-item>
              <el-dropdown-item command="csv">CSV (.csv)</el-dropdown-item>
              <el-dropdown-item command="json">JSON (.json)</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-button @click="showImportDialog = true">
          <el-icon><Upload /></el-icon>导入任务
        </el-button>
      </div>
    </div>

    <el-tabs v-model="activeTab" class="overview__tabs" @tab-change="onTabChange">
      <el-tab-pane label="概览" name="overview">
        <div v-if="loading" class="overview__loading">
          <SkeletonLoader variant="card" :count="4" />
        </div>
        <el-alert v-else-if="overviewFailed" type="error" :closable="false">
          概览加载失败 <el-button type="primary" link @click="onIssueCreated">重试</el-button>
        </el-alert>
        <template v-else>
          <!-- 统计摘要 -->
          <div class="overview__stats">
            <div class="stat-pill">
              <div class="stat-pill__icon" style="background: rgba(99,102,241,0.12); color: var(--color-primary)">
                <el-icon><Odometer /></el-icon>
              </div>
              <div>
                <div class="stat-pill__value" style="color: var(--color-primary)">{{ allIssues.length }}</div>
                <div class="stat-pill__label">总任务</div>
              </div>
            </div>
            <div class="stat-pill">
              <div class="stat-pill__icon" style="background: rgba(245,158,11,0.12); color: var(--color-warning)">
                <el-icon><Loading /></el-icon>
              </div>
              <div>
                <div class="stat-pill__value" style="color: var(--color-warning)">{{ statusCount.IN_PROGRESS }}</div>
                <div class="stat-pill__label">进行中</div>
              </div>
            </div>
            <div class="stat-pill">
              <div class="stat-pill__icon" style="background: rgba(16,185,129,0.12); color: var(--color-success)">
                <el-icon><CircleCheck /></el-icon>
              </div>
              <div>
                <div class="stat-pill__value" style="color: var(--color-success)">{{ statusCount.DONE }}</div>
                <div class="stat-pill__label">已完成</div>
              </div>
            </div>
            <div class="stat-pill">
              <div class="stat-pill__icon" style="background: rgba(139,92,246,0.12); color: var(--color-accent)">
                <el-icon><TrendCharts /></el-icon>
              </div>
              <div>
                <div class="stat-pill__value" style="color: var(--color-accent)">{{ completionRate }}%</div>
                <div class="stat-pill__label">完成率</div>
              </div>
            </div>
          </div>

          <DeliveryRisks :project-id="projectId" :issues="allIssues" :today="today"
            :pending="pendingReviews" :sprint-id="activeSprint?.id"
            :loading="burnLoading" :failed="burnFailed && !activeSprint" @refresh="onIssueCreated" />

          <div class="overview__grid">
            <!-- 任务状态分布 -->
            <div class="ov-card">
              <div class="ov-card__header">
                <div class="ov-card__header-icon" style="background: rgba(99,102,241,0.12); color: var(--color-primary)">
                  <el-icon><PieChart /></el-icon>
                </div>
                <span>任务状态分布</span>
              </div>
              <div v-if="allIssues.length" ref="statusChartRef" class="ov-card__chart"></div>
              <div v-else class="ov-card__empty">暂无工作项 <el-button link type="primary" @click="startIssue()">新建工作项</el-button></div>
            </div>

            <!-- 成员工作量 -->
            <div class="ov-card">
              <div class="ov-card__header">
                <div class="ov-card__header-icon" style="background: rgba(245,158,11,0.12); color: var(--color-warning)">
                  <el-icon><User /></el-icon>
                </div>
                <span>成员工作量</span>
              </div>
              <div v-if="memberData.length === 0" class="ov-card__empty">暂无数据</div>
              <div v-else>
                <div ref="memberChartRef" class="ov-card__chart ov-card__chart--sm"></div>
                <div class="ov-member-list">
                  <div v-for="m in memberData" :key="m.name" class="ov-member-row">
                    <div class="ov-member-row__avatar" :style="{ background: avatarGradient(m.name, 'user') }">
                      {{ m.name.charAt(0) }}
                    </div>
                    <span class="ov-member-row__name">{{ m.name }}</span>
                    <span class="ov-member-row__count">{{ m.count }} 个</span>
                    <el-progress
                      :percentage="memberCompletionPct(m.name)"
                      :color="progressColor(memberCompletionPct(m.name))"
                      :stroke-width="6"
                      style="flex: 1"
                    />
                  </div>
                </div>
              </div>
            </div>

            <!-- 即将到期 -->
            <div class="ov-card">
              <div class="ov-card__header">
                <div class="ov-card__header-icon" style="background: rgba(239,68,68,0.12); color: var(--color-danger)">
                  <el-icon><AlarmClock /></el-icon>
                </div>
                <span>截止提醒</span>
              </div>
              <div class="due-filter">
                <button v-for="group in dueGroups" :key="group.key" :aria-pressed="dueFilter === group.key"
                  @click="dueFilter = group.key">{{ group.label }} <b>{{ group.items.length }}</b></button>
              </div>
              <div v-if="!upcomingTasks.length" class="ov-card__empty">当前范围内没有未完成任务</div>
              <div v-else class="ov-card__list">
                <router-link v-for="t in upcomingTasks" :key="t.id" :title="t.title"
                  :class="['ov-task', { 'ov-task--overdue': t.dueDate < today }]"
                  :to="`/projects/${projectId}/board?issue=${t.id}`">
                  <span class="ov-task__type">{{ typeLabel(t.type) }}</span>
                  <span class="ov-task__key">{{ t.issueKey }}</span>
                  <span class="ov-task__title">{{ t.title }}</span>
                  <span class="ov-task__due">{{ t.dueDate === today ? '今天' : t.dueDate }}</span>
                </router-link>
              </div>
            </div>

            <!-- 当前活跃 Sprint 燃尽图 -->
            <div class="ov-card">
              <div class="ov-card__header">
                <div class="ov-card__header-icon" style="background: rgba(79,70,229,0.12); color: #4f46e5">
                  <el-icon><DataLine /></el-icon>
                </div>
                <span>当前 Sprint 燃尽</span>
                <el-button
                  v-if="activeSprint"
                  link
                  type="primary"
                  size="small"
                  @click="$router.push(`/projects/${projectId}/sprints/${activeSprint.id}/burndown`)"
                >查看详情</el-button>
              </div>
              <el-skeleton v-if="burnLoading" :rows="3" animated />
              <div v-else-if="burnFailed" class="ov-card__empty">燃尽数据加载失败 <el-button link type="primary" @click="fetchActiveSprintBurndown()">重试</el-button></div>
              <div v-else-if="activeSprint && burndownData?.points?.length" ref="progressChartRef" class="ov-card__chart"></div>
              <div v-else class="ov-card__empty">
                <template v-if="!activeSprint">暂无活跃 Sprint</template>
                <template v-else>暂无燃尽数据</template>
                <div style="margin-top: 8px">
                  <el-button type="primary" link @click="$router.push(`/projects/${projectId}/sprints`)">前往 Sprint 管理</el-button>
                </div>
              </div>
            </div>

            <!-- 最近活动 -->
            <div class="ov-card ov-card--wide">
              <div class="ov-card__header">
                <div class="ov-card__header-icon" style="background: rgba(148,163,184,0.15); color: var(--text-secondary)">
                  <el-icon><Clock /></el-icon>
                </div>
                <span>最近活动</span>
              </div>
              <div v-if="recentActivities.length === 0" class="ov-card__empty">暂无动态</div>
              <div v-else class="ov-activity-list">
                <div v-for="a in recentActivities" :key="a.id" class="ov-activity-item">
                  <div class="ov-activity-item__avatar" :style="{ background: avatarGradient(a.username, 'user') }">
                    {{ a.username.charAt(0).toUpperCase() }}
                  </div>
                  <div class="ov-activity-item__content">
                    <div class="ov-activity-item__text">
                      <strong>{{ a.username }}</strong> {{ a.detail }}
                    </div>
                    <div class="ov-activity-item__time">{{ a.createdAt }}</div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </template>
      </el-tab-pane>

      <el-tab-pane label="看板" name="board" lazy>
        <ProjectBoardView ref="boardRef" />
      </el-tab-pane>

      <!-- 项目成员（v2.22.35）：以前这块在界面上完全不存在 —— 加了人看不见、角色改不了、请不出去 -->
      <el-tab-pane label="成员" name="members" lazy>
        <div class="members">
          <div class="members__head">
            <div>
              <h3 class="members__title">项目成员<span class="members__count">{{ projectMembers.length }}</span></h3>
              <p class="members__hint">
                成员名单决定了「谁能进这个项目」。移除之后他仍在团队里，但进不来这个项目 ——
                看板、工作项、迭代一律打不开（v2.22.37 起项目类接口按成员名单放行）。
              </p>
            </div>
            <el-button v-if="canManageMembers" type="primary" @click="openAddMember">
              <el-icon><Plus /></el-icon>添加成员
            </el-button>
          </div>

          <p v-if="!canManageMembers" class="members__readonly">
            只有项目负责人、项目管理员或团队管理员能调整成员。你可以查看这份名单。
          </p>

          <div v-if="membersLoading" class="members__loading">
            <SkeletonLoader variant="list-item" :count="3" />
          </div>
          <el-empty v-else-if="projectMembers.length === 0" description="这个项目还没有成员" />
          <el-table v-else :data="projectMembers" class="members__table" row-key="userId">
            <el-table-column label="成员" min-width="180">
              <template #default="{ row }">
                <div class="members__who">
                  <div class="members__avatar" :style="{ background: avatarGradient(row.username, 'user') }">
                    {{ (row.username || '?').charAt(0).toUpperCase() }}
                  </div>
                  <span class="members__name">{{ row.username }}</span>
                  <el-tag v-if="row.owner" size="small" type="warning" effect="plain">项目负责人</el-tag>
                  <el-tag v-else-if="row.role === 'ROLE_ADMIN'" size="small" type="primary" effect="plain">项目管理员</el-tag>
                  <el-tag v-if="row.teamAdmin" size="small" type="info" effect="plain">团队管理员</el-tag>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="未完成工作项" width="130" align="center">
              <template #default="{ row }">
                <span :class="['members__open', { 'members__open--busy': row.openIssueCount > 0 }]">
                  {{ row.openIssueCount }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="分派" width="106" align="center">
              <template #default="{ row }">
                <el-button link type="primary" @click="startIssue(row.userId)">派发任务</el-button>
              </template>
            </el-table-column>
            <el-table-column label="加入时间" width="170">
              <template #default="{ row }">{{ row.joinedAt ? formatTime(row.joinedAt) : '—' }}</template>
            </el-table-column>
            <el-table-column v-if="canManageMembers" label="操作" width="200" align="right">
              <template #default="{ row }">
                <el-button
                  v-if="!row.owner"
                  size="small"
                  text
                  type="primary"
                  @click="toggleMemberRole(row)"
                >{{ row.role === 'ROLE_ADMIN' ? '设为成员' : '设为管理员' }}</el-button>
                <el-button
                  v-if="!row.owner"
                  size="small"
                  text
                  type="danger"
                  @click="askRemoveMember(row)"
                >移除</el-button>
                <template v-if="row.owner">
                  <!-- 「为什么没有移除按钮」这句话必须留着：v2.22.38 加了转交入口，
                       但"负责人不能移除"仍然是事实，撤掉这句等于让人以为按钮被藏了 -->
                  <span class="members__owner-tip">负责人不能移除</span>
                  <el-button
                    v-if="canManageMembers"
                    size="small"
                    text
                    type="warning"
                    @click="openTransferOwner(row)"
                  >转交负责人</el-button>
                </template>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </el-tab-pane>

      <el-tab-pane label="报告" name="reports" lazy>
        <ReportListView />
      </el-tab-pane>
    </el-tabs>

    <!-- v2.13.4：批量导入任务弹窗 -->
    <el-dialog v-model="showImportDialog" title="批量导入任务" width="520px">
      <el-alert type="info" :closable="false" style="margin-bottom: 12px">
        支持 .xlsx / .csv 文件。表头需包含：标题（必填）、类型、优先级、指派人ID、截止日期（YYYY-MM-DD）、故事点、严重性。
        <a href="javascript:void(0)" @click="downloadTemplate">下载模板</a>
      </el-alert>
      <el-upload
        drag
        :auto-upload="false"
        :limit="1"
        :on-change="onFileChange"
        :on-exceed="() => ElMessage.warning('只能上传 1 个文件')"
        accept=".xlsx,.csv"
      >
        <el-icon class="el-icon--upload"><Upload /></el-icon>
        <div class="el-upload__text">将文件拖到此处，或<em>点击上传</em></div>
        <template #tip>
          <div class="el-upload__tip">{{ importFile?.name || '尚未选择文件' }}</div>
        </template>
      </el-upload>
      <template #footer>
        <el-button @click="showImportDialog = false">取消</el-button>
        <el-button type="primary" :loading="importing" @click="doImport">开始导入</el-button>
      </template>
    </el-dialog>

    <IssueDetailDialog
      v-model:visible="showCreateIssue"
      :project-id="projectId"
      :team-id="teamId"
      :columns="columns"
      :initial-assignee-id="assigneePreset"
      @created="afterCreate"
    />

    <EventForm
      v-model:visible="showCreateCalendarEvent"
      :event="null"
      :default-date="new Date()"
      :teams="projectTeams"
      :projects="[{ id: projectId, name: projectName }]"
      @saved="onCalendarEventSaved"
    />
    <!-- 添加成员（v2.22.35）：只列团队成员里还没进这个项目的人 -->
    <el-dialog v-model="showAddMember" title="添加项目成员" width="520px" append-to-body>
      <el-form label-width="88px">
        <el-form-item label="团队成员">
          <el-select v-model="addMemberForm.userId" filterable placeholder="选一个人" style="width: 100%">
            <el-option
              v-for="m in addableTeammates"
              :key="m.userId"
              :label="m.username"
              :value="m.userId"
            />
          </el-select>
          <p v-if="addableTeammates.length === 0" class="members__empty-hint">
            团队里所有人都已经在这个项目里了。要加新的人，先去团队页邀请。
          </p>
        </el-form-item>
        <el-form-item label="角色">
          <el-radio-group v-model="addMemberForm.role">
            <el-radio label="ROLE_MEMBER">成员（能领活）</el-radio>
            <el-radio label="ROLE_ADMIN">项目管理员（能管成员和项目信息）</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showAddMember = false">取消</el-button>
        <el-button type="primary" :loading="addMemberBusy" @click="submitAddMember">添加</el-button>
      </template>
    </el-dialog>

    <!--
      转交项目负责人（v2.22.38）。为什么必须有这个弹窗：删除账号时"他还是项目负责人"是
      **拒绝删除**的理由，而后端原本没有转交项目的接口 —— 那就等于把一个账号永久钉死在"删不掉"。
      一条规则要拒绝，就必须同时给出出路。
    -->
    <el-dialog v-model="showTransferOwner" title="转交项目负责人" width="520px" append-to-body>
      <el-alert type="warning" :closable="false" style="margin-bottom: 12px">
        转交之后，你就是这个项目的普通成员（还在项目里），接手的人成为负责人 + 项目管理员。
      </el-alert>
      <el-form label-width="88px">
        <el-form-item label="接手人">
          <el-select v-model="transferTo" filterable placeholder="从项目成员里选一个人" style="width: 100%">
            <el-option
              v-for="m in transferCandidates"
              :key="m.userId"
              :label="m.username"
              :value="m.userId"
            />
          </el-select>
          <p v-if="transferCandidates.length === 0" class="members__empty-hint">
            项目里还没有别的成员。先把人加进项目，再转交给他。
          </p>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showTransferOwner = false">取消</el-button>
        <el-button type="primary" :loading="transferBusy" @click="submitTransferOwner">确认转交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { wasReported } from '@/api/request'

import { ref, computed, onMounted, nextTick } from "vue"
import { useRoute } from "vue-router"
import { usePanelCharts } from "@/composables/usePanelCharts"
import { getBoard } from "@/api/board"
import {
  getProjectById,
  getProjectMembers,
  addProjectMember,
  removeProjectMember,
  updateProjectMemberRole,
  type ProjectMemberVO,
} from "@/api/project"
// 转交负责人（v2.22.38）：和"账号删除"共用同一个接口，放在 user-admin 里
import { transferProjectOwner } from "@/api/user-admin"
import { getSprints, getBurndown } from "@/api/sprint"
import request from "@/api/request"
import { avatarGradient } from "@/utils/color"
import DeliveryRisks from "@/components/common/DeliveryRisks.vue"
import SkeletonLoader from "@/components/common/SkeletonLoader.vue"
import IssueDetailDialog from "@/components/issue/IssueDetailDialog.vue"
import ProjectBoardView from "./ProjectBoard.vue"
import ReportListView from "./ReportList.vue"
import EventForm from "./EventForm.vue"
import { getMyTeams, getMembers as getTeamMembers } from "@/api/team"
import { useUserStore } from "@/store/user"
import { ElMessage, ElMessageBox } from "element-plus"
import { ArrowLeft, DataLine, Calendar, Plus, Setting, ArrowDown, Upload, Notebook } from "@element-plus/icons-vue"
import { exportIssues, importIssues } from "@/api/dataPort"

const route = useRoute()
const projectId = Number(route.params.id)
const projectName = ref("")
const ownerId = ref<number | null>(null)
const teamId = ref(0)
const columns = ref<any[]>([])
const loading = ref(true)
const activeTab = ref("overview")
const showCreateIssue = ref(false)
const assigneePreset = ref<number>()
function startIssue(userId?: number) {
  assigneePreset.value = userId
  showCreateIssue.value = true
}
function afterCreate() {
  onIssueCreated()
  if (activeTab.value === 'members') void loadProjectMembers()
  else projectMembers.value = []
}
const showCreateCalendarEvent = ref(false)
const projectTeams = ref<{ id: number; name: string }[]>([])

const statusChartRef = ref<HTMLElement>()
const memberChartRef = ref<HTMLElement>()
const progressChartRef = ref<HTMLElement>()  // 燃尽图 DOM 节点
const { createChart, disposeCharts } = usePanelCharts()
const overviewFailed = ref(false)
const pendingReviews = ref<number[]>([])
const burnFailed = ref(false)
const burnLoading = ref(false)
let loadSequence = 0

const recentActivities = ref<any[]>([])
const activeSprint = ref<any>(null)
const burndownData = ref<any>(null)

function typeLabel(t: string) {
  return ({ STORY: '故事', TASK: '任务', BUG: '缺陷' } as Record<string,string>)[t] || '工作项'
}

const allIssues = computed(() => {
  const issues: any[] = []
  columns.value.forEach((c: any) => c.issues?.forEach((i: any) => issues.push(i)))
  return issues
})

const statusCount = computed(() => {
  const count = { TODO: 0, IN_PROGRESS: 0, DONE: 0 }
  allIssues.value.forEach((i: any) => {
    if (count[i.status as keyof typeof count] !== undefined) count[i.status as keyof typeof count]++
  })
  return count
})

const completionRate = computed(() => {
  const total = allIssues.value.length
  if (total === 0) return 0
  return Math.round((statusCount.value.DONE / total) * 100)
})

const memberData = computed(() => {
  const map: Record<string, number> = Object.create(null)
  allIssues.value.forEach((i: any) => {
    const name = i.assigneeName || "未指派"
    map[name] = (map[name] || 0) + 1
  })
  return Object.entries(map)
    .map(([name, count]) => ({ name, count }))
    .sort((a, b) => b.count - a.count)
})

function localDay(offset = 0) {
  const date = new Date()
  date.setDate(date.getDate() + offset)
  return [date.getFullYear(), String(date.getMonth()+1).padStart(2,'0'), String(date.getDate()).padStart(2,'0')].join('-')
}
const today = ref(localDay())
const dueFilter = ref('all')
const dueGroups = computed(() => {
  const limit = localDay(3)
  const items = allIssues.value.filter(i => i.status !== 'DONE' && i.dueDate && i.dueDate <= limit)
    .sort((a,b) => a.dueDate.localeCompare(b.dueDate))
  return [
    { key:'all', label:'全部', items },
    { key:'late', label:'已逾期', items:items.filter(i => i.dueDate < today.value) },
    { key:'soon', label:'今天至三天后', items:items.filter(i => i.dueDate >= today.value) },
  ]
})
const upcomingTasks = computed(() => dueGroups.value.find(g => g.key === dueFilter.value)?.items || [])

function memberCompletionPct(name: string): number {
  const total = allIssues.value.filter((i: any) => (i.assigneeName || "未指派") === name).length
  if (total === 0) return 0
  const done = allIssues.value.filter((i: any) => (i.assigneeName || "未指派") === name && i.status === "DONE").length
  return Math.round((done / total) * 100)
}

function progressColor(pct: number) {
  if (pct >= 60) return '#10b981'
  if (pct >= 30) return '#f59e0b'
  return '#ef4444'
}

async function fetchActiveSprintBurndown() {
  const seq = loadSequence
  activeSprint.value = null
  burnLoading.value = true
  burnFailed.value = false
  burndownData.value = null
  try {
    const res = await getSprints(projectId)
    if (seq !== loadSequence) return
    const active = (res.data || []).find((s:any) => s.status === 'ACTIVE')
    activeSprint.value = active || null
    if (active) {
      const bd = await getBurndown(active.id)
      if (seq === loadSequence) burndownData.value = bd.data
    }
  } catch {
    if (seq === loadSequence) burnFailed.value = true
  } finally {
    if (seq === loadSequence) burnLoading.value = false
  }
  await nextTick()
  if (seq === loadSequence && activeTab.value === 'overview') renderProgressChart()
}

/** Sprint 燃尽图 — 理想线 vs 实际线 */
function renderProgressChart() {
  if (!progressChartRef.value || !burndownData.value) return
  const points = burndownData.value.points || []
  if (points.length === 0) return
  const c = createChart(progressChartRef.value)
  const dates = points.map((p: any) => p.date.slice(5))
  const ideal = points.map((p: any) => p.idealRemaining)
  const actual = points.map((p: any) => p.actualRemaining)
  c.setOption({
    grid: { left: 36, right: 12, top: 26, bottom: 28 },
    tooltip: { trigger: 'axis' },
    legend: { top: 0, right: 0, itemWidth: 10, itemHeight: 8, textStyle: { fontSize: 11 } },
    xAxis: {
      type: 'category', data: dates, boundaryGap: false,
      axisLine: { lineStyle: { color: '#e2e8f0' } },
      axisLabel: { color: '#94a3b8', fontSize: 10 },
      axisTick: { show: false },
    },
    yAxis: {
      type: 'value', name: '点', nameTextStyle: { color: '#94a3b8', fontSize: 10 },
      axisLine: { show: false }, axisTick: { show: false },
      axisLabel: { color: '#94a3b8', fontSize: 10 },
      splitLine: { lineStyle: { color: '#f1f5f9', type: 'dashed' } },
    },
    series: [
      {
        name: '理想剩余', type: 'line', data: ideal, smooth: false,
        symbol: 'circle', symbolSize: 4,
        lineStyle: { color: '#94a3b8', width: 1.2, type: 'dashed' },
        itemStyle: { color: '#94a3b8' },
        z: 1,
      },
      {
        name: '实际剩余', type: 'line', data: actual, smooth: true,
        symbol: 'circle', symbolSize: 5,
        lineStyle: { color: '#4f46e5', width: 2 },
        itemStyle: { color: '#4f46e5' },
        areaStyle: { color: 'rgba(79,70,229,0.08)' },
        z: 2,
      },
    ],
  })
}

async function fetchData() {
  const seq = ++loadSequence
  disposeCharts()
  overviewFailed.value = false
  today.value = localDay()
  loading.value = true
  try {
    const [boardRes, projRes, dashRes] = await Promise.all([
      getBoard(projectId),
      getProjectById(projectId),
      request.get("/dashboard"),
    ])
    if (seq !== loadSequence) return
    pendingReviews.value = boardRes.data?.pendingReviewIssueIds || []
    columns.value = boardRes.data?.columns || []
    projectName.value = projRes.data?.name || ""
    teamId.value = projRes.data?.teamId || 0
    ownerId.value = projRes.data?.ownerId ?? null
    recentActivities.value = (dashRes.data?.recentActivities || []).slice(0, 6)
  } catch {
    if (seq === loadSequence) overviewFailed.value = true
    return
  } finally {
    if (seq === loadSequence) loading.value = false
  }
  void fetchActiveSprintBurndown()
}

function renderCharts() {
  if (activeTab.value !== "overview") return
  disposeCharts()
  renderProgressChart()
  if (!statusChartRef.value) return
  const c1 = createChart(statusChartRef.value)
  c1.setOption({
    title: { text: completionRate.value + '%', subtext: '完成率', left:'center', top:'32%', itemGap:3,
      textStyle:{ color:getComputedStyle(statusChartRef.value).getPropertyValue('--text-primary').trim(),fontSize:23 },
      subtextStyle:{fontSize:12,color:'#81918d'} },
    tooltip: { trigger: "item", formatter: '{b}: {c} ({d}%)' },
    legend: { bottom: 0, itemWidth: 9, itemHeight: 9, textStyle: { fontSize: 12, color: '#728680' },
      formatter: (name:string) => name + ' ' + ({'待办':statusCount.value.TODO,'进行中':statusCount.value.IN_PROGRESS,'已完成':statusCount.value.DONE} as Record<string,number>)[name] },
    series: [{
      type: "pie",
      radius: ["48%", "72%"],
      center: ["50%", "44%"],
      padAngle: 3,
      itemStyle: { borderRadius: 6 },
      data: [
        { name: "待办", value: statusCount.value.TODO, itemStyle: { color: "#8798a6" } },
        { name: "进行中", value: statusCount.value.IN_PROGRESS, itemStyle: { color: "#f59e0b" } },
        { name: "已完成", value: statusCount.value.DONE, itemStyle: { color: "#10b981" } },
      ],
      label: { show:false },
      emphasis: { scaleSize: 8 },
    }],
  })

  if (memberData.value.length > 0 && memberChartRef.value) {
    const c2 = createChart(memberChartRef.value)
    c2.setOption({
      tooltip: { trigger: "axis" },
      grid: { left: 70, right: 16, top: 8, bottom: 20 },
      xAxis: { type: "value", minInterval: 1, axisLabel: { fontSize: 10, color: '#94a3b8' }, splitLine: { lineStyle: { color: '#f1f5f9' } } },
      yAxis: {
        type: "category",
        data: memberData.value.map((m: any) => m.name).reverse(),
        axisLabel: { fontSize: 11, color: '#64748b', width:60, overflow:"truncate" },
        axisLine: { show: false },
        axisTick: { show: false },
      },
      series: [{
        type: "bar",
        data: memberData.value.map((m: any) => m.count).reverse(),
        itemStyle: {
          color: "#168a80",
          borderRadius: [0, 6, 6, 0],
        },
        barWidth: 16,
      }],
    })
  }
}

// ═══════════════════════════════════════════════════════════════════
// 项目成员（v2.22.35）
//
// 这一块以前在界面上完全不存在：`project_members` 表里有数据、api 里有个没人调用的
// addProjectMember，但用户看不见"这个项目里有谁"，也没法把谁请出去。
// 现在的语义（文案里也照着说，别让用户猜）：
//   · 成员名单 = 能被指派的人。移除之后他仍在团队里，只是不能再接这个项目的活。
//   · 他手上还有未完成工作项时，移除会被后端拒绝（409，带数量）；
//     确认"强制移除"才继续，那些工作项会变成「未指派」。
//   · 项目负责人不能移除、不能降级 —— 要换负责人得走「转交项目」。
// ═══════════════════════════════════════════════════════════════════
const userStore = useUserStore()
const projectMembers = ref<ProjectMemberVO[]>([])
const membersLoading = ref(false)
const teamMembers = ref<any[]>([])
const showAddMember = ref(false)
const addMemberBusy = ref(false)
const addMemberForm = ref<{ userId: number | null; role: string }>({ userId: null, role: "ROLE_MEMBER" })

// 转交负责人（v2.22.38）
const showTransferOwner = ref(false)
const transferBusy = ref(false)
const transferTo = ref<number | null>(null)
/** 接手人必须**已经在这个项目里** —— 转给不在成员表里的人，等于造出一个打不开项目的负责人 */
const transferCandidates = computed(() =>
  projectMembers.value.filter((m) => m.userId !== ownerId.value)
)

function openTransferOwner(row: ProjectMemberVO) {
  transferTo.value = null
  showTransferOwner.value = true
  // row 只用来"确认点的是负责人"，实际候选从成员名单里算
  if (!row.owner) ElMessage.warning("这一行不是负责人")
}

async function submitTransferOwner() {
  if (!transferTo.value) {
    ElMessage.warning("先选一个接手的人")
    return
  }
  const who = projectMembers.value.find((m) => m.userId === transferTo.value)?.username || ""
  try {
    await ElMessageBox.confirm(
      `确认把项目负责人转交给「${who}」吗？他会成为负责人 + 项目管理员，你变成普通成员。`,
      "转交负责人",
      { type: "warning", confirmButtonText: "转交", cancelButtonText: "再想想" }
    )
  } catch {
    return
  }
  transferBusy.value = true
  try {
    const res = await transferProjectOwner(Number(projectId), transferTo.value)
    ElMessage.success((res as any).message || "已转交")
    showTransferOwner.value = false
    await loadProjectMembers()
    fetchData().then(() => nextTick(renderCharts))
  } catch (e: any) {
    if (!e?.mimoHandled) ElMessage.error(e?.response?.data?.message || "转交失败")
  } finally {
    transferBusy.value = false
  }
}

/** 能不能管成员：系统管理员 / 项目负责人 / 项目管理员 / 团队管理员（和后端 isProjectAdmin 同口径）。 */
const canManageMembers = computed(() => {
  const me = userStore.userInfo?.id
  if (!me) return false
  if (userStore.userInfo?.role === "ROLE_ADMIN") return true
  if (ownerId.value === me) return true
  const mine = projectMembers.value.find((m) => m.userId === me)
  if (mine?.role === "ROLE_ADMIN") return true
  return teamMembers.value.some((m: any) => m.userId === me && m.role === "ROLE_ADMIN")
})

/** 可添加的人：团队成员里还没进这个项目的 */
const addableTeammates = computed(() => {
  const inProject = new Set(projectMembers.value.map((m) => m.userId))
  return teamMembers.value.filter((m: any) => !inProject.has(m.userId))
})

async function loadProjectMembers() {
  membersLoading.value = true
  try {
    const [res, teamRes] = await Promise.all([
      getProjectMembers(Number(projectId)),
      teamId.value ? getTeamMembers(teamId.value).catch(() => null) : Promise.resolve(null),
    ])
    projectMembers.value = (res.data as any) || []
    if (teamRes) teamMembers.value = (teamRes.data as any) || []
  } catch {
    projectMembers.value = []
  } finally {
    membersLoading.value = false
  }
}

function openAddMember() {
  addMemberForm.value = { userId: null, role: "ROLE_MEMBER" }
  showAddMember.value = true
}

async function submitAddMember() {
  if (!addMemberForm.value.userId) {
    ElMessage.warning("先选一个团队成员")
    return
  }
  addMemberBusy.value = true
  try {
    await addProjectMember(Number(projectId), addMemberForm.value.userId, addMemberForm.value.role)
    ElMessage.success("已加入项目，他也收到了一条通知")
    showAddMember.value = false
    await loadProjectMembers()
  } catch (e: any) {
    if (!e?.mimoHandled) ElMessage.error(e?.response?.data?.message || "添加失败")
  } finally {
    addMemberBusy.value = false
  }
}

async function toggleMemberRole(row: ProjectMemberVO) {
  const next = row.role === "ROLE_ADMIN" ? "ROLE_MEMBER" : "ROLE_ADMIN"
  const what = next === "ROLE_ADMIN" ? "项目管理员" : "普通成员"
  try {
    await updateProjectMemberRole(Number(projectId), row.userId, next)
    ElMessage.success(`已把「${row.username}」设为${what}`)
    await loadProjectMembers()
  } catch (e: any) {
    if (!e?.mimoHandled) ElMessage.error(e?.response?.data?.message || "改角色失败")
  }
}

/**
 * 移除成员：先普通移除。后端因为他手上有未完成工作项而拒绝时（409），
 * 用他给的数字问一句"要不要强制"，确认后带 force 再来一次 ——
 * 这样"要动别人的活"这件事一定会经过用户点头。
 */
async function askRemoveMember(row: ProjectMemberVO) {
  const busy = row.openIssueCount > 0
  try {
    await ElMessageBox.confirm(
      busy
        ? `「${row.username}」手上还有 ${row.openIssueCount} 个未完成工作项。移除后这些工作项会变成「未指派」。确定吗？`
        : `确定把「${row.username}」移出这个项目吗？他仍在团队里，只是不能再接这个项目的活。`,
      "移除项目成员",
      { type: "warning", confirmButtonText: busy ? "强制移除" : "移除", cancelButtonText: "再想想" }
    )
  } catch {
    return
  }
  try {
    const res = await removeProjectMember(Number(projectId), row.userId, busy)
    const unassigned = (res.data as any)?.unassignedCount ?? 0
    ElMessage.success(
      unassigned > 0 ? `已移除，${unassigned} 个工作项改为未指派` : `已移除「${row.username}」`
    )
    await loadProjectMembers()
    fetchData().then(() => nextTick(renderCharts))
  } catch (e: any) {
    // 409 是"他手上还有活"—— 把服务端那句话原样给用户，别自己编一句
    const msg = e?.response?.data?.message
    if (!e?.mimoHandled) ElMessage.error(msg || "移除失败")
  }
}

function formatTime(value?: string) {
  if (!value) return "—"
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return String(value)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")} ${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}`
}

function onTabChange(name: string | number) {
  if (name === "overview") nextTick(renderCharts)
  // 成员页签懒加载：进这个页签才去拉名单（别的页签不该为它付一次请求）
  if (name === "members" && projectMembers.value.length === 0) loadProjectMembers()
}

function onIssueCreated() { fetchData().then(() => nextTick(renderCharts)) }
function onCalendarEventSaved() { ElMessage.success('日程已创建，可在日历中查看') }

// v2.13.4：数据导入导出
const showImportDialog = ref(false)
const importing = ref(false)
const importFile = ref<File | null>(null)

async function onExport(format: 'xlsx' | 'csv' | 'json') {
  try {
    // v2.22.34：exportIssues 现在返回真实落地的文件名（以前什么都不返回，文件也没真的下下来）
    const name = await exportIssues(Number(projectId), format)
    ElMessage.success(`已导出 ${name}`)
  } catch (e: any) {
    // 拦截器已经弹过一句带服务端原话的提示（e.mimoHandled），这里不再重复第二句
    if (!e?.mimoHandled) ElMessage.error('导出失败：' + (e?.message || '未知原因'))
  }
}

function onFileChange(file: any) {
  importFile.value = file.raw
}

function downloadTemplate() {
  const csv = '\uFEFF标题,类型,优先级,指派人ID,截止日期,故事点,严重性\n示例任务,TASK,MEDIUM,,2026-09-01,5,'
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' })
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = 'issues-template.csv'
  a.click()
  URL.revokeObjectURL(a.href)
}

async function doImport() {
  if (!importFile.value) {
    ElMessage.warning('请先选择文件')
    return
  }
  importing.value = true
  try {
    const res = await importIssues(Number(projectId), importFile.value)
    const d = res.data || res
    ElMessage.success(`导入完成：成功 ${d.success} 条，失败 ${d.failed} 条（共 ${d.total} 条）`)
    if (d.failed > 0 && d.errors?.length) {
      console.warn('导入失败详情：', d.errors)
    }
    showImportDialog.value = false
    importFile.value = null
    onIssueCreated()
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error('导入失败：' + (e?.message || ''))
  } finally {
    importing.value = false
  }
}

onMounted(() => {
  fetchData().then(() => nextTick(renderCharts))
  getMyTeams().then(res => { projectTeams.value = res.data || [] }).catch(() => {})
})
</script>

<style scoped lang="scss">
.overview {
  &__hero {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 20px;
    gap: 16px;
    flex-wrap: wrap;
  }

  &__hero-left {
    display: flex;
    align-items: center;
    gap: 14px;
  }

  &__hero-actions {
    display: flex;
    gap: 8px;
  }

  &__back { color: var(--text-secondary); }

  &__project-avatar {
    width: 48px;
    height: 48px;
    border-radius: 13px;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #fff;
    font-weight: 800;
    font-size: 20px;
    flex-shrink: 0;
  }

  &__title {
    font-size: 22px;
    font-weight: 800;
    letter-spacing: -0.3px;
    color: var(--text-primary);
  }

  &__subtitle {
    font-size: 13px;
    color: var(--text-secondary);
    margin-top: 2px;
  }

  &__tabs { margin-top: 4px; }

  &__loading { padding: 16px 0; }

  &__stats {
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    gap: 14px;
    margin-bottom: 16px;
  }

  &__grid {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 14px;
  }
}

/* ═══════════════════════════════════════════════════════════════════
   项目成员（v2.22.35）
   只用主题 token，不写字面色值 —— 暗色/亮色两套主题都得能看。
   ═══════════════════════════════════════════════════════════════════ */
.members {
  display: flex;
  flex-direction: column;
  gap: 14px;

  &__head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 16px;
    flex-wrap: wrap;
  }

  &__title {
    font-size: 15px;
    font-weight: 700;
    color: var(--text-primary);
    display: flex;
    align-items: center;
    gap: 8px;
  }

  &__count {
    font-size: 12px;
    font-weight: 600;
    color: var(--text-secondary);
    background: var(--bg-hover);
    border-radius: 999px;
    padding: 1px 9px;
  }

  &__hint {
    margin-top: 6px;
    font-size: 12px;
    line-height: 1.6;
    color: var(--text-secondary);
    max-width: 640px;
  }

  &__readonly {
    font-size: 12px;
    line-height: 1.6;
    color: var(--text-secondary);
    background: var(--bg-hover);
    border: 1px solid var(--border-color);
    border-radius: var(--border-radius);
    padding: 8px 12px;
  }

  &__loading { padding: 12px 0; }

  &__table { width: 100%; }

  &__who {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
  }

  &__avatar {
    width: 26px;
    height: 26px;
    border-radius: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #fff;
    font-size: 12px;
    font-weight: 700;
    flex-shrink: 0;
  }

  &__name {
    font-size: 13px;
    font-weight: 600;
    color: var(--text-primary);
  }

  &__open {
    font-size: 13px;
    font-weight: 600;
    color: var(--text-secondary);
    font-variant-numeric: tabular-nums;

    &--busy { color: var(--color-warning); }
  }

  &__owner-tip {
    font-size: 12px;
    color: var(--text-secondary);
  }

  &__empty-hint {
    margin-top: 6px;
    font-size: 12px;
    color: var(--text-secondary);
  }
}

.ov-card {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-lg);
  padding: 16px 18px;
  box-shadow: var(--shadow-sm);
  transition: box-shadow var(--transition-normal);

  &:hover { box-shadow: var(--shadow-md); }

  &--wide { grid-column: 1 / -1; }

  &__header {
    display: flex;
    align-items: center;
    gap: 10px;
    font-size: 14px;
    font-weight: 700;
    color: var(--text-primary);
    margin-bottom: 12px;
  }

  &__header-icon {
    width: 32px;
    height: 32px;
    border-radius: 8px;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 16px;
  }

  &__badge {
    margin-left: auto;
    font-size: 12px;
    font-weight: 600;
    color: var(--color-primary);
    background: rgba(99,102,241,0.1);
    padding: 3px 10px;
    border-radius: 8px;
  }

  &__chart {
    width: 100%;
    height: 220px;

    &--sm { height: 140px; }
  }

  &__empty {
    text-align: center;
    padding: 32px 16px;
    color: var(--text-secondary);
    font-size: 13px;
  }

  &__list { max-height: 240px; overflow-y: auto; }
}

.ov-task {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 0;
  border-bottom: 1px solid var(--border-color-light);
  cursor: pointer;
  font-size: 13px;
  transition: background var(--transition-fast);

  &:last-child { border-bottom: none; }
  &:hover { color: var(--color-primary); }

  &--overdue .ov-task__due { color: var(--color-danger); font-weight: 700; }

  &__type { font-size: 14px; flex-shrink: 0; }
  &__key { font-size: 12px; color: var(--text-secondary); font-family: monospace; flex-shrink: 0; }
  &__title { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  &__due { font-size: 12px; color: var(--text-secondary); flex-shrink: 0; }
}

.ov-member-list {
  margin-top: 8px;
  max-height: 140px;
  overflow-y: auto;
}

.ov-member-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 0;
  font-size: 12px;

  &__avatar {
    width: 24px;
    height: 24px;
    border-radius: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #fff;
    font-size: 12px;
    font-weight: 700;
    flex-shrink: 0;
  }

  &__name {
    width: 56px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    font-weight: 500;
  }

  &__count {
    color: var(--text-secondary);
    flex-shrink: 0;
    width: 36px;
  }
}

.ov-activity-list { max-height: 260px; overflow-y: auto; }

.ov-activity-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 10px 0;
  border-bottom: 1px solid var(--border-color-light);

  &:last-child { border-bottom: none; }

  &__avatar {
    width: 32px;
    height: 32px;
    border-radius: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #fff;
    font-size: 13px;
    font-weight: 700;
    flex-shrink: 0;
  }

  &__text {
    font-size: 13px;
    color: var(--text-regular);
    line-height: 1.5;
    strong { color: var(--text-primary); }
  }

  &__time {
    font-size: 12px;
    color: var(--text-placeholder);
    margin-top: 3px;
  }
}

@media (max-width: 1024px) {
  .overview__stats { grid-template-columns: repeat(2, 1fr); }
  .overview__grid { grid-template-columns: 1fr; }
}

.ov-card { min-width:0 }
.due-filter { display:flex; flex-wrap:wrap; gap:6px; margin-bottom:8px }
.due-filter button { background:var(--bg-subtle); color:var(--text-regular); border:0; font-size:12px; padding:7px 9px; border-radius:8px; cursor:pointer }
.due-filter button[aria-pressed=true] { color:white; background:var(--el-color-primary) }
.ov-task { color:var(--text-primary); text-decoration:none }
.ov-task__type { font-size:12px; color:var(--el-color-primary); font-weight:600 }
@media(max-width:740px) {
  .overview__hero,.overview__hero-actions { flex-wrap:wrap; gap:8px }
  .overview__hero-actions .el-button { margin:0 }
  .overview__hero-left { gap:8px; min-width:0 }
  .overview__title { font-size:18px; overflow-wrap:anywhere }
  .overview__project-avatar { width:36px; height:36px }
  .stat-pill { padding:12px 9px; gap:8px; min-width:0 }
  .stat-pill__icon { width:30px; height:30px }
  .stat-pill__value { font-size:22px; overflow-wrap:anywhere }
  .overview__stats { gap:8px; grid-template-columns:repeat(2,minmax(0,1fr)) }
  .ov-task { display:grid; grid-template-columns:auto 1fr auto }
  .ov-task__title { grid-row:2; grid-column:1/-1; white-space:normal; overflow-wrap:anywhere }
}
</style>
