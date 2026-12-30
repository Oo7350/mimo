<template>
  <div class="governance-panel">
    <div class="governance-panel__header">
      <div>
        <div class="governance-panel__title">版本与变更</div>
        <div class="governance-panel__sub">
          当前版本 v{{ currentVersion }} · 活跃工作项的需求字段修改必须审批
        </div>
      </div>
      <el-button type="primary" :disabled="!latestVersion || hasPending" @click="openChangeDialog">
        申请变更
      </el-button>
    </div>

    <el-alert
      v-if="hasPending"
      type="warning"
      :closable="false"
      show-icon
      title="该工作项有待处理的变更申请"
      description="待审批期间不能重复提交新的变更。"
      style="margin-bottom: 14px"
    />

    <section class="governance-section">
      <div class="governance-section__title">变更申请</div>
      <el-empty
        v-if="!changeRequests.length"
        description="暂无变更申请"
        :image-size="60"
      />
      <div v-for="item in changeRequests" :key="item.id" class="request-card">
        <div class="request-card__top">
          <div>
            <b>基于 v{{ item.baseVersion }} 的变更申请</b>
            <span class="muted"> · {{ item.applicantName }} · {{ formatTime(item.createdAt) }}</span>
          </div>
          <div class="request-card__top-right">
            <el-button link type="primary" size="small" @click="openImpact(item)">
              影响分析
            </el-button>
            <el-tag :type="statusType(item.status)" size="small">
              {{ statusLabel(item.status) }}
            </el-tag>
          </div>
        </div>
        <div class="request-card__reason">{{ item.changeReason }}</div>
        <el-alert
          v-if="item.versionConflict && item.status === 'PENDING'"
          type="error"
          :closable="false"
          title="版本已变化，需要驳回后重新提交"
          style="margin: 10px 0"
        />
        <div class="diff-table">
          <div class="diff-row diff-row--head">
            <span>字段</span><span>变更前</span><span>变更后</span>
          </div>
          <div v-for="diff in item.diffs" :key="diff.field" class="diff-row">
            <span>{{ fieldLabel(diff.field) }}</span>
            <span class="diff-before">{{ displayValue(diff.before) }}</span>
            <span class="diff-after">{{ displayValue(diff.after) }}</span>
          </div>
        </div>
        <div v-if="item.reviewNote" class="request-card__note">
          审批说明：{{ item.reviewNote }}
        </div>
        <!-- v2.22.43：待审时明说"这条现在谁管"；申请人已停用也要标出来 -->
        <div v-if="item.status === 'PENDING'" class="request-card__hint">
          <el-tag v-if="item.applicantActive === false" type="info" size="small" effect="plain">
            申请人已停用
          </el-tag>
          <span v-if="item.reviewerHint" class="request-card__hint-text">{{ item.reviewerHint }}</span>
        </div>
        <!--
          v2.22.43：以前对所有人一律显示「撤回 / 通过 / 驳回」，点下去才知道 403 —— 界面在撒谎。
          现在只显示后端说"你能做"的那个：不能做就不给按钮，而不是给了再拒绝。
        -->
        <!-- v2.22.44：被驳回 / 撤回 / 作废之后，以前这里一个操作都没有 —— 想再提只能自己重打一遍 -->
        <div v-if="canResubmit(item)" class="request-card__actions">
          <el-button size="small" type="primary" plain @click="openResubmit(item.id)">
            基于这条重提
          </el-button>
        </div>
        <div v-if="item.status === 'PENDING'" class="request-card__actions">
          <el-button v-if="item.canWithdraw" size="small" @click="withdraw(item)">撤回</el-button>
          <el-button v-if="item.canApprove" size="small" type="success" @click="approve(item)">通过</el-button>
          <el-button v-if="item.canApprove" size="small" type="danger" @click="reject(item)">驳回</el-button>
          <el-button v-if="item.canVoid" size="small" type="warning" plain @click="voidRequest(item)">
            作废
          </el-button>
          <span v-if="!item.canWithdraw && !item.canApprove && !item.canVoid" class="muted">
            这条申请由 {{ item.applicantName || '申请人' }} 提交，你没有处理它的权限
          </span>
        </div>
      </div>
    </section>

    <section class="governance-section">
      <div class="governance-section__title">版本对比</div>
      <div class="version-compare">
        <el-select v-model="fromVersion" placeholder="选择旧版本" style="width: 150px">
          <el-option
            v-for="version in versions"
            :key="version.id"
            :label="`v${version.versionNo}`"
            :value="version.versionNo"
          />
        </el-select>
        <span class="muted">→</span>
        <el-select v-model="toVersion" placeholder="选择新版本" style="width: 150px">
          <el-option
            v-for="version in versions"
            :key="version.id"
            :label="`v${version.versionNo}`"
            :value="version.versionNo"
          />
        </el-select>
        <el-button :disabled="!fromVersion || !toVersion || fromVersion === toVersion" @click="loadDiff">
          对比
        </el-button>
      </div>
      <div v-if="versionDiffs.length" class="diff-table" style="margin-top: 12px">
        <div class="diff-row diff-row--head">
          <span>字段</span><span>旧值</span><span>新值</span>
        </div>
        <div v-for="diff in versionDiffs" :key="diff.field" class="diff-row">
          <span>{{ fieldLabel(diff.field) }}</span>
          <span class="diff-before">{{ displayValue(diff.before) }}</span>
          <span class="diff-after">{{ displayValue(diff.after) }}</span>
        </div>
      </div>
    </section>

    <section class="governance-section">
      <div class="governance-section__title">版本历史</div>
      <el-timeline>
        <el-timeline-item
          v-for="version in versions"
          :key="version.id"
          :timestamp="formatTime(version.createdAt)"
          placement="top"
        >
          <div class="version-item">
            <b>v{{ version.versionNo }}</b>
            <span>{{ version.changeSummary || version.source }}</span>
            <span class="muted"> · {{ version.operatorName }}</span>
          </div>
        </el-timeline-item>
      </el-timeline>
    </section>

    <el-dialog class="issue-submission" top="4vh" :close-on-click-modal="false" v-model="changeDialogVisible" title="提交需求变更" width="min(620px, 94vw)" append-to-body>
      <!-- v2.22.44：基于某条被驳回/撤回/作废的申请重提时，先说清"上次为什么没过"和"这几项现在是什么值" -->
      <el-alert
        v-if="resubmitDraft"
        :closable="false"
        :type="resubmitDraft.canResubmit ? 'info' : 'warning'"
        show-icon
        style="margin-bottom: 12px"
      >
        <template #title>
          基于「{{ resubmitDraft.issueKey }}」那条{{ statusText(resubmitDraft.originalStatus) }}的申请重提
        </template>
        <div class="resubmit-note">
          <div v-if="resubmitDraft.previousReviewNote">
            上次的说明：{{ resubmitDraft.previousReviewNote }}
          </div>
          <div v-if="resubmitDraft.why">{{ resubmitDraft.why }}</div>
        </div>
      </el-alert>
      <el-table
        v-if="resubmitDraft && resubmitDraft.fields.length"
        :data="resubmitDraft.fields"
        size="small"
        class="resubmit-table"
      >
        <el-table-column label="字段" width="110">
          <template #default="{ row }">{{ fieldLabel(row.field) }}</template>
        </el-table-column>
        <el-table-column label="现在是什么值" min-width="150">
          <template #default="{ row }">{{ displayValue(row.atNow) }}</template>
        </el-table-column>
        <el-table-column label="这条申请想改成" min-width="150">
          <template #default="{ row }">{{ displayValue(row.proposed) }}</template>
        </el-table-column>
        <el-table-column label="情况" width="150">
          <template #default="{ row }">
            <el-tag :type="driftType(row.status)" size="small" effect="plain">
              {{ driftLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
      <el-form label-position="top">
        <details class="change-preview" v-if="latestVersion">
          <summary>{{ Object.keys(proposedChanges).length ? '核对本次变更 · ' + Object.keys(proposedChanges).map(fieldLabel).join('、') : '尚未修改需求字段' }}</summary>
          <div v-for="(value, field) in proposedChanges" :key="field">
            <strong>{{ fieldLabel(String(field)) }}</strong>
            <del>{{ displayValue(latestVersion.snapshot[field]) }}</del>
            <span>{{ displayValue(value) }}</span>
          </div>
        </details>
        <el-form-item label="变更理由" required>
          <el-input
            v-model="changeForm.changeReason"
            type="textarea"
            :rows="3"
            placeholder="说明为什么要变更，以及影响范围"
          />
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="changeForm.title" />
        </el-form-item>
        <el-row :gutter="12">
          <el-col :xs="24" :sm="8">
            <el-form-item label="优先级">
              <el-select v-model="changeForm.priority" style="width: 100%">
                <el-option label="最高" value="HIGHEST" />
                <el-option label="高" value="HIGH" />
                <el-option label="中" value="MEDIUM" />
                <el-option label="低" value="LOW" />
                <el-option label="最低" value="LOWEST" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="截止日期">
              <el-date-picker
                v-model="changeForm.dueDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="故事点">
              <el-input-number v-model="changeForm.storyPoints" :min="0" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="描述">
          <el-input v-model="changeForm.description" type="textarea" :rows="5" />
        </el-form-item>
        <el-form-item label="验收标准（每行一条）">
          <el-input
            v-model="changeForm.acceptanceText"
            type="textarea"
            :rows="4"
            placeholder="每行一条验收标准"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="changeDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" :disabled="!Object.keys(proposedChanges).length" @click="submitChange">提交审批</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="impactVisible"
      :title="`变更影响分析${impact ? ' · ' + impact.issueKey : ''}`"
      width="820px"
      append-to-body
    >
      <div v-loading="impactLoading" class="impact-dialog">
        <template v-if="impact">
          <div class="impact-header">
            <div>
              <b>{{ impact.issueTitle }}</b>
              <div class="muted">
                只读计算，不会修改任务、Sprint 或变更申请数据
              </div>
            </div>
            <el-tag :type="riskType(impact.riskLevel)" effect="dark" size="large">
              {{ riskLabel(impact.riskLevel) }}
            </el-tag>
          </div>

          <div class="impact-stats">
            <div class="impact-stat">
              <span>受影响工作项</span>
              <b>{{ impact.affectedIssueCount }}</b>
            </div>
            <div class="impact-stat">
              <span>其中任务</span>
              <b>{{ impact.affectedTaskCount }}</b>
            </div>
            <div class="impact-stat">
              <span>已完成 / 返工风险</span>
              <b>{{ impact.completedTaskCount }}</b>
            </div>
            <div class="impact-stat">
              <span>故事点变化</span>
              <b>{{ signedNumber(impact.storyPointDelta) }}</b>
            </div>
          </div>

          <div class="impact-grid">
            <div class="impact-field">
              <span>Sprint 范围</span>
              <b>
                {{ impact.currentSprintName || '未分配' }}
                <template v-if="impact.sprintScopeChanged">
                  → {{ impact.proposedSprintName || '未分配' }}
                </template>
              </b>
            </div>
            <div class="impact-field">
              <span>截止日期</span>
              <b>
                {{ impact.currentDueDate || '未设置' }}
                <template v-if="impact.currentDueDate !== impact.proposedDueDate">
                  → {{ impact.proposedDueDate || '未设置' }}
                </template>
              </b>
            </div>
            <div class="impact-field">
              <span>进行中 Sprint</span>
              <b>{{ impact.activeSprintAffected ? '受影响' : '不受影响' }}</b>
            </div>
            <div class="impact-field">
              <span>工作量变化</span>
              <b>{{ signedNumber(impact.workloadDelta) }} 故事点</b>
            </div>
          </div>

          <section class="impact-section">
            <div class="impact-section__title">风险原因</div>
            <div v-if="impact.riskReasons.length" class="risk-list">
              <div v-for="reason in impact.riskReasons" :key="reason" class="risk-item">
                <span class="risk-dot"></span>
                {{ reason }}
              </div>
            </div>
            <el-empty v-else description="未识别到明显风险" :image-size="50" />
          </section>

          <section v-if="impact.affectedSprints.length" class="impact-section">
            <div class="impact-section__title">涉及 Sprint</div>
            <div class="sprint-list">
              <el-button
                v-for="sprint in impact.affectedSprints"
                :key="sprint.id"
                size="small"
                :type="sprint.active ? 'warning' : 'default'"
                plain
                @click="openSprint(sprint.id)"
              >
                {{ sprint.name }}
                <span v-if="sprint.active"> · 进行中</span>
              </el-button>
            </div>
          </section>

          <section class="impact-section">
            <div class="impact-section__title">受影响工作项</div>
            <el-table
              v-if="impact.affectedIssues.length"
              :data="impact.affectedIssues"
              size="small"
              max-height="280"
              @row-click="openIssue"
            >
              <el-table-column prop="issueKey" label="编号" width="100" />
              <el-table-column prop="title" label="标题" min-width="220" show-overflow-tooltip />
              <el-table-column prop="type" label="类型" width="80" />
              <el-table-column label="关系" width="100">
                <template #default="{ row }">{{ relationLabel(row.relation) }}</template>
              </el-table-column>
              <el-table-column label="Sprint" min-width="120">
                <template #default="{ row }">{{ row.sprintName || '未分配' }}</template>
              </el-table-column>
              <el-table-column label="状态" width="90">
                <template #default="{ row }">
                  <el-tag v-if="row.completed" type="success" size="small">已完成</el-tag>
                  <span v-else>{{ row.status || '未设置' }}</span>
                </template>
              </el-table-column>
            </el-table>
            <el-empty v-else description="未发现关联任务或下游依赖项" :image-size="50" />
          </section>
        </template>
      </div>
      <template #footer>
        <el-button @click="impactVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { fieldLabel, displayValue, riskLabel, riskType, signedNumber, relationLabel } from '@/utils/governanceDisplay'
import { wasReported } from '@/api/request'

import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  approveIssueChangeRequest,
  diffIssueVersions,
  getIssueChangeRequestImpact,
  listIssueChangeRequests,
  listIssueVersions,
  rejectIssueChangeRequest,
  submitIssueChangeRequest,
  withdrawIssueChangeRequest,
  voidIssueChangeRequest,
  getIssueChangeRequestDraft,
} from '@/api/issue-governance'
import type {
  AffectedIssue,
  FieldDiff,
  IssueChangeRequest,
  IssueImpact,
  IssueVersion,
  ResubmitDraft,
} from '@/types/governance'

const props = defineProps<{ issueId: number; projectId?: number; issue: any }>()
const emit = defineEmits(['updated'])
const route = useRoute()
const router = useRouter()

const versions = ref<IssueVersion[]>([])
const changeRequests = ref<IssueChangeRequest[]>([])
const versionDiffs = ref<FieldDiff[]>([])
const fromVersion = ref<number>()
const toVersion = ref<number>()
const changeDialogVisible = ref(false)
const submitting = ref(false)
const impactVisible = ref(false)
const impactLoading = ref(false)
const impact = ref<IssueImpact>()

const latestVersion = computed(() => versions.value[0])
const currentVersion = computed(() => latestVersion.value?.versionNo || 0)

/** v2.22.44：基于某条旧申请重提时的草稿（后端算好"现在是什么值"） */
const resubmitDraft = ref<ResubmitDraft | null>(null)

const changeForm = reactive({
  title: '',
  description: '',
  priority: 'MEDIUM',
  dueDate: '',
  storyPoints: undefined as number | undefined,
  acceptanceText: '',
  changeReason: '',
})

/** 从「我的申请」点"重提"跳过来时，地址上带着 ?resubmit=<id> */
async function applyResubmitFromRoute() {
  const raw = route.query.resubmit
  const id = Number(Array.isArray(raw) ? raw[0] : raw)
  if (!id || !props.issueId) return
  if (!versions.value.length) await load()
  await openResubmit(id)
}

let requestSeq = 0
let deferred = false
async function load(background = false) {
  const seq = ++requestSeq
  const id = props.issueId
  if (!props.issueId) return
  const [versionRes, changeRes] = await Promise.all([
    listIssueVersions(props.issueId),
    listIssueChangeRequests(props.issueId),
  ])
  if (seq !== requestSeq || id !== props.issueId) return
  if (background && changeDialogVisible.value) {
    deferred = true
    return
  }
  versions.value = versionRes.data || []
  changeRequests.value = changeRes.data || []
  if (versions.value.length > 1) {
    toVersion.value = versions.value[0]?.versionNo
    fromVersion.value = versions.value[1]?.versionNo
  } else if (versions.value.length === 1) {
    fromVersion.value = versions.value[0]?.versionNo
    toVersion.value = versions.value[0]?.versionNo
  }
}

/** 只有"死了"的申请才谈得上重提：待审的等结果，通过的没必要 */
function canResubmit(item: IssueChangeRequest) {
  return ['REJECTED', 'WITHDRAWN', 'VOIDED'].includes(item.status)
}

function driftLabel(status: string) {
  return {
    ALREADY_APPLIED: '现在已经是这个值',
    DRIFTED: '之后被人改过',
    UNCHANGED: '没动过',
    BASELINE_UNKNOWN: '查不到当时的版本',
  }[status] || status
}

function driftType(status: string) {
  if (status === 'ALREADY_APPLIED') return 'success'
  if (status === 'DRIFTED') return 'warning'
  return 'info'
}

function statusText(status: string) {
  return { REJECTED: '被驳回', WITHDRAWN: '已撤回', VOIDED: '被作废' }[status] || status
}

/**
 * 「基于这条重提」：把那条申请要改的字段原样带回来，**并按现在的值重算**。
 *
 * 不这么做的话，重提就是"凭记忆重打一遍"，而且这期间别人改过的字段会被当成"没变"。
 */
async function openResubmit(requestId: number) {
  try {
    const { data } = await getIssueChangeRequestDraft(requestId)
    resubmitDraft.value = data
    if (!data.canResubmit) {
      // 不能提也得把话说清（要改的都生效了 / 又有一条在审），而不是给个点不动的按钮
      changeDialogVisible.value = true
      return
    }
    const now = latestVersion.value?.snapshot || {}
    const want = data.resubmitFields || {}
    const pick = (field: string) => (field in want ? want[field] : (now as any)[field])
    Object.assign(changeForm, {
      title: pick('title') ?? (props.issue?.title || ''),
      description: pick('description') ?? (props.issue?.description || ''),
      priority: pick('priority') || (props.issue?.priority || 'MEDIUM'),
      dueDate: pick('dueDate') || '',
      storyPoints: pick('storyPoints') ?? undefined,
      acceptanceText: Array.isArray(pick('acceptanceCriteria'))
        ? (pick('acceptanceCriteria') as any[]).map((x) => x?.text || '').filter(Boolean).join('\n')
        : '',
      changeReason: data.changeReason || '',
    })
    changeDialogVisible.value = true
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '拿不到这条申请的原始内容')
  }
}

const hasPending = computed(() => changeRequests.value.some(item => item.status === 'PENDING'))
watch(changeDialogVisible, open => {
  if (!open && deferred) {
    deferred = false
    if (!submitting.value) void load()
  }
})
defineExpose({ hasPending, openChangeDialog, sync: () => load(true) })

function openChangeDialog() {
  if (!latestVersion.value || hasPending.value) return
  resubmitDraft.value = null
  Object.assign(changeForm, {
    title: props.issue?.title || '',
    description: props.issue?.description || '',
    priority: props.issue?.priority || 'MEDIUM',
    dueDate: props.issue?.dueDate || '',
    storyPoints: props.issue?.storyPoints ?? undefined,
    acceptanceText: Array.isArray(latestVersion.value?.snapshot?.acceptanceCriteria)
      ? (latestVersion.value?.snapshot?.acceptanceCriteria as any[])
          .map((item) => item?.text || '')
          .filter(Boolean)
          .join('\n')
      : '',
    changeReason: '',
  })
  changeDialogVisible.value = true
}

function normalized(value: unknown) {
  if (value === '' || value === undefined) return null
  return value
}

const proposedChanges = computed<Record<string, unknown>>(() => {
  if (!latestVersion.value) return {}
  const snapshot = latestVersion.value.snapshot
  const proposed: Record<string, unknown> = {}
  const fields: Array<keyof typeof changeForm> = [
    'title',
    'description',
    'priority',
    'dueDate',
    'storyPoints',
  ]
  fields.forEach((field) => {
    if (normalized(changeForm[field]) !== normalized(snapshot[field])) {
      proposed[field] = normalized(changeForm[field])
    }
  })
  const existing = Array.isArray(snapshot.acceptanceCriteria)
    ? (snapshot.acceptanceCriteria as any[])
    : []
  const acceptanceCriteria = changeForm.acceptanceText
    .split(/\r?\n/)
    .map((text) => text.trim())
    .filter(Boolean)
    .map((text, index) => ({
      ...(existing[index] || {}),
      id: existing[index]?.id || `ac-${Date.now()}-${index}`,
      text,
      done: Boolean(existing[index]?.done),
    }))
  if (JSON.stringify(acceptanceCriteria) !== JSON.stringify(existing)) {
    proposed.acceptanceCriteria = acceptanceCriteria
  }
  return proposed
})

async function submitChange() {
  if (submitting.value || !latestVersion.value) return
  const proposed = proposedChanges.value
  if (!changeForm.changeReason.trim()) {
    ElMessage.warning('请填写变更理由')
    return
  }
  if (!Object.keys(proposed).length) {
    ElMessage.info('没有检测到字段变化')
    return
  }
  submitting.value = true
  try {
    await submitIssueChangeRequest(props.issueId, {
      baseVersion: currentVersion.value,
      proposedChanges: proposed,
      changeReason: changeForm.changeReason.trim(),
    })
    ElMessage.success('变更申请已提交')
    changeDialogVisible.value = false
    resubmitDraft.value = null
    await load()
    emit('updated')
  } catch (error: any) {
    if (!wasReported(error)) ElMessage.error(error?.response?.data?.message || error?.message || '提交失败')
  } finally {
    submitting.value = false
  }
}

async function approve(item: IssueChangeRequest) {
  try {
    const result = await ElMessageBox.prompt('可填写审批说明', '通过变更申请', {
      confirmButtonText: '通过',
      cancelButtonText: '取消',
      inputPlaceholder: '审批说明（可选）',
    })
    await approveIssueChangeRequest(item.id, result.value)
    ElMessage.success('变更已应用')
    await load()
    emit('updated')
  } catch (error: any) {
    if (error === 'cancel' || error === 'close') return
    if (!wasReported(error)) ElMessage.error(error?.response?.data?.message || error?.message || '审批失败')
  }
}

async function reject(item: IssueChangeRequest) {
  try {
    const result = await ElMessageBox.prompt('请填写驳回原因', '驳回变更申请', {
      confirmButtonText: '驳回',
      cancelButtonText: '取消',
      inputPlaceholder: '驳回原因',
      inputValidator: (value) => Boolean(value?.trim()) || '驳回原因不能为空',
    })
    await rejectIssueChangeRequest(item.id, result.value)
    ElMessage.success('已驳回')
    await load()
  } catch (error: any) {
    if (error === 'cancel' || error === 'close') return
    if (!wasReported(error)) ElMessage.error(error?.response?.data?.message || error?.message || '操作失败')
  }
}

/**
 * 作废（v2.22.43）：中性收尾 —— 不通过、不驳回，只把被它焊住的那张卡解开。
 * 必须填原因：申请人收到通知后得知道"为什么没了"。
 */
async function voidRequest(item: IssueChangeRequest) {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt(
      '作废不是驳回、也不是通过 —— 只是把这条申请收掉，让这张卡可以重新提交。申请人会看到你写的原因。',
      '作废变更申请',
      { confirmButtonText: '作废', cancelButtonText: '算了', inputPlaceholder: '例如：申请人已离职' },
    )
    reason = (result.value || '').trim()
  } catch {
    return
  }
  if (!reason) {
    ElMessage.warning('要写原因才能作废')
    return
  }
  try {
    await voidIssueChangeRequest(item.id, reason)
    ElMessage.success('已作废，这张卡现在可以重新提交变更')
    await load()
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '作废失败')
  }
}

async function withdraw(item: IssueChangeRequest) {
  try {
    await ElMessageBox.confirm('确定撤回这条变更申请吗？', '撤回申请', {
      type: 'warning',
    })
    await withdrawIssueChangeRequest(item.id)
    ElMessage.success('已撤回')
    await load()
  } catch (error: any) {
    if (error === 'cancel' || error === 'close') return
    if (!wasReported(error)) ElMessage.error(error?.response?.data?.message || error?.message || '撤回失败')
  }
}

async function openImpact(item: IssueChangeRequest) {
  impactVisible.value = true
  impactLoading.value = true
  impact.value = undefined
  try {
    const res = await getIssueChangeRequestImpact(item.id)
    impact.value = res.data
  } catch (error: any) {
    if (!wasReported(error)) ElMessage.error(error?.response?.data?.message || error?.message || '影响分析加载失败')
    impactVisible.value = false
  } finally {
    impactLoading.value = false
  }
}

function openIssue(issue: AffectedIssue) {
  const projectId = props.projectId || props.issue?.projectId
  if (!projectId) return
  impactVisible.value = false
  router.push({ path: `/projects/${projectId}/board`, query: { issue: issue.id } })
}

function openSprint(sprintId: number) {
  const projectId = props.projectId || props.issue?.projectId
  if (!projectId) return
  impactVisible.value = false
  router.push(`/projects/${projectId}/sprints/${sprintId}/burndown`)
}

async function loadDiff() {
  if (!fromVersion.value || !toVersion.value) return
  const res = await diffIssueVersions(props.issueId, fromVersion.value, toVersion.value)
  versionDiffs.value = res.data || []
}

function statusLabel(status: string) {
  // 作废：既不是撤回（申请人主动），也不是驳回（审批人否决）—— 是"这条不作数了"
  if (status === 'VOIDED') return '已作废'
  return { PENDING: '待审批', APPROVED: '已通过', REJECTED: '已驳回', WITHDRAWN: '已撤回' }[status] || status
}

function statusType(status: string) {
  if (status === 'APPROVED') return 'success'
  if (status === 'REJECTED') return 'danger'
  if (status === 'WITHDRAWN') return 'info'
  return 'warning'
}

function formatTime(value?: string) {
  if (!value) return ''
  return value.replace('T', ' ').slice(0, 19)
}

// 先按正常流程加载，再看地址上有没有 ?resubmit=（从「我的申请」点"重提"跳过来）
watch(() => props.issueId, async (id) => {
  if (!id) return
  await load()
  await applyResubmitFromRoute()
}, { immediate: true })
</script>

<style scoped>
.change-preview { padding:12px; margin-bottom:16px; border-radius:12px; background:var(--el-fill-color-light); overflow-wrap:anywhere; }
.change-preview summary { cursor:pointer; color:var(--el-color-primary); font-weight:600; }
.change-preview > div { display:grid; gap:4px; margin-top:12px; white-space:pre-wrap; }
.change-preview del { color:var(--el-text-color-secondary); }

.governance-panel__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}
.governance-panel__title,
.governance-section__title {
  font-weight: 700;
  color: var(--text-primary);
}
.governance-panel__sub,
.muted {
  color: var(--text-secondary);
  font-size: 12px;
}
.governance-section {
  margin-bottom: 22px;
}
.governance-section__title {
  font-size: 14px;
  margin-bottom: 10px;
}
.request-card {
  border: 1px solid var(--border-color-light);
  border-radius: 10px;
  padding: 12px;
  margin-bottom: 10px;
}
.request-card__top,
.resubmit-note {
  line-height: 1.7;
}
.resubmit-table {
  margin-bottom: 14px;
}
.request-card__hint {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 8px 0 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  flex-wrap: wrap;
}
.request-card__hint-text {
  line-height: 1.6;
}
.request-card__actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.request-card__top-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.request-card__reason {
  margin-top: 8px;
  font-size: 13px;
  color: var(--text-regular);
}
.request-card__note {
  margin-top: 8px;
  font-size: 12px;
  color: var(--text-secondary);
}
.request-card__actions {
  justify-content: flex-end;
  margin-top: 10px;
}
.diff-table {
  border: 1px solid var(--border-color-light);
  border-radius: 8px;
  overflow: hidden;
  margin-top: 10px;
}
.diff-row {
  display: grid;
  grid-template-columns: 110px 1fr 1fr;
  gap: 10px;
  padding: 7px 10px;
  border-bottom: 1px solid var(--border-color-light);
  font-size: 12px;
}
.diff-row:last-child {
  border-bottom: 0;
}
.diff-row--head {
  background: var(--bg-subtle);
  font-weight: 600;
}
.diff-before {
  color: #c45656;
}
.diff-after {
  color: #258f67;
}
.version-compare {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.version-item {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}
.impact-dialog {
  min-height: 120px;
}
.impact-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--border-color-light);
}
.impact-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  margin: 14px 0;
}
.impact-stat {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-subtle);
}
.impact-stat span,
.impact-field span {
  color: var(--text-secondary);
  font-size: 12px;
}
.impact-stat b {
  font-size: 20px;
  color: var(--text-primary);
}
.impact-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}
.impact-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px 12px;
  border: 1px solid var(--border-color-light);
  border-radius: 8px;
}
.impact-field b {
  font-size: 13px;
  color: var(--text-primary);
}
.impact-section {
  margin-top: 18px;
}
.impact-section__title {
  margin-bottom: 8px;
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}
.risk-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.risk-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 9px 11px;
  border-radius: 8px;
  color: var(--text-regular);
  background: var(--bg-subtle);
  font-size: 13px;
}
.risk-dot {
  flex: 0 0 auto;
  width: 6px;
  height: 6px;
  margin-top: 6px;
  border-radius: 50%;
  background: #e6a23c;
}
.sprint-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
@media (max-width: 700px) {
  .impact-stats,
  .impact-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
