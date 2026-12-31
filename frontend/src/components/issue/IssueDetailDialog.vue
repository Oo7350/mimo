<template>
  <el-dialog
    :model-value="visible"
    @update:model-value="$emit('update:visible', $event)"
    :title="dialogTitle"
    width="780px"
    :close-on-click-modal="false"
    @opened="!isEdit && titleInput?.focus()"
    :show-close="!loading && !createdId"
    :close-on-press-escape="!loading && !createdId"
    destroy-on-close
    class="issue-dialog"
  >
    <!--
      「下一步」条：这个工作项现在处在链路哪一段、下一步该点哪里。
      以前这条链路全靠人记住 —— 验收在 Tab 6、状态在 Tab 1 的下拉框、报告在项目菜单里，
      做完一件事之后界面上没有任何地方告诉你"然后呢"。这里把四段串起来并给出唯一的主动作。
    -->
    <div
      v-if="isEdit && form.id && !detailFailed && reviewState === 'ready'"
      class="next-step"
      :class="'next-step--' + nextStep.tone"
    >
      <div class="next-step__rail">
        <span
          v-for="node in chain"
          :key="node.key"
          class="next-step__node"
          :class="{ 'is-done': node.done, 'is-active': node.active }"
        >
          {{ node.label }}

        </span>
      </div>
      <div class="next-step__body">
        <div class="next-step__title">{{ nextStep.title }}</div>
        <div class="next-step__desc">{{ nextStep.desc }}</div>
      </div>
      <div class="next-step__actions">
        <el-button
          v-if="nextStep.primary"
          type="primary"
          size="small"
          :loading="loading"
          @click="nextStep.primary.action()"
        >{{ nextStep.primary.label }}</el-button>
        <el-button v-if="nextStep.tone === 'done'" size="small" :disabled="loading" @click="goReports(true)">起草报告</el-button>
        <el-button
          v-if="nextStep.secondary"
          size="small"
          plain
          @click="nextStep.secondary.action()"
        >{{ nextStep.secondary.label }}</el-button>
      </div>
    </div>

    <el-alert v-else-if="isEdit && form.id && !detailFailed && reviewState === 'error'" type="error" :closable="false">
      验收记录加载失败，暂时无法判断下一步。
      <el-button link type="primary" @click="reviewPanelRef?.reload()">重试</el-button>
    </el-alert>
    <!--
      死锁提示：验收人必须是团队成员、且不能是提交人。单人团队里，提交人自己就是
      owner/报告人，唯一"能验收"的只剩自己 —— 任务会永远停在待验收。
      与其让人对着"待验收"发呆，不如直接说明白并给个入口。
    -->
    <el-alert
      v-if="isEdit && noOtherReviewer"
      class="next-step-blocked"
      type="warning"
      :closable="false"
      show-icon
      title="这个任务卡在验收，但团队里除你之外没有别人"
    >
      <div class="next-step-blocked__body">
        <span>验收需要一名团队成员来做（且不能是提交人）。现在团队里只有你自己，自己验收不了自己。</span>
        <el-button size="small" type="primary" @click="goTeamMembers">去邀请成员</el-button>
      </div>
    </el-alert>

    <el-alert v-if="syncError" type="error" :closable="false">
      协作更新读取失败，已保留当前内容。
      <el-button link type="primary" @click="syncRemote('RECONNECTED')">重试同步</el-button>
    </el-alert>
    <el-alert v-else-if="remoteDraft && changedKeys.length" type="warning" :closable="false">
      其他成员更新了工作项。已保留你正在编辑的字段，提交前请核对版本与变更。
    </el-alert>
    <el-alert v-if="isEdit && detailFailed" type="error" :closable="false">
      工作项加载失败 <el-button type="primary" link @click="openDetail">重新加载</el-button>
    </el-alert>
    <el-skeleton v-else-if="isEdit && !form.id" animated :rows="5" />
    <el-tabs v-else ref="tabsRef" v-model="activeTab" class="issue-dialog__tabs" :class="{ 'single-pane': !isEdit }">
      <!-- Tab 1: Type-specific form -->
      <el-tab-pane :label="tab1Label" name="basic">
        <el-form :key="draftNumber" @paste="pasteFiles" :inert="loading || !!createdId" :model="form" label-position="top">
          <div v-if="!isEdit && draftNumber" role="status" class="continue-note">
            已创建 {{ draftNumber }} 条，沿用类型、指派人和迭代
          </div>
          <!-- Type selector (only in create mode, or auto-set) -->
          <div v-if="!isEdit" class="issue-dialog__type-select">
            <el-radio-group v-model="form.type" size="default">
              <el-radio-button value="STORY">
                <el-icon><Notebook /></el-icon> 故事
              </el-radio-button>
              <el-radio-button value="TASK">
                <el-icon><Check /></el-icon> 任务
              </el-radio-button>
              <el-radio-button value="BUG">
                <el-icon><WarningFilled /></el-icon> 缺陷
              </el-radio-button>
            </el-radio-group>
          </div>

          <!-- Title + Priority (common across all types) -->
          <el-form-item label="标题" required>
            <el-input ref="titleInput" v-model="form.title" :placeholder="titlePlaceholder" />
          </el-form-item>

          <div v-if="!isEdit" class="issue-placement">
            <strong>所属迭代</strong>
            <span v-if="targetSprint">{{ targetSprint.name }}</span>
            <el-button v-else-if="sprintError" link type="primary" @click="fetchSprints">迭代加载失败，重试</el-button>
            <el-select v-else v-model="form.sprintId" filterable clearable :value-on-clear="null"
              :loading="sprintBusy" aria-label="所属迭代" placeholder="暂不安排 · Backlog">
              <el-option v-for="s in sprintOptions" :key="s.id" :value="s.id"
                :label="s.name + (s.status === 'ACTIVE' ? ' · 进行中' : ' · 规划中')" />
            </el-select>
            <small v-if="form.sprintId">加入后，修改需求字段需提交变更审批。</small>
          </div>

          <div v-show="!compactTask" class="issue-fields">
            <div>
              <el-form-item label="优先级">
                <div style="display: flex; gap: 8px; align-items: center; width:100%">
                  <el-select v-model="form.priority" style="flex: 1; min-width: 92px">
                    <el-option label="最高" value="HIGHEST" />
                    <el-option label="高" value="HIGH" />
                    <el-option label="中" value="MEDIUM" />
                    <el-option label="低" value="LOW" />
                    <el-option label="最低" value="LOWEST" />
                  </el-select>
                  <el-button
                    size="small"
                    :loading="analyzingPriority"
                    :disabled="!form.title?.trim()"
                    @click="handleAnalyzePriority"
                    style="white-space: nowrap"
                  >AI分析</el-button>
                </div>
                <div v-if="aiPriority" class="ai-priority-card">
                  <div class="ai-priority-card__header">
                    <span>AI 建议优先级</span>
                    <el-tag :type="priorityTagType(aiPriority.priority)" size="small">
                      {{ priorityLabel(aiPriority.priority) }}
                    </el-tag>
                  </div>
                  <div class="ai-priority-card__reason">{{ aiPriority.reason }}</div>
                  <el-button size="small" type="primary" @click="acceptPriority">采纳</el-button>
                </div>
              </el-form-item>
            </div>
            <!-- Status (edit mode) — STORY/TASK 用通用 status，BUG 用 bugStatus -->
            <div v-if="isEdit">
              <el-form-item v-if="form.type !== 'BUG'" label="状态">
                <el-select v-model="form.status" style="width: 100%" @change="onStatusChange">
                  <el-option label="待办" value="TODO" />
                  <el-option label="进行中" value="IN_PROGRESS" />
                  <el-option label="已完成" value="DONE" />
                </el-select>
              </el-form-item>
              <el-form-item v-else label="看板列位置">
                <el-select v-model="form.status" style="width: 100%" @change="onStatusChange">
                  <el-option label="待办" value="TODO" />
                  <el-option label="进行中" value="IN_PROGRESS" />
                  <el-option label="已完成" value="DONE" />
                </el-select>
                <div style="color: var(--text-secondary); font-size: 12px; margin-top: 4px">
                  拖拽卡片到不同列也可自动切换状态
                </div>
              </el-form-item>
            </div>
          </div>

          <!-- Type-specific form fields -->
          <div v-if="isEdit && changeGoverned" class="issue-policy">
            <span>已排入迭代，修改需求需审批。状态和负责人可直接调整。</span>
            <el-button text type="primary" @click="requestChange">{{ versionPanelRef?.hasPending ? '查看待审申请' : '去申请变更' }}</el-button>
          </div>
          <StoryDialog
            v-if="form.type === 'STORY'"
            :form="form"
            :members="members"
            :is-edit="isEdit"
            @ac-add="onAcAdd"
            @ac-toggle="onAcToggle"
            @ac-remove="onAcRemove"
          />
          <BugDialog
            v-else-if="form.type === 'BUG'"
            ref="bugFormRef"
            :form="form"
            :members="members"
            :is-edit="isEdit"
          />
          <TaskDialog
            v-else
            :compact="compactTask"
            :self-id="!isEdit && members.some(m => m.userId === currentUserId) ? currentUserId : undefined"
            :form="form"
            :members="members"
            :stories="stories"
          />

          <section v-if="!isEdit" class="file-zone" @dragover.prevent @drop.prevent="addFiles($event.dataTransfer?.files)">
            <header><strong>图片与附件 · {{ pendingFiles.length }}/9</strong>
              <el-button size="small" :disabled="pendingFiles.length >= 9" @click="picker?.click()">选择文件</el-button>
            </header>
            <input ref="picker" type="file" multiple hidden @change="pickFiles">
            <small>拖入文件或在表单中粘贴截图 · 每个最多 10 MB，提交前请遮挡敏感信息</small>
            <div v-for="(file,i) in pendingFiles" :key="i">
              <span>{{ file.name }} · {{ formatSize(file.size) }}</span>
              <el-button link type="danger" @click="pendingFiles.splice(i,1)">移除</el-button>
            </div>
          </section>
          <!-- AI 润色描述：三种类型的描述都绑在 form.description 上，统一放这里一份就够 -->
          <el-button v-if="compactTask" type="primary" text bg @click="expandedCreate = true">
            更多选项 · 优先级、故事点、标签、AI 与排期
          </el-button>
          <div v-show="!compactTask" class="issue-dialog__ai-polish">
            <el-button
              size="small"
              :loading="polishing"
              :disabled="!form.description?.trim()"
              @click="handlePolish"
            >
              <el-icon><MagicStick /></el-icon> AI 润色描述
            </el-button>
            <span class="issue-dialog__ai-polish-hint">把草稿整理成正式表述，应用前可先预览</span>
          </div>
          <div v-if="polishedText" class="ai-polish-preview">
            <div class="ai-polish-preview__header">AI 润色结果</div>
            <div class="ai-polish-preview__body">{{ polishedText }}</div>
            <div class="ai-polish-preview__actions">
              <el-button size="small" @click="polishedText = ''">取消</el-button>
              <el-button size="small" type="primary" @click="applyPolish">应用到描述</el-button>
            </div>
          </div>

          <!-- 甘特图字段 — v2.9.3 -->
          <div v-show="!compactTask" class="issue-dialog__gantt-fields">
            <button type="button" class="issue-dialog__gantt-title" :aria-expanded="scheduleOpen" @click="scheduleOpen = !scheduleOpen">
              <el-icon><DataLine /></el-icon>
              <span>排期与依赖</span>
              <span class="schedule-summary">{{ scheduleSummary }}</span>
              <span>{{ scheduleOpen ? '收起' : '展开' }}</span>
            </button>
            <div v-show="scheduleOpen" class="issue-dialog__gantt-row">
              <el-form-item label="排期起">
                <el-date-picker v-model="form.planStartDate" type="date" placeholder="计划开始" value-format="YYYY-MM-DD" style="width: 100%" />
              </el-form-item>
              <el-form-item label="排期止">
                <el-date-picker v-model="form.planEndDate" type="date" placeholder="计划结束" value-format="YYYY-MM-DD" style="width: 100%" />
              </el-form-item>
              <el-form-item label="前置任务">
                <el-input v-model="form.dependencies" placeholder="如 1,5,8 (逗号分隔)" maxlength="200" />
              </el-form-item>
            </div>
          </div>
        </el-form>
      </el-tab-pane>

      <!-- Tab 2: Attachments (edit mode) -->
      <el-tab-pane v-if="isEdit && issueId" label="附件" name="attachments">
        <div class="issue-dialog__attachments">
          <div class="issue-dialog__attachments-header">
            <span class="issue-dialog__attachments-title">附件</span>
            <input ref="fileInput" type="file" style="display: none" @change="onFileChange" />
            <el-button size="small" type="primary" text :disabled="attachmentsLoading" @click="($refs.fileInput as HTMLInputElement)?.click()">
              <el-icon><Upload /></el-icon> 上传附件
            </el-button>
          </div>
          <el-skeleton v-if="attachmentsLoading" animated :rows="2" />
          <el-alert v-else-if="attachmentsFailed" type="error" :closable="false">
            附件加载失败 <el-button link type="primary" @click="fetchAttachments">重试</el-button>
          </el-alert>
          <div v-else-if="attachments.length === 0" class="issue-dialog__attachments-empty">暂无附件</div>
          <div v-for="att in attachments" :key="att.id" class="issue-dialog__attachment-item">
            <div class="issue-dialog__attachment-info">
              <el-icon><Document /></el-icon>
              <div>
                <div class="issue-dialog__attachment-name">{{ att.fileName }}</div>
                <div class="issue-dialog__attachment-meta">
                  {{ formatSize(att.fileSize) }} · {{ att.uploaderName }} · {{ att.createdAt }}
                </div>
              </div>
            </div>
            <div class="issue-dialog__attachment-actions">
              <el-button size="small" text @click="handleDownload(att.id)">
                <el-icon><Download /></el-icon>
              </el-button>
              <el-button size="small" text type="danger" @click="handleDeleteAttachment(att.id)">
                <el-icon><Delete /></el-icon>
              </el-button>
            </div>
          </div>
        </div>
      </el-tab-pane>

      <!-- Tab 3: Comments (edit mode) -->
      <el-tab-pane v-if="isEdit && issueId" label="评论" name="comments">
        <el-alert v-if="commentsFailed" type="error" :closable="false">
          评论加载失败 <el-button link type="primary" @click="fetchComments">重试</el-button>
        </el-alert>
        <el-skeleton v-else-if="commentsLoading" :rows="2" animated />
        <CommentSection v-else
          :issue-id="issueId"
          :comments="comments"
          :loading="commentsLoading"
          @comment-added="onCommentAdded"
        />
      </el-tab-pane>

      <!-- Tab 4: Worklog (edit mode) — v2.9.2 -->
      <el-tab-pane v-if="isEdit && issueId" label="工时" name="worklog">
        <WorkLogTab :issue-id="issueId" :current-user-id="currentUserId" />
      </el-tab-pane>

      <!-- Tab 5: Version and change governance -->
      <el-tab-pane v-if="isEdit && issueId" label="版本与变更" name="governance">
        <IssueVersionPanel
          ref="versionPanelRef"
          :issue-id="issueId"
          :project-id="projectId"
          :issue="form"
          @updated="handleGovernanceUpdated"
        />
      </el-tab-pane>

      <!-- Tab 6: Task review loop -->
      <el-tab-pane v-if="isEdit && issueId" label="验收" name="reviews">
        <IssueReviewPanel
          ref="reviewPanelRef"
          :criteria="form.acceptanceCriteria"
          :show-next-action="nextStep.primary?.action === submitReviewFromNext"
          :completed="loadedStatus === 'DONE'"
          :issue-id="issueId"
          @submitted="emit('updated')"
          @updated="handleGovernanceUpdated"
          @loaded="onReviewsLoaded"
          @state="reviewState = $event"
        />
      </el-tab-pane>
    </el-tabs>

    <template #footer>
      <template v-if="createdId">
        <span role="status">已建卡 · {{ loading ? '上传中' : '上传中断' }}，剩余 {{ pendingFiles.length }} 个</span>
        <el-button :disabled="loading" @click="emit('update:visible', false)">跳过剩余附件</el-button>
        <el-button type="primary" :loading="loading" @click="handleSave()">重试上传</el-button>
      </template>
      <template v-else>
      <el-button v-if="canDelete && activeTab === 'basic'" class="issue-delete" type="danger" text @click="handleDelete" :loading="loading">删除</el-button>
      <el-button
        v-if="canClaim && activeTab === 'basic'"
        type="warning"
        plain
        :loading="claiming"
        @click="handleClaim"
      >
        <el-icon><Pointer /></el-icon>认领任务
      </el-button>
      <el-button v-if="isEdit && form.id && form.type === 'STORY' && activeTab === 'basic'" type="success" plain @click="showAiSplitter = true">
        <el-icon><MagicStick /></el-icon>AI 拆分
      </el-button>
      <el-button v-if="activeTab !== 'basic' && changedKeys.length" link type="primary" @click="activeTab = 'basic'">
        返回未保存的修改
      </el-button>
      <el-button :disabled="loading" @click="$emit('update:visible', false)">{{ activeTab === 'basic' ? '取消' : '关闭' }}</el-button>
      <el-button v-if="!isEdit && activeTab === 'basic'" :disabled="loading || polishing || analyzingPriority"
        title="保留类型、指派人和迭代，清空其他内容" @click="handleSave(true)">创建并继续</el-button>
      <el-button v-if="activeTab === 'basic' && (!isEdit || form.id)" type="primary" @click="handleSave()" :loading="loading">
        {{ changeOnly ? (versionPanelRef?.hasPending ? '查看待审申请' : '申请变更') : isEdit ? '保存' : '创建' }}
      </el-button>
      </template>
    </template>

    <AiTaskSplitter
      v-model:visible="showAiSplitter"
      :project-id="projectId"
      :story-title="form.title"
      :story-description="form.description"
      :acceptance-criteria="(form.acceptanceCriteria || []).map((ac: any) => ac.content).join('\n')"
      :parent-issue-id="form.id"
      @created="emit('updated')"
    />
  </el-dialog>
</template>

<script setup lang="ts">
import { wasReported } from '@/api/request'

import { ref, reactive, watch, computed, nextTick, onUnmounted } from "vue"
import { chooseCompletionColumn } from "@/utils/completion"
import { useRouter } from "vue-router"
import { createIssue, getIssueById, updateIssue, deleteIssue, claimIssue, addAcceptanceCriteria, updateAcceptanceCriteria, deleteAcceptanceCriteria } from "@/api/issue"
import { getIssueAttachments, uploadAttachment, downloadAttachment, deleteAttachment } from "@/api/attachment"
import { getCommentsByIssue } from "@/api/comment"
import { getMembers } from "@/api/team"
import { getProjectById, getProjectMembers } from "@/api/project"
import { getSprints, type SprintVO } from "@/api/sprint"
import { queryIssues } from "@/api/issue"
import { ElMessage, ElMessageBox } from "element-plus"
import { renderMarkdown } from "@/utils/markdown"
import { polishDescription, analyzePriority } from "@/api/ai"
import { TYPE_LABEL, BUG_STATUS_LABEL } from "@/utils/constants"
import StoryDialog from "./story/StoryDialog.vue"
import BugDialog from "./bug/BugDialog.vue"
import TaskDialog from "./task/TaskDialog.vue"
import AiTaskSplitter from "./AiTaskSplitter.vue"
import CommentSection from "./shared/CommentSection.vue"
import WorkLogTab from "./WorkLogTab.vue"
import IssueVersionPanel from "./governance/IssueVersionPanel.vue"
import IssueReviewPanel from "./governance/IssueReviewPanel.vue"
import { useUserStore } from "@/store/user"
import { Notebook, Check, WarningFilled, Upload, Document, Download, Delete, MagicStick, DataLine, Pointer } from "@element-plus/icons-vue"
import type { IssueCard, AcceptanceCriterion } from "@/types"

const props = defineProps<{
  visible: boolean
  projectId: number
  teamId?: number
  columns: any[]
  targetSprint?: SprintVO
  initialAssigneeId?: number
  initialType?: "TASK" | "STORY" | "BUG"
  initialTab?: "basic" | "reviews" | "governance" | "comments"
  issueId?: number
  mode?: string
}>()

const emit = defineEmits(["update:visible", "created", "updated"])

const sprintOptions = ref<SprintVO[]>([])
const sprintBusy = ref(false)
const sprintError = ref(false)
async function fetchSprints() {
  const session = detailSession
  sprintBusy.value = true
  sprintError.value = false
  sprintOptions.value = []
  try {
    const { data } = await getSprints(props.projectId)
    if (session === detailSession) sprintOptions.value = (data || []).filter((s: SprintVO) =>
      s.status === 'PLANNING' || s.status === 'ACTIVE')
  } catch {
    if (session === detailSession) sprintError.value = true
  } finally {
    if (session === detailSession) sprintBusy.value = false
  }
}

const activeTab = ref("basic")
const tabsRef = ref<{ $el: HTMLElement }>()
const detailFailed = ref(false)
const attachmentsFailed = ref(false)
const attachmentsLoading = ref(false)
const commentsFailed = ref(false)
const commentsLoaded = ref(false)
const attachmentsLoaded = ref(false)
const scheduleOpen = ref(false)
const scheduleSummary = computed(() => {
  const dates = [form.planStartDate || '未定', form.planEndDate || '未定']
  const range = form.planStartDate || form.planEndDate ? dates.join(' 至 ') : '未排期'
  return form.dependencies ? range + ' · 有前置任务' : range
})
watch(activeTab, () => {
  const body = tabsRef.value?.$el.closest('.el-dialog__body')
  if (body) body.scrollTop = 0
  if (activeTab.value === 'comments' && !commentsLoaded.value) void fetchComments()
  if (activeTab.value === 'attachments' && !attachmentsLoaded.value) void fetchAttachments()
}, { flush: 'post' })
const loading = ref(false)
const attachments = ref<any[]>([])
const members = ref<any[]>([])
const stories = ref<IssueCard[]>([])
const bugFormRef = ref<any>(null)
const showAiSplitter = ref(false)
const claiming = ref(false)

// 「下一步」条用到的验收记录：由验收面板加载后回传，详情页不再重复请求一次
const versionPanelRef = ref<InstanceType<typeof IssueVersionPanel> | null>(null)
async function requestChange() {
  activeTab.value = "governance"
  await nextTick()
  versionPanelRef.value?.openChangeDialog()
}

const reviewPanelRef = ref<InstanceType<typeof IssueReviewPanel> | null>(null)
const reviewState = ref<'loading' | 'ready' | 'error'>('loading')
const reviews = ref<any[]>([])
const router = useRouter()

// 当前用户（用于工时删除权限）
const userStore = useUserStore()
const currentUserId = computed(() => Number(userStore.userInfo?.id) || 0)

// Comments
const comments = ref<any[]>([])
const commentsLoading = ref(false)

const isEdit = computed(() => props.mode === "edit")
// 未指派的任务才显示「认领」；认领后由管理员审批或直接推进
const canClaim = computed(() => isEdit.value && !!form.id && !form.assigneeId)
const changeGoverned = computed(() =>
  isEdit.value && Boolean(form.sprintId) && form.status !== "DONE"
)

// ---- 「下一步」：把 待办 → 进行中 → 待验收 → 已完成 这条链显式化 ----
const latestReview = computed(() => {
  const list = [...reviews.value].sort((a, b) => (b.roundNo || 0) - (a.roundNo || 0))
  return list[0] || null
})

function onReviewsLoaded(list: any[]) {
  reviews.value = list || []
  void checkReviewable()
}

/**
 * 待验收状态下检查"还有没有别人能验收"。
 *
 * 后端规则（IssueReviewService.assertReviewer）：验收人必须是项目成员 + 不能是提交人 +
 * （系统管理员 / 项目负责人 / 团队管理员 / 报告人）。单人团队里提交人往往同时是
 * 报告人和项目负责人 —— 于是谁都验收不了，任务静默停在待验收。
 */
const noOtherReviewer = ref(false)
const reviewTeamId = ref<number | null>(null)

async function checkReviewable() {
  noOtherReviewer.value = false
  if (!isEdit.value || latestReview.value?.status !== "PENDING") return
  try {
    let teamId = props.teamId
    if (!teamId) {
      const project = await getProjectById(props.projectId)
      teamId = project?.data?.teamId
    }
    reviewTeamId.value = teamId || null
    if (!teamId) return
    // 验收人必须是**项目成员**且不能是自己（后端 assertReviewer 同口径），所以按项目成员算
    const res = await getProjectMembers(props.projectId)
    const me = Number(userStore.userInfo?.id)
    const others = (res?.data || []).filter((m: any) => Number(m.userId) !== me)
    noOtherReviewer.value = others.length === 0
  } catch {
    // 查不到就别吓唬人
    noOtherReviewer.value = false
  }
}

function goTeamMembers() {
  emit("update:visible", false)
  if (reviewTeamId.value) router.push(`/teams/${reviewTeamId.value}`)
}

/** 四段链路节点：done=已经走过，active=现在就停在这一段 */
const chain = computed(() => {
  const status = loadedStatus.value
  const reviewStatus = latestReview.value?.status ?? null
  const finished = status === "DONE"
  const reviewPassed = reviewStatus === "APPROVED" || finished
  const reviewPending = reviewStatus === "PENDING"
  return [
    { key: "todo", label: "待办", done: status !== "TODO", active: status === "TODO" },
    {
      key: "doing",
      label: "进行中",
      done: finished || reviewPassed || reviewPending,
      active: status === "IN_PROGRESS" && !reviewPassed && !reviewPending,
    },
    { key: "review", label: "待验收", done: reviewPassed, active: reviewPending },
    { key: "done", label: "已完成", done: false, active: finished },
  ]
})

/**
 * 当前唯一该做的事 + 出口。
 * 顺序很重要：先看验收状态（它比 status 更能说明"卡在哪"），再看 status。
 */
const nextStep = computed<{
  tone: string
  title: string
  desc: string
  primary?: { label: string; action: () => void }
  secondary?: { label: string; action: () => void }
}>(() => {
  const review = latestReview.value
  const status = form.status

  if (status !== loadedStatus.value) {
    return {
      tone: "warn",
      title: "状态尚未保存",
      desc: "保存后看板和交付进度才会更新。",
      primary: { label: "保存修改", action: () => handleSave() },
    }
  }
  if (status === "DONE") {
    return {
      tone: "done",
      title: "已完成",
      desc: "可在项目报告中查看本轮交付情况。",
      primary: { label: "查看项目报告", action: goReports },
      secondary: { label: "回到看板", action: () => emit("update:visible", false) },
    }
  }
  if (review?.status === "PENDING") {
    return {
      tone: "wait",
      title: "等待验收",
      desc: `第 ${review.roundNo} 轮验收已提交，等报告人或项目管理员处理；通过后就可以标记完成。`,
      primary: activeTab.value === "reviews" ? undefined : {
        label: reviewPanelRef.value?.mayDecide ? "去验收处理" : "查看验收记录",
        action: () => { activeTab.value = "reviews" },
      },
    }
  }
  if (review?.status === "REJECTED") {
    return {
      tone: "warn",
      title: "被打回，需要返工",
      desc: review.reviewNote ? `打回原因：${review.reviewNote}` : "验收未通过，按意见修改后重新提交。",
      primary: reviewPanelRef.value?.canSubmit ? { label: "重新提交验收", action: submitReviewFromNext } : undefined,
    }
  }
  if (review?.status === "APPROVED") {
    return {
      tone: "ok",
      title: "验收已通过",
      desc: "确认交付后，点击「标记完成」更新看板。",
      primary: { label: "标记完成", action: () => advanceTo("DONE") },
    }
  }
  if (status === "IN_PROGRESS") {
    return {
      tone: "doing",
      title: "进行中",
      desc: "做完并自测后提交验收，由报告人或项目管理员确认。不想走验收也可以直接标记完成。",
      primary: reviewPanelRef.value?.canSubmit ? { label: "提交验收", action: submitReviewFromNext } : undefined,
      secondary: { label: "直接标记完成", action: () => advanceTo("DONE") },
    }
  }
  return {
    tone: "todo",
    title: "还没开始",
    desc: "点「开始处理」把状态移到进行中，计时也从这一刻开始。",
    primary: { label: "开始处理", action: () => advanceTo("IN_PROGRESS") },
  }
})

/** 推进状态：走和"保存"同一条接口，这样计时（IssueTimerUtil）和看板列同步都不会漏 */
async function advanceTo(status: string) {
  if (!form.id || loading.value) return
  const previous = { status: form.status, columnId: form.columnId, bugStatus: form.bugStatus }
  form.status = status
  onStatusChange(status)
  loading.value = true
  try {
    if (!await saveEdit()) {
      Object.assign(form, previous)
      return
    }
    ElMessage.success(status === "DONE" ? "已标记完成" : "已开始处理")
    emit("updated")
    await loadIssue()
  } catch (error: any) {
    Object.assign(form, previous)
    if (!error?.mimoHandled) ElMessage.error(error?.message || "状态更新失败")
  } finally {
    loading.value = false
  }
}

/** 从「下一步」直接拉起提交验收弹窗，省得让用户自己去 Tab 6 找按钮 */
async function submitReviewFromNext() {
  activeTab.value = "reviews"
  await nextTick()
  reviewPanelRef.value?.openSubmitDialog()
}

function goReports(generate = false) {
  if (changedKeys.value.length) {
    activeTab.value = "basic"
    ElMessage.warning("还有未保存的修改，请先保存再进入报告")
    return
  }
  // 切换页面会卸载详情。提前关闭会触发看板清理查询参数，覆盖这次跳转。
  void router.push({ path: `/projects/${props.projectId}/reports`, query: generate ? { draft: "1" } : {} })
}

const issueKey = ref("")
const dialogTitle = computed(() => {
  if (isEdit.value) {
    const type = form.type || 'TASK'
    return `编辑${TYPE_LABEL[type as keyof typeof TYPE_LABEL] || '任务'} ${issueKey.value}`
  }
  return '新建工作项'
})

const tab1Label = computed(() => {
  if (isEdit.value) return '基本信息'
  return '创建'
})

const titlePlaceholder = computed(() => {
  switch (form.type) {
    case 'STORY': return '用户故事标题，如: 作为管理员，我希望导出报表...'
    case 'BUG': return '缺陷标题，如: 登录页面在Chrome下白屏'
    default: return '任务标题'
  }
})

/**
 * 能不能直接删这条工作项（v2.22.31，BUG-217）。
 *
 * 后端口径：负责人 / 创建人 / 够管理级别的（系统管理员、项目负责人、团队管理员）。
 * 这里只做"明显不能删的人连按钮都别给"，最终以后端为准 —— 它会给一句能读懂的 403
 * （见 ProjectAccessService#requireCanDeleteIssue）。
 */
const canDelete = computed(() => {
  if (!isEdit.value || !form.id) return false
  if (userStore.isManager) return true
  const me = currentUserId.value
  if (!me) return false
  return Number(form.assigneeId) === me || Number(form.reporterId) === me
})

function blankIssue() {
  return {
    id: null, title: "", type: "TASK", priority: "MEDIUM", status: "TODO",
    columnId: null, assigneeId: null, reporterId: null, storyPoints: null,
    dueDate: null, description: "", severity: null, stepsToRepro: null,
    labels: [], sprintId: null,
    // 甘特图 — v2.9.3
    planStartDate: null,
    planEndDate: null,
    dependencies: "",   // 逗号分隔的 Issue ID 字符串, e.g. "1,5,8"
    userRole: "", userGoal: "", businessValue: "",
    acceptanceCriteria: [] as AcceptanceCriterion[], epic: "",
    parentId: null,
    bugStatus: null, environment: "",
    expectedResult: "", actualResult: "",
    foundVersion: "", fixedVersion: "",
  }
}
const form = reactive<any>(blankIssue())
const draftNumber = ref(0)
const continueAfterUpload = ref(false)

const titleInput = ref<{ focus: () => void }>()
const expandedCreate = ref(false)
const compactTask = computed(() => !isEdit.value && form.type === 'TASK' && !expandedCreate.value)
const loadedStatus = ref("")
const loaded = reactive<Record<string, any>>({})
let issueRequest = 0
const remoteDraft = ref(false)
const syncError = ref(false)
let syncTimer: ReturnType<typeof setTimeout> | undefined
const pendingSync = new Set<string>()
function clearSync() {
  clearTimeout(syncTimer)
  pendingSync.clear()
  remoteDraft.value = syncError.value = false
}
onUnmounted(clearSync)
function syncRemote(type: string) {
  if (!props.visible || !isEdit.value || !props.issueId) return
  if (type === 'ISSUE_DELETED') {
    clearSync()
    ElMessage.warning('此工作项已被移到回收站')
    return
  }
  pendingSync.add(type)
  clearTimeout(syncTimer)
  syncTimer = setTimeout(async () => {
    const session = detailSession
    const all = pendingSync.has('RECONNECTED')
    const issue = all || pendingSync.has('ISSUE_UPDATED') || pendingSync.has('ISSUE_MOVED')
    const review = all || pendingSync.has('REVIEW_UPDATED')
    const versions = issue || pendingSync.has('CHANGE_UPDATED')
    pendingSync.clear()
    try {
      await Promise.all([
        issue && loadIssue(true),
        review && reviewPanelRef.value?.reload(),
        versions && versionPanelRef.value?.sync(),
      ])
      if (session === detailSession && all) syncError.value = false
    } catch {
      if (session === detailSession) syncError.value = true
    }
  }, 120)
}
defineExpose({ syncRemote })

async function loadIssue(preserveDraft = false) {
  if (!props.issueId) return
  const id = props.issueId
  const session = detailSession
  const seq = ++issueRequest
  const res = await getIssueById(id)
  if (seq !== issueRequest || session !== detailSession || id !== props.issueId) return
  // Capture edits after awaiting the network so keystrokes during refresh are included.
  const keys = preserveDraft && form.id === id ? changedKeys.value : []
  const draft = Object.fromEntries(keys.map(key => [key, form[key]]))
  const issue = res.data
  issueKey.value = issue.issueKey || ""
  Object.assign(form, {
    id: issue.id, title: issue.title, type: issue.type,
    priority: issue.priority, status: issue.status,
    columnId: issue.columnId, assigneeId: issue.assigneeId, reporterId: issue.reporterId,
    storyPoints: issue.storyPoints, dueDate: issue.dueDate,
    description: issue.description || "",
    severity: issue.severity, stepsToRepro: issue.stepsToRepro,
    labels: (issue.labels || []).map((l: any) => l.label),
    sprintId: issue.sprintId,
    planStartDate: issue.planStartDate, planEndDate: issue.planEndDate,
    // 后端返回 JSON 字符串, 转换为 UI 用的逗号分隔
    dependencies: (() => {
      if (!issue.dependencies) return ""
      try {
        const arr = JSON.parse(issue.dependencies) as number[]
        return Array.isArray(arr) ? arr.join(",") : ""
      } catch { return "" }
    })(),
    userRole: issue.userRole || "", userGoal: issue.userGoal || "",
    businessValue: issue.businessValue || "",
    acceptanceCriteria: issue.acceptanceCriteria || [],
    epic: issue.epic || "", parentId: issue.parentId,
    bugStatus: issue.bugStatus,
    environment: issue.environment || "",
    expectedResult: issue.expectedResult || "",
    actualResult: issue.actualResult || "",
    foundVersion: issue.foundVersion || "",
    fixedVersion: issue.fixedVersion || "",
  })
  loadedStatus.value = issue.status
  const snapshot = JSON.parse(JSON.stringify(buildPayload()))
  const changed = Object.keys(snapshot).some(key => JSON.stringify(snapshot[key]) !== JSON.stringify(loaded[key]))
  Object.assign(loaded, snapshot)
  Object.assign(form, draft)
  remoteDraft.value = keys.length > 0 && (changed || remoteDraft.value)
  if (preserveDraft) reviewPanelRef.value?.syncIssue(issue)
}

async function handleClaim() {
  if (!form.id) return
  claiming.value = true
  try {
    const res: any = await claimIssue(form.id)
    const data = res.data || {}
    ElMessage.success(data.message || "认领成功")
    if (data.status !== "PENDING") {
      await loadIssue()
    }
    emit("updated")
  } catch (error: any) {
    const message = error?.response?.data?.message || error?.message || "认领失败"
    if (!wasReported(error)) ElMessage.error(message)
  } finally {
    claiming.value = false
  }
}

async function loadRelated(tab: 'attachments' | 'comments') {
  const id = props.issueId
  if (!id || !props.visible) return
  const session = detailSession
  const files = tab === 'attachments'
  const busy = files ? attachmentsLoading : commentsLoading
  const failed = files ? attachmentsFailed : commentsFailed
  if (busy.value) return
  busy.value = true
  failed.value = false
  try {
    const res = await (files ? getIssueAttachments(id) : getCommentsByIssue(id))
    if (session !== detailSession || props.issueId !== id) return
    if (files) {
      attachments.value = res.data || []
      attachmentsLoaded.value = true
    } else {
      comments.value = res.data || []
      commentsLoaded.value = true
    }
  } catch (error) {
    if (session !== detailSession || props.issueId !== id) return
    failed.value = true
    if (!wasReported(error)) ElMessage.error(files ? '附件加载失败' : '评论加载失败')
  } finally {
    if (session === detailSession) busy.value = false
  }
}
const fetchAttachments = () => loadRelated('attachments')
const fetchComments = () => loadRelated('comments')

function onCommentAdded(comment: any) {
  comments.value.unshift(comment)
}

async function fetchStories() {
  const projectId = props.projectId
  if (!projectId) return
  try {
    const res = await queryIssues({ projectId, type: 'STORY', size: 100 })
    if (props.projectId === projectId) stories.value = res.data || []
  } catch (error) {
    if (!wasReported(error)) ElMessage.error("所属故事加载失败，请重新打开任务")
  }
}

async function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file || !props.issueId) return
  try {
    await uploadAttachment(props.issueId, file)
    ElMessage.success("附件上传成功")
    await fetchAttachments()
  } finally { input.value = "" }
}

/**
 * 从 Content-Disposition 里取文件名（v2.22.34 / BUG-224）。
 *
 * 后端现在按 RFC 5987 同时给 `filename="ascii 兜底"` 和 `filename*=UTF-8''<百分号编码的真名>`。
 * 老代码只认第一种：文件名是中文时它会退到 `|| "file"`，用户下到一个**没有扩展名**的 `file`。
 * 所以先认 `filename*`（要 decodeURIComponent），再回落 `filename=`。
 */
function filenameFromDisposition(disposition?: string): string {
  if (!disposition) return ""
  const star = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(disposition)
  if (star) {
    try {
      return decodeURIComponent(star[1].trim())
    } catch {
      /* 编码坏了就回落下面那条 */
    }
  }
  const plain = /filename\s*=\s*"?([^";]+)"?/i.exec(disposition)
  return plain ? plain[1].trim() : ""
}

async function handleDownload(attId: number) {
  try {
    const res = await downloadAttachment(attId)
    const blob = res.data as Blob
    const url = window.URL.createObjectURL(blob)
    const link = document.createElement("a")
    link.href = url
    const disposition = (res as any).headers?.["content-disposition"]
    link.download = filenameFromDisposition(disposition) || "file"
    document.body.appendChild(link)
    link.click()
    link.remove()
    setTimeout(() => window.URL.revokeObjectURL(url), 1000)
  } catch (e: any) {
    // 拦截器已经弹过带服务端原话的提示（e.mimoHandled），这里只兜住未处理的异常
    if (!e?.mimoHandled) ElMessage.error("附件下载失败：" + (e?.message || "未知原因"))
  }
}

async function handleDeleteAttachment(attId: number) {
  await deleteAttachment(attId)
  ElMessage.success("附件已删除")
  await fetchAttachments()
}

function formatSize(bytes: number) {
  if (bytes < 1024) return bytes + " B"
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + " KB"
  return (bytes / (1024 * 1024)).toFixed(1) + " MB"
}

// ---- AI helpers ----
const polishing = ref(false)
const polishedText = ref("")
const analyzingPriority = ref(false)
const aiPriority = ref<{ priority: string; reason: string } | null>(null)

async function handlePolish() {
  if (!form.description?.trim()) return
  polishing.value = true
  polishedText.value = ""
  try {
    polishedText.value = await polishDescription(form.description.trim())
  } catch (e: any) { if (!wasReported(e)) ElMessage.error(e.message || "AI 润色失败") }
  finally { polishing.value = false }
}

function applyPolish() {
  form.description = polishedText.value
  polishedText.value = ""
}

async function handleAnalyzePriority() {
  if (!form.title?.trim()) return
  analyzingPriority.value = true
  aiPriority.value = null
  try {
    aiPriority.value = await analyzePriority(form.title.trim(), (form.description || "").trim())
  } catch (e: any) { if (!wasReported(e)) ElMessage.error(e.message || "AI 分析失败") }
  finally { analyzingPriority.value = false }
}

function acceptPriority() {
  if (aiPriority.value) {
    form.priority = aiPriority.value.priority
    aiPriority.value = null
    ElMessage.success("已采纳 AI 建议优先级")
  }
}

function priorityLabel(p: string) {
  const map: Record<string, string> = { HIGHEST: "最高", HIGH: "高", MEDIUM: "中", LOW: "低", LOWEST: "最低" }
  return map[p] || p
}

function priorityTagType(p: string) {
  if (p === "HIGHEST" || p === "HIGH") return "danger"
  if (p === "MEDIUM") return "warning"
  return "info"
}

/**
 * 可指派人 = **项目成员**（v2.22.35）。
 *
 * 以前这里拉的是"团队成员"，但后端现在只允许指派给项目成员 —— 两个口径不一致的话，
 * 用户选了团队里没进项目的人，提交时才被拒，等于让人白填一遍。
 * 项目成员拉不到（老数据/接口异常）时退回团队名单，别让负责人下拉直接空掉。
 */
async function fetchMembers() {
  if (!props.projectId) return
  try {
    const res = await getProjectMembers(props.projectId)
    members.value = res.data || []
  } catch {
    members.value = []
  }
  if (members.value.length === 0 && props.teamId) {
    try {
      const res = await getMembers(props.teamId)
      members.value = res.data || []
    } catch { members.value = [] }
  }
}

// ---- Watch dialog open ----
let detailSession = 0
async function openDetail() {
  const session = detailSession
  detailFailed.value = false
  try {
    await loadIssue()
    if (session !== detailSession || !form.id) return
    if (form.type === "TASK") void fetchStories()
  } catch (error) {
    if (session !== detailSession) return
    detailFailed.value = true
    if (!wasReported(error)) ElMessage.error("工作项加载失败")
  }
}
const picker = ref<HTMLInputElement>()
const pendingFiles = ref<File[]>([])
const createdId = ref<number>()
function addFiles(files?: FileList) {
  if (!files || isEdit.value || loading.value || createdId.value) return
  const incoming = Array.from(files)
  if (incoming.length + pendingFiles.value.length > 9) return ElMessage.warning("最多选择 9 个附件，本次未添加")
  if (incoming.some(file => file.size > 10 * 1024 * 1024 || !file.size))
    return ElMessage.warning("包含空文件或超过 10 MB 的文件，本次未添加")
  pendingFiles.value.push(...incoming)
}
function pickFiles(event: Event) {
  const input = event.target as HTMLInputElement
  addFiles(input.files ?? undefined)
  input.value = ""
}
function pasteFiles(event: ClipboardEvent) {
  if (isEdit.value || !event.clipboardData?.files.length) return
  event.preventDefault()
  addFiles(event.clipboardData.files)
}
watch(() => props.visible, (v) => {
  createdId.value = undefined
  pendingFiles.value = []
  detailSession++
  clearSync()
  if (v) {
    scheduleOpen.value = false
    attachments.value = []
    comments.value = []
    attachmentsLoaded.value = commentsLoaded.value = false
    attachmentsLoading.value = commentsLoading.value = false
    attachmentsFailed.value = commentsFailed.value = false
    issueKey.value = ""
    expandedCreate.value = false
    activeTab.value = props.initialTab || "basic"
    polishedText.value = ""
    aiPriority.value = null
    reviewState.value = "loading"
    reviews.value = [] // 换工作项时先清空，别让上一条的验收状态影响「下一步」
    fetchMembers()
    stories.value = []
    if (!isEdit.value) fetchStories()
    draftNumber.value = 0
    continueAfterUpload.value = false
    Object.assign(form, blankIssue(), {
      type: props.initialType || "TASK",
      assigneeId: isEdit.value ? null : props.initialAssigneeId ?? null,
    })
    if (isEdit.value) void openDetail()
    else if (props.targetSprint) form.sprintId = props.targetSprint.id
    else void fetchSprints()
  }
})

// ---- Status to column mapping ----
function statusToColumn(status: string): number | null {
  if (status === 'DONE') return null // 保存时查询合法终态
  const cols = (props.columns || []).filter(c => !c.isTerminal)
  const doing = status === 'IN_PROGRESS'
  return cols.find(c => /进行|progress/i.test(c.name) === doing)?.id ?? null
}

function onStatusChange(newStatus: string) {
  const colId = statusToColumn(newStatus)
  form.columnId = colId
  // BUG 类型：同步 bugStatus
  if (form.type === 'BUG') {
    if (newStatus === 'DONE') form.bugStatus = 'CLOSED'
    else if (newStatus === 'IN_PROGRESS') form.bugStatus = 'IN_PROGRESS'
    else form.bugStatus = 'NEW'
  }
}

// ---- Acceptance Criteria handlers ----
async function onAcAdd(text: string) {
  if (changeGoverned.value) {
    activeTab.value = "governance"
    ElMessage.warning("请通过变更申请修改验收标准")
    return
  }
  if (isEdit.value && form.id) {
    const res = await addAcceptanceCriteria(form.id, { text })
    form.acceptanceCriteria = res.data
  } else {
    // Create mode: handle locally
    const ac: AcceptanceCriterion = { id: 'ac-' + Date.now(), text, done: false }
    form.acceptanceCriteria.push(ac)
  }
}

async function onAcToggle(criteriaId: string, done: boolean) {
  if (changeGoverned.value) {
    activeTab.value = "governance"
    ElMessage.warning("请通过变更申请修改验收标准")
    return
  }
  if (isEdit.value && form.id) {
    const res = await updateAcceptanceCriteria(form.id, criteriaId, { done })
    form.acceptanceCriteria = res.data
  } else {
    const ac = form.acceptanceCriteria.find((a: AcceptanceCriterion) => a.id === criteriaId)
    if (ac) ac.done = done
  }
}

async function onAcRemove(criteriaId: string) {
  if (changeGoverned.value) {
    activeTab.value = "governance"
    ElMessage.warning("请通过变更申请修改验收标准")
    return
  }
  if (isEdit.value && form.id) {
    const res = await deleteAcceptanceCriteria(form.id, criteriaId)
    form.acceptanceCriteria = res.data
  } else {
    form.acceptanceCriteria = form.acceptanceCriteria.filter((a: AcceptanceCriterion) => a.id !== criteriaId)
  }
}

// ---- Save ----
/**
 * 组装提交载荷。抽出来是因为「保存」和「下一步」里的状态推进必须走**同一份**数据，
 * 否则两条路会在看板列、bugStatus、依赖字段上慢慢分叉。
 */
function buildPayload() {
  const colId = !isEdit.value ? statusToColumn("TODO") : form.columnId

  // Build environment from BugDialog if BUG type
  let env = form.environment
  if (form.type === 'BUG' && bugFormRef.value?.envString) {
    env = bugFormRef.value.envString
  }

  const data: any = {
    ...form,
    projectId: props.projectId,
    columnId: colId,
    environment: env,
  }

  // 甘特图 — v2.9.3: dependencies 转 JSON 数组
  if (data.dependencies && typeof data.dependencies === 'string') {
    const ids = data.dependencies.split(',').map((s: string) => Number(s.trim())).filter((n: number) => !!n)
    data.dependencies = JSON.stringify(ids)
  } else {
    data.dependencies = null
  }

  // BUG 类型：确保 status 和 bugStatus 同步
  if (form.type === 'BUG' && isEdit.value) {
    if (form.status === 'DONE') data.bugStatus = form.bugStatus || 'CLOSED'
    else if (form.status === 'IN_PROGRESS') data.bugStatus = form.bugStatus || 'IN_PROGRESS'
    else data.bugStatus = form.bugStatus || 'NEW'
  }

  // For create mode, strip edit-only fields
  if (!isEdit.value) {
    delete data.id
    delete data.status
    delete data.bugStatus
  }
  return data
}

function editedFields() {
  const data = buildPayload()
  // 选择器清空后可能给出 undefined，序列化前保留用户主动取消的操作。
  for (const key of ["assigneeId", "dueDate", "parentId"]) {
    if (data[key] == null || data[key] === "") data[key] = loaded[key] == null ? loaded[key] : null
  }
  // 只提交实际编辑的字段。空文本等表单默认值不能触发迭代内的需求变更审批。
  for (const key of Object.keys(data)) {
    if (key !== "id" && JSON.stringify(data[key]) === JSON.stringify(loaded[key])) delete data[key]
  }
  return data
}

// 仅在变更单能完整承接本次编辑时切换入口，避免丢掉负责人等其他修改。
const changedKeys = computed(() => isEdit.value && form.id
  ? Object.keys(editedFields()).filter(k => k !== 'id') : [])
const changeOnly = computed(() => {
  if (!changeGoverned.value || !form.id) return false
  const keys = changedKeys.value
  return keys.length > 0 && keys.every(k => ['title', 'description', 'priority', 'dueDate', 'storyPoints'].includes(k))
})

async function saveEdit() {
  const data = editedFields()
  if (data.status !== "DONE") {
    await updateIssue(data)
    return true
  }
  try {
    data.columnId = await chooseCompletionColumn(data.id)
    if (data.columnId != null) {
      await updateIssue(data)
      return true
    }
  } catch (error) {
    restorePosition()
    throw error
  }
  restorePosition()
  return false
}

function restorePosition() {
  form.status = loaded.status
  form.columnId = loaded.columnId
  form.bugStatus = loaded.bugStatus
}

async function handleSave(another = false) {
  if (loading.value) return
  if (!form.title?.trim()) { ElMessage.warning("请输入标题"); return }
  if (changeOnly.value) return requestChange()
  loading.value = true
  try {
    if (isEdit.value) {
      if (!await saveEdit()) return
      emit("updated")
    } else {
      if (!createdId.value) {
        continueAfterUpload.value = another
        const result = await createIssue(buildPayload())
        createdId.value = result.data.id
        emit("created")
      }
      while (pendingFiles.value.length && createdId.value) {
        await uploadAttachment(createdId.value, pendingFiles.value[0])
        pendingFiles.value.shift()
      }
    }
    if (!isEdit.value && continueAfterUpload.value) {
      const { type, assigneeId, sprintId } = form
      Object.assign(form, blankIssue(), { type, assigneeId, sprintId })
      createdId.value = undefined
      continueAfterUpload.value = false
      draftNumber.value++
      scheduleOpen.value = false
      polishedText.value = ""
      aiPriority.value = null
      if (type === 'STORY') void fetchStories()
      loading.value = false
      await nextTick()
      titleInput.value?.focus()
      return
    }
    ElMessage.success(isEdit.value ? "保存成功" : "创建成功")
    emit("update:visible", false)
  } catch (error: any) {
    const message = error?.response?.data?.message || error?.message || "保存失败"
    if (String(message).includes("变更申请")) {
      activeTab.value = "governance"
      if (!wasReported(error)) ElMessage.warning("该工作项已进入 Sprint，请在「版本与变更」中提交变更申请")
    } else if (!error?.mimoHandled) {
      ElMessage.error(message)
    }
  } finally { loading.value = false }
}

async function handleDelete() {
  try {
    await ElMessageBox.confirm('确定要删除此任务吗？删除后会先落到「回收站」，在那里可以恢复。', '确认删除', {
      confirmButtonText: '确定删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch { return }
  try {
    await deleteIssue(form.id)
    // v2.22.45：删卡只是打墓碑，评论/附件/版本/变更申请/验收记录都还在 —— 说出来，
    // 别让人以为"删了就等于历史没了"（以前删除真的会把这些物理删掉，提示却只有两个字）
    ElMessage.success("已移到回收站：评论、附件、版本历史、变更申请和验收记录都还在，去回收站可以整张恢复")
    emit("update:visible", false)
    emit("updated")
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || "删除失败")
  }
}

async function handleGovernanceUpdated() {
  if (isEdit.value && props.issueId) {
    await loadIssue()
  }
  emit("updated")
}
</script>

<style scoped lang="scss">
.issue-placement {
  display:flex; flex-wrap:wrap; align-items:center; gap:6px 12px; margin:10px 0 14px;
  background:var(--bg-page); padding:10px 12px; border-radius:12px; font-size:13px;
  .el-select { flex:1 1 165px; min-width:0; }
  span { overflow-wrap:anywhere; }
  small { color:var(--text-secondary); font-size:12px; }
}
.schedule-summary { flex: 1; color: var(--text-secondary); font-size: 12px; font-weight: 400; }
.issue-dialog__tabs :deep(.el-form-item) { margin-bottom: 12px; }
.issue-dialog__tabs :deep(.el-form-item__label) { margin-bottom: 5px; }
.file-zone { border:1px dashed var(--el-color-primary-light-5); border-radius:12px; background:var(--el-fill-color-lighter); padding:14px; margin-bottom:14px; }
.file-zone header,.file-zone div {display:flex; align-items:center; justify-content:space-between; gap:10px; overflow-wrap:anywhere}
.file-zone small {display:block;color:var(--el-text-color-secondary);margin:6px 0}
.issue-fields { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(230px,100%),1fr)); gap:0 16px; }
.issue-policy { display:flex; align-items:center; flex-wrap:wrap; justify-content:space-between; padding:8px 12px; margin-bottom:14px; background:var(--bg-subtle); border-radius:10px; font-size:13px; line-height:1.6; }
.issue-dialog__tabs :deep(.el-input__inner:focus) { outline:none; }

/* 待验收但团队里没人能验收（单人团队）时的提示条 */
.next-step-blocked {
  margin: 0 0 12px;
}

.next-step-blocked__body {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.continue-note { color:var(--color-primary); font-size:13px; margin-bottom:10px }

/* 「下一步」条 —— 四段链路 + 当前唯一该做的动作 */
.next-step {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 12px;
  padding: 12px 14px;
  margin-bottom: 14px;
  border-radius: 10px;
  border: 1px solid var(--border-color-light);
  border-left: 3px solid var(--el-color-primary);
  background: var(--color-primary-lighter, rgba(99, 102, 241, 0.06));

  &--todo { border-left-color: var(--el-color-info); }
  &--doing { border-left-color: var(--el-color-primary); }
  &--wait { border-left-color: var(--el-color-warning); }
  &--warn { border-left-color: var(--el-color-danger); background: rgba(245, 108, 108, 0.06); }
  &--ok { border-left-color: var(--el-color-success); background: rgba(103, 194, 58, 0.06); }
  &--done { border-left-color: var(--el-color-success); }

  &__rail {
    display: grid;
    grid-template-columns:repeat(4,1fr);
    flex-basis:100%;
    gap:6px;
    font-size:12px;
    color: var(--text-secondary);
  }

  &__node {
    display: inline-flex;
    justify-content:center;
    position:relative;
    &::before {
      content:"";
      position:absolute;
      inset:0 0 auto;
      height:3px;
      border-radius:3px;
      background:var(--border-color);
    }
    &.is-done::before, &.is-active::before { background:currentColor }
    align-items: center;
    gap: 6px;
    padding: 8px 0 3px;

    &.is-done {
      color: var(--el-color-success);
    }

    &.is-active {
      color: var(--el-color-primary);
      font-weight: 600;

    }
  }



  &__body {
    flex: 1 1 195px;
    min-width: 0;
  }

  &__title {
    font-size: 13px;
    font-weight: 600;
    color: var(--text-primary);
  }

  &__desc {
    margin-top: 2px;
    font-size: 12px;
    line-height: 1.6;
    color: var(--text-secondary);
  }

  &__actions {
    display: flex;
    gap: 8px;
    flex-shrink: 0;
  }
}

.issue-dialog {
  &__tabs.single-pane :deep(.el-tabs__header) { display: none; }
  &__tabs { :deep(.el-tabs__header) { margin-bottom: 12px; } }
  &__gantt-fields {
    margin-top: 16px;
    padding: 14px 16px;
    background: var(--color-primary-lighter);
    border-radius: 10px;
    border: 1px solid var(--border-color);
  }
  &__gantt-title {
    min-height: var(--control-h-sm, 28px);
    display: flex;
    align-items: center;
    gap: 6px;
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    width: 100%;
    border: 0;
    background: none;
    color: var(--color-primary);
    padding: 0;
    flex-wrap: wrap;
  }
  &__gantt-row {
    display: grid;
    margin-top: 12px;
    grid-template-columns: repeat(auto-fit, minmax(min(100%, 170px), 1fr));
    gap: 12px;
  }
  &__type-select { margin-bottom: 12px; }
  &__attachments { margin-top: 0; }
  &__attachments-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
  &__attachments-title { font-weight: bold; font-size: 14px; color: var(--text-primary); }
  &__attachments-empty { color: var(--text-secondary); font-size: 13px; }
  &__attachment-item {
    display: flex; justify-content: space-between; align-items: center;
    padding: 8px 0; border-bottom: 1px solid var(--border-color-light);
    &:last-child { border-bottom: none; }
  }
  &__attachment-info { display: flex; align-items: center; gap: 8px; }
  &__attachment-name { font-size: 13px; color: var(--text-primary); }
  &__attachment-meta { font-size: 12px; color: var(--text-secondary); }
  &__attachment-actions { display: flex; }
}
.ai-priority-card {
  margin-top: 8px; background: rgba(79,110,246,0.04);
  border: 1px solid rgba(79,110,246,0.2); border-radius: var(--border-radius-md);
  padding: 10px 12px;
  &__header { display: flex; align-items: center; gap: 8px; margin-bottom: 6px; span { font-size: 12px; font-weight: 600; color: var(--text-secondary); } }
  &__reason { font-size: 12px; color: var(--text-regular); margin-bottom: 8px; }
}

.issue-dialog__ai-polish {
  display: flex; align-items: center; gap: 10px; margin: 4px 0 10px;
  flex-wrap: wrap;
}
.issue-dialog__ai-polish-hint {
  font-size: 12px; color: var(--text-muted);
}
.ai-polish-preview {
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-md);
  background: var(--bg-hover);
  padding: 10px 12px;
  margin-bottom: 12px;
  &__header {
    font-size: 12px; font-weight: 600; color: var(--text-secondary); margin-bottom: 6px;
  }
  &__body {
    font-size: 13px; color: var(--text-primary); white-space: pre-wrap;
    max-height: 200px; overflow-y: auto; line-height: 1.6;
  }
  &__actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 10px; }
}
</style>


<style lang="scss">
// Element Plus 将弹窗渲染到浮层，仅约束工作项弹窗的直接子节点。
body .el-dialog.issue-dialog {
  display: flex;
  flex-direction: column;
  margin: 4vh auto;
  max-height: 92vh;
  max-height: 92dvh;
  > .el-dialog__header, > .el-dialog__footer { flex: none; }
  > .el-dialog__body {
    overflow-y: auto;
    padding-top: 0 !important;
    overscroll-behavior: contain;
    scroll-padding-block: 56px 18px;
    > :first-child:not(.el-tabs), > .single-pane { margin-top: 14px; }
  }
  .issue-dialog__tabs > .el-tabs__header {
    position: sticky;
    top: 0;
    z-index: 5;
    background: var(--bg-card);
  }
  > .el-dialog__footer {
    display: flex;
    align-items: center;
    justify-content: flex-end;
    flex-wrap: wrap;
    gap: 8px;
    .el-button { margin: 0; }
    .issue-delete { margin-right: auto; }
  }
  @media (max-width: 600px) {
    margin: 2vh auto;
    max-height: 96dvh;
    > .el-dialog__header { padding: 10px 44px 10px 14px !important; min-height: 48px; }
    > .el-dialog__body { padding-inline: 14px !important; scroll-padding-top: 80px; }
    > .el-dialog__footer { padding: 10px 12px !important; gap: 6px; }
    > .el-dialog__footer .el-button { padding-inline: 9px; }
    .issue-dialog__tabs > .el-tabs__header {
      .el-tabs__nav-wrap { padding: 0; }
      .el-tabs__nav-prev, .el-tabs__nav-next, .el-tabs__active-bar { display: none; }
      .el-tabs__nav {
        transform: none !important;
        float: none;
        width: 100%;
        display: grid;
        grid-template-columns: 1.6fr 1fr 1fr 1fr 2fr 1fr;
      }
      .el-tabs__item { padding: 0; font-size: 13px; }
      .el-tabs__item.is-active { box-shadow: inset 0 -2px var(--color-primary); }
      @media (max-width: 370px) {
        .el-tabs__nav { grid-template-columns: repeat(3,minmax(0,1fr)); }
        .el-tabs__item { height: 34px; }
      }
    }
    .issue-dialog__tabs .el-col-8 { flex: 0 0 100%; max-width: 100%; }
    .next-step__actions { flex-wrap: wrap; }
    .next-step__rail { gap: 1px; }
    .next-step__node { padding-inline: 0; gap: 3px; }
  }
}
</style>
