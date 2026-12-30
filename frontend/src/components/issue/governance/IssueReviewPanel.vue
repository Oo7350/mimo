<template>
  <div class="review-panel">
    <el-skeleton v-if="reviewLoading" :rows="3" animated />
    <div v-else-if="!reviewFailed" class="review-panel__header">
      <div>
        <div class="review-panel__title">
          任务验收
          <el-button link type="primary" size="small" :disabled="deciding || submitting" @click="load">
            刷新验收记录
          </el-button>
        </div>
        <div class="review-panel__sub">
          {{ reviewHint }}
        </div>
      </div>
      <el-button v-if="canSubmit && (!showNextAction || approved)" :type="approved ? 'default' : 'primary'" @click="dialogVisible = true">{{ approved ? '发起新一轮验收' : '提交验收' }}</el-button>
      <span v-else-if="!canSubmit && !pending" class="review-panel__why">{{ submitBlocker }}</span>
    </div>

    <el-empty v-if="!reviewLoading && !reviewFailed && !reviews.length" description="暂无验收记录" :image-size="60" />

    <div v-if="contextFailed" role="alert">无法读取验收权限 <el-button type="primary" link @click="loadContext">重新加载</el-button></div>
    <div v-for="item in orderedReviews" :key="item.id" class="review-card">
      <div class="review-card__top">
        <div>
          <b>第 {{ item.roundNo }} 轮验收</b>
          <span class="muted"> · {{ item.submitterName }} · {{ formatTime(item.submittedAt) }}</span>
        </div>
        <el-tag :type="statusType(item.status)" size="small">{{ statusLabel(item.status) }}</el-tag>
      </div>
      <div v-if="item.completionNote" class="review-card__note">{{ item.completionNote }}</div>
      <div v-if="item.evidenceUrls?.length" class="review-card__evidence">
        <a
          v-for="(url, index) in item.evidenceUrls"
          :key="url"
          :href="url"
          target="_blank"
          rel="noreferrer"
        >
          验收证据 {{ index + 1 }}
        </a>
      </div>
      <div v-if="item.reviewNote" class="review-card__result">
        验收意见：{{ item.reviewNote }}
      </div>
      <div v-if="item.status === 'PENDING'" class="review-card__actions">
        <!--
          以前这里不判权限：提交人自己、和完全无关的普通成员也能看到「通过 / 打回」，
          点下去后端才回 403「不能验收自己提交的结果」。现在按后端同一套规则决定显示，
          看不到按钮的人改为被告知"在等谁"。
        -->
        <template v-if="canReview(item)">
          <el-button size="small" type="success" :disabled="deciding" @click="approve(item)">通过</el-button>
          <el-button size="small" type="danger" :disabled="deciding" @click="reject(item)">打回</el-button>
        </template>
        <span v-else class="review-panel__waiting">{{ waitHint(item) }}</span>
      </div>
    </div>

    <el-dialog class="issue-submission" top="4vh" :close-on-click-modal="false" v-model="dialogVisible" title="提交任务验收" width="min(560px, 94vw)" append-to-body>
      <el-button v-if="previousSubmission && !form.completionNote && !form.evidenceText"
        type="primary" text bg @click="reuseSubmission">复用上次说明和证据</el-button>
      <div v-if="criteria?.length" class="review-checklist">
        <strong>逐条核对验收标准</strong>
        <ul><li v-for="(criterion, i) in criteria" :key="i">{{ criterion.text }}</li></ul>
        <el-button size="small" :disabled="!missingCriteria.length" @click="appendCriteria">
          {{ missingCriteria.length ? '将标准追加到完成说明' : '已写入完成说明' }}
        </el-button>
      </div>
      <el-form label-position="top">
        <el-form-item label="完成说明">
          <el-input
            v-model="form.completionNote"
            type="textarea"
            :rows="4"
            placeholder="说明完成内容、验证方式和需要关注的点"
          />
        </el-form-item>
        <el-form-item label="验收证据链接">
          <el-input
            v-model="form.evidenceText"
            type="textarea"
            :rows="3"
            placeholder="每行一个链接，例如截图、测试报告或文档地址"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">提交验收</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { wasReported } from '@/api/request'

import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  approveIssueReview,
  listIssueReviews,
  rejectIssueReview,
  submitIssueReview,
} from '@/api/issue-governance'
import { getIssueById } from '@/api/issue'
import { getProjectById } from '@/api/project'
import { useUserStore } from '@/store/user'
import { usePermissionStore } from '@/store/permission'
import type { IssueReview } from '@/types/governance'

const props = defineProps<{ issueId: number; completed: boolean; showNextAction?: boolean; criteria?: { text: string }[] }>()
const emit = defineEmits(['submitted', 'updated', 'loaded', 'state'])
const reviewLoading = ref(false)
const reviewFailed = ref(false)
const contextFailed = ref(false)
const deciding = ref(false)
let reviewRequest = 0

const reviews = ref<IssueReview[]>([])
const orderedReviews = computed(() => [...reviews.value].sort((a,b) => b.roundNo - a.roundNo))
const approved = computed(() => orderedReviews.value[0]?.status === 'APPROVED')
const dialogVisible = ref(false)
const submitting = ref(false)
const form = reactive({ completionNote: '', evidenceText: '' })

const userStore = useUserStore()
const permissionStore = usePermissionStore()

/** 为了判断"我能不能提交/验收"，需要知道报告人是谁、项目负责人是谁 */
const issue = ref<any>(null)
const projectOwnerId = ref<number | null>(null)

const myId = computed(() => userStore.userInfo?.id)

/**
 * 和后端 IssueReviewService.isAdmin 口径一致：系统管理员 / 项目负责人 / 团队管理员。
 * v2.19.9：把 userStore.isManager（后端算好的 adminScope=SYSTEM/TEAM）也算进来——
 * 旧字段兜底的团队管理员（team_members.role=ADMIN）在 RBAC 里没有 team.manage，
 * 只看权限码会把他判成普通成员，于是管理员按钮被藏起来（同 BUG-113 的坑）。
 */
const isAdmin = computed(
  () =>
    permissionStore.isSuperAdmin ||
    userStore.isManager ||
    permissionStore.has('team.manage') ||
    (!!myId.value && projectOwnerId.value === myId.value),
)

/**
 * 能提交验收的人：任务负责人，或管理员代为提交（后端同规则）。
 * 管理员这里必须放行——成员休假/离职时得有人能把任务推完。
 */
const canSubmit = computed(() => {
  const i = issue.value
  if (reviewLoading.value || reviewFailed.value || !i || myId.value == null || props.completed || reviews.value.some(r => r.status === 'PENDING')) return false
  if (i.assigneeId) return i.assigneeId === myId.value || isAdmin.value
  return i.reporterId === myId.value || isAdmin.value
})

const submitBlocker = computed(() => {
  const i = issue.value
  if (!i) return ''
  if (props.completed) return '任务已完成，移出终态列后可再次提交验收'
  if (reviews.value.some(r => r.status === 'PENDING')) return '本轮已提交，请等待验收结论'
  if (!i.assigneeId) return '未指派的任务只能由报告人或管理员提交验收'
  return `只有任务负责人（${i.assigneeName || '负责人'}）或管理员可以提交验收`
})

function canReview(item: IssueReview) {
  if (reviewLoading.value || reviewFailed.value || item.status !== 'PENDING') return false
  if (myId.value == null) return false
  if (item.submitterId === myId.value) return false // 后端：不能验收自己提交的结果
  if (!issue.value) return false
  return isAdmin.value || issue.value.reporterId === myId.value
}

const pending = computed(() => reviews.value.find(item => item.status === 'PENDING'))
const mayDecide = computed(() => !!pending.value && canReview(pending.value))
const reviewHint = computed(() => {
  if (props.completed) return '下方保留各轮提交说明与验收结论。'
  if (pending.value) return mayDecide.value ? '核对本轮说明和证据后，选择通过或打回。' : '本轮已提交，可刷新查看最新结论。'
  if (approved.value) return '本轮已通过，可在上方标记完成。只有需要再次验收时才发起新一轮。'
  if (orderedReviews.value[0]?.status === 'REJECTED') return '请负责人按打回意见补充说明和证据后重新提交。'
  return '提交完成说明和证据，由项目管理员或报告人验收'
})

function waitHint(item: IssueReview) {
  if (item.submitterId === myId.value) return '这是你自己提交的，等报告人或项目管理员验收'
  return '等报告人或项目管理员验收，你可以先看进度'
}

async function loadContext() {
  const id = props.issueId
  issue.value = null
  projectOwnerId.value = null
  contextFailed.value = false
  if (!id) return
  try {
    const res = await getIssueById(id)
    if (id !== props.issueId) return
    const project = res.data?.projectId ? await getProjectById(res.data.projectId) : null
    if (id !== props.issueId) return
    issue.value = res.data
    projectOwnerId.value = project?.data?.ownerId ?? null
  } catch {
    if (id === props.issueId) contextFailed.value = true
  }
}

async function load() {
  const id = props.issueId
  if (!id) return
  const seq = ++reviewRequest
  reviewLoading.value = true
  reviewFailed.value = false
  emit('state', 'loading')
  try {
    const res = await listIssueReviews(id)
    if (id !== props.issueId || seq !== reviewRequest) return
    reviews.value = res.data || []
    emit('loaded', reviews.value)
    emit('state', 'ready')
  } catch {
    if (id !== props.issueId || seq !== reviewRequest) return
    reviewFailed.value = true
    emit('state', 'error')
  } finally {
    if (seq === reviewRequest) reviewLoading.value = false
  }
}

const missingCriteria = computed(() => {
  const lines = new Set(form.completionNote.split('\n').map(line => line.trim()))
  return [...new Set((props.criteria || []).map(c => c.text?.trim()).filter(Boolean))]
    .map(text => '• ' + text).filter(line => !lines.has(line))
})

function appendCriteria() {
  form.completionNote = [form.completionNote, ...missingCriteria.value].filter(Boolean).join('\n')
}

const previousSubmission = computed(() => {
  const latest = orderedReviews.value[0]
  return myId.value != null && latest?.status === 'REJECTED' && latest.submitterId === myId.value ? latest : null
})

function reuseSubmission() {
  const previous = previousSubmission.value
  if (!previous || form.completionNote || form.evidenceText) return
  form.completionNote = previous.completionNote || ''
  form.evidenceText = (previous.evidenceUrls || []).join('\n')
}

async function submit() {
  if (submitting.value) return
  if (!canSubmit.value) {
    ElMessage.warning(submitBlocker.value || '暂时无法提交，请先核对验收记录和权限')
    return
  }
  const evidenceUrls = form.evidenceText
    .split(/\r?\n/)
    .map((item) => item.trim())
    .filter(Boolean)
  if (!form.completionNote.trim() && !evidenceUrls.length) {
    ElMessage.warning('请填写完成说明或提供验收证据')
    return
  }
  submitting.value = true
  try {
    await submitIssueReview(props.issueId, {
      completionNote: form.completionNote.trim(),
      evidenceUrls,
    })
    ElMessage.success('验收申请已提交')
    dialogVisible.value = false
    form.completionNote = ''
    form.evidenceText = ''
    await load()
    emit('submitted')
  } catch (error: any) {
    if (!wasReported(error)) ElMessage.error(error?.response?.data?.message || error?.message || '提交失败')
  } finally {
    submitting.value = false
  }
}

async function approve(item: IssueReview) {
  if (deciding.value || !canReview(item)) return
  deciding.value = true
  try {
    const result = await ElMessageBox.prompt('可填写验收说明', '通过验收', {
      confirmButtonText: '通过',
      cancelButtonText: '取消',
      inputPlaceholder: '验收说明（可选）',
    })
    await approveIssueReview(item.id, result.value)
    ElMessage.success('验收已通过')
    await load()
    emit('updated')
  } catch (error: any) {
    if (error === 'cancel' || error === 'close') return
    if (error?.response?.status === 409) {
      await load()
      emit('updated')
    }
    if (!error?.mimoHandled) ElMessage.error(error?.message || '操作失败')
  } finally {
    deciding.value = false
  }
}

async function reject(item: IssueReview) {
  if (deciding.value || !canReview(item)) return
  deciding.value = true
  try {
    const result = await ElMessageBox.prompt('请填写打回原因', '打回验收', {
      confirmButtonText: '打回',
      cancelButtonText: '取消',
      inputPlaceholder: '打回原因',
      inputValidator: (value) => Boolean(value?.trim()) || '打回原因不能为空',
    })
    await rejectIssueReview(item.id, result.value)
    ElMessage.success('已打回')
    await load()
    emit('updated')
  } catch (error: any) {
    if (error === 'cancel' || error === 'close') return
    if (error?.response?.status === 409) {
      await load()
      emit('updated')
    }
    if (!error?.mimoHandled) ElMessage.error(error?.message || '操作失败')
  } finally {
    deciding.value = false
  }
}

function statusLabel(status: string) {
  return { PENDING: '待验收', APPROVED: '已通过', REJECTED: '已打回' }[status] || status
}

function statusType(status: string) {
  if (status === 'APPROVED') return 'success'
  if (status === 'REJECTED') return 'danger'
  return 'warning'
}

function formatTime(value?: string) {
  if (!value) return ''
  return value.replace('T', ' ').slice(0, 19)
}

watch(
  () => props.issueId,
  (id) => {
    dialogVisible.value = false
    form.completionNote = ''
    form.evidenceText = ''
    reviews.value = []
    if (!id) return
    void loadContext()
    void load()
  },
  { immediate: true },
)

/** 给详情页的「下一步」用：直接拉起提交验收弹窗，不用让用户自己找到这个 Tab 再点按钮 */
defineExpose({
  openSubmitDialog: () => {
    if (canSubmit.value) dialogVisible.value = true
    else ElMessage.info(submitBlocker.value || '正在核对验收权限，请查看验收页签')
  },
  reload: load,
  syncIssue: (snapshot: any) => { if (snapshot.id === props.issueId) issue.value = snapshot },
  mayDecide,
  canSubmit,
})
</script>

<style scoped>
.review-checklist { padding:12px; border-radius:12px; margin:8px 0 16px; background:var(--el-fill-color-light); }
.review-checklist ul { padding-left:20px; max-height:130px; overflow:auto; overflow-wrap:anywhere; line-height:1.6; }

.review-panel__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}
.review-panel__title {
  display: flex; align-items: center; gap: 12px; flex-wrap: wrap;
  font-weight: 700;
  color: var(--text-primary);
}
.review-panel__sub,
.muted {
  color: var(--text-secondary);
  font-size: 12px;
}
.review-card {
  border: 1px solid var(--border-color-light);
  border-radius: 10px;
  padding: 12px;
  margin-bottom: 10px;
}
.review-card__top,
.review-card__actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.review-card__note,
.review-card__result {
  margin-top: 8px;
  font-size: 13px;
  color: var(--text-regular);
  white-space: pre-wrap;
}
.review-card__result {
  color: var(--text-secondary);
}
.review-card__evidence {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
}
.review-card__evidence a {
  color: var(--el-color-primary);
  font-size: 12px;
}
.review-card__actions {
  justify-content: flex-end;
  margin-top: 10px;
}

/* 「为什么没有按钮」要说出来，否则看起来像功能坏了 */
.review-panel__why,
.review-panel__waiting {
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.review-panel__why {
  max-width: 320px;
  text-align: right;
}

.review-panel__header { padding:14px; background:var(--bg-subtle); border-radius:12px; flex-wrap:wrap }
.review-panel__header > div { flex:1 1 220px }
.review-panel__sub { margin-top:4px; line-height:1.6 }
.review-card { border-left:3px solid var(--border-color); padding:14px 16px; overflow-wrap:anywhere }
.review-panel__header + .review-card { border-left-color:var(--el-color-primary) }
.review-card__note { line-height:1.65 }
.review-card__result { padding-top:10px; border-top:1px solid var(--border-color) }
</style>
