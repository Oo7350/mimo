<template>
  <el-dialog :model-value="true" :title="item.kind === 'CHANGE' ? '审阅变更' : '核对验收'"
    width="min(680px, 94vw)" class="pending-decision" append-to-body
    :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy"
    @close="emit('close')">
    <div class="case-info">
      <span>{{ item.projectName }} · {{ item.issueKey }}</span>
      <strong>{{ item.issueTitle }}</strong>
    </div>
    <el-skeleton v-if="loading" :rows="4" animated />
    <el-alert v-else-if="failed" type="error" :closable="false">
      审阅资料加载失败 <el-button link type="primary" @click="load">重试</el-button>
    </el-alert>
    <el-alert v-else-if="!change && !review" type="info" :closable="false">
      这条记录已不在待处理列表中。<el-button link type="primary" @click="emit('refresh')">刷新工作台</el-button>
    </el-alert>
    <template v-else-if="change && impact">
      <h4>{{ change.applicantName }} 的变更理由 · 基于 v{{ change.baseVersion }}</h4>
      <p>{{ change.changeReason }}</p>
      <div class="changes">
        <strong>字段</strong><strong>变更前</strong><strong>变更后</strong>
        <template v-for="diff in change.diffs" :key="diff.field">
          <span>{{ fieldLabel(diff.field) }}</span>
          <span>{{ displayValue(diff.before) }}</span>
          <span>{{ displayValue(diff.after) }}</span>
        </template>
      </div>
      <h4>影响分析 <el-tag size="small" :type="riskType(impact.riskLevel)">{{ riskLabel(impact.riskLevel) }}</el-tag></h4>
      <p>涉及 {{ impact.affectedIssueCount }} 个工作项，已完成 {{ impact.completedTaskCount }} 个任务，工作量变化 {{ signedNumber(impact.workloadDelta) }} 故事点。</p>
      <p v-for="reason in impact.riskReasons" :key="reason">{{ reason }}</p>
      <details v-if="impact.affectedIssues.length">
        <summary>受影响工作项</summary>
        <p v-for="issue in impact.affectedIssues" :key="issue.id">{{ issue.issueKey }} · {{ issue.title }}</p>
      </details>
      <el-alert v-if="!change.canApprove || change.versionConflict" :closable="false" type="warning"
        :title="!change.canApprove ? '你没有这条申请的审批权限' : '版本已变化，请驳回并说明需要重新提交的内容'" />
    </template>
    <template v-else-if="review">
      <h4>{{ review.submitterName }} 的完成说明 · 第 {{ review.roundNo }} 轮</h4>
      <p>{{ review.completionNote || '未填写完成说明' }}</p>
      <h4>验收证据</h4>
      <p v-if="!review.evidenceUrls.length">未提供链接</p>
      <div v-for="(url,i) in review.evidenceUrls" :key="i">
        <a v-if="/^https?:\/\//i.test(url)" :href="url" target="_blank" rel="noopener noreferrer">{{ url }}</a>
        <span v-else>{{ url }}</span>
      </div>
      <p>验收通过后，仍需负责人将工作项标记完成。</p>
    </template>
    <template #footer>
      <div class="decision-actions">
        <el-button link type="primary" :disabled="busy" @click="emit('detail')">完整详情</el-button>
        <el-button :disabled="busy" @click="emit('close')">关闭</el-button>
        <template v-if="!loading && !failed && canDecide">
          <el-button type="danger" plain :disabled="busy" @click="emit('decide',false)">{{ change ? '驳回' : '打回' }}</el-button>
          <el-button type="primary" :disabled="busy || change?.versionConflict" @click="emit('decide',true)">通过</el-button>
        </template>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getIssueChangeRequestImpact, listIssueChangeRequests, listIssueReviews } from '@/api/issue-governance'
import type { IssueChangeRequest, IssueImpact, IssueReview } from '@/types/governance'
import type { PendingWorkbenchReview } from '@/types/workbench'
import { fieldLabel, displayValue, riskLabel, riskType, signedNumber } from '@/utils/governanceDisplay'
import { useUserStore } from '@/store/user'

const props = defineProps<{ item: PendingWorkbenchReview; busy: boolean }>()
const emit = defineEmits<{ close: []; detail: []; refresh: []; decide: [approve: boolean] }>()
const user = useUserStore()
const change = ref<IssueChangeRequest>()
const impact = ref<IssueImpact>()
const review = ref<IssueReview>()
const loading = ref(true)
const failed = ref(false)
const canDecide = computed(() => change.value
  ? change.value.canApprove && !!impact.value
  : !!review.value && !!user.userInfo?.id && review.value.submitterId !== user.userInfo.id)

async function load() {
  loading.value = true
  failed.value = false
  const { id, issueId, kind } = props.item
  try {
    if (kind === 'CHANGE') {
      const response = await listIssueChangeRequests(issueId)
      change.value = response.data.find(r => r.id === id && r.issueId === issueId && r.status === 'PENDING')
      if (change.value) {
        const result = await getIssueChangeRequestImpact(id)
        if (result.data?.requestId !== id || result.data.issueId !== issueId) throw new Error('影响分析与申请不匹配')
        impact.value = result.data
      }
    } else {
      const response = await listIssueReviews(issueId)
      review.value = response.data.find(r => r.id === id && r.issueId === issueId && r.status === 'PENDING')
    }
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>

<style scoped>
.case-info { display:grid; gap:4px; font-size:13px; color:var(--text-secondary); }
.case-info strong { font-size:18px; color:var(--text-primary); }
h4 { margin:18px 0 6px; display:flex; gap:8px; align-items:center; }
p { white-space:pre-wrap; margin:6px 0; line-height:1.6; }
summary, a { cursor:pointer; color:var(--color-primary); line-height:1.8; }
.changes { display:grid; grid-template-columns: minmax(52px, 18%) repeat(2,minmax(0,1fr)); margin:14px 0; }
.changes > * { padding:8px; border-bottom:1px solid var(--border-color); white-space:pre-wrap; }
.changes strong { background:var(--bg-subtle); }
.changes span:nth-child(3n) { color:var(--color-primary); font-weight:600; }
.decision-actions { display:flex; flex-wrap:wrap; gap:8px; align-items:center; }
.decision-actions .el-button { margin:0; }
.decision-actions .el-button:first-child { margin-right:auto; }
</style>
<style>
body .el-dialog.pending-decision { display:flex; flex-direction:column; margin:5vh auto; max-height:90dvh; }
.pending-decision > .el-dialog__body { overflow-y:auto; }
</style>
