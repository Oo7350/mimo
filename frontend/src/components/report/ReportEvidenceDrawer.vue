<template>
  <el-drawer :model-value="true" append-to-body size="min(550px, 100vw)" title="统计依据"
    @closed="emit('close')" class="evidence-drawer">
    <section class="evidence">
      <p class="caption">{{ report.reportDate }} · {{ report.type === 'WEEKLY' ? '周报' : '日报' }} · 生成时记录</p>
      <p v-if="loading" role="status">正在读取统计明细…</p>
      <el-result v-else-if="failed" icon="warning" title="明细加载失败">
        <template #extra><el-button @click="load">重试</el-button></template>
      </el-result>
      <el-empty v-else-if="!items" description="这份旧报告未保存统计明细" />
      <el-empty v-else-if="!items.length" description="生成时没有可统计的工作项" />
      <template v-else>
        <div class="metrics" role="group" aria-label="查看统计分组">
          <button v-for="group in groups" :key="group.name" type="button"
            :aria-pressed="selected === group.name" @click="choose(group.name)">
            <span>{{ group.name }}</span><strong>{{ group.rows.length }}</strong>
          </button>
        </div>
        <p class="hint">期间完成按工作项去重。重开后仍计入期间完成，期末按当时状态归类。编辑正文不会更改这些数字。</p>
        <el-input v-model="keyword" clearable placeholder="搜索编号或标题" aria-label="搜索统计明细" />
        <el-empty v-if="!visible.length" description="没有符合条件的工作项" :image-size="70" />
        <article v-for="row in visible" :key="row.id">
          <button class="entry" type="button" :aria-expanded="expanded === row.id" @click="toggle(row)">
            <span class="key">{{ row.issueKey }}</span>
            <b>{{ selected === '期间完成' ? row.completionTitle : row.title }}</b>
            <span>{{ expanded === row.id ? '收起' : '核对' }}</span>
          </button>
          <div v-if="expanded === row.id" class="detail">
            <p>期末 · {{ labels[row.status] || row.status }} · {{ row.title }}</p>
            <p v-if="row.completedAt">完成于 {{ time(row.completedAt) }} · v{{ row.completionVersion }}
              · {{ row.approvedRound ? '第 ' + row.approvedRound + ' 轮验收通过' : '无通过记录' }}</p>
            <p v-if="row.completedAt">完成列 · {{ row.completionColumnName || '未记录列名' }}<span
              v-if="row.completionColumnId"> #{{ row.completionColumnId }}</span></p>
            <p>{{ row.completedAt ? '完成时' : '期末' }} · {{ row.sprintId ? '迭代 #' + row.sprintId : '未排期' }}
              · {{ row.assigneeId ? '指派人 #' + row.assigneeId : '未指派' }}</p>
            <h4>当前验收与变更</h4>
            <p v-if="pending">正在加载…</p>
            <p v-else-if="unavailable">暂时无法查看当前记录，生成时的明细仍可核对。</p>
            <template v-else>
              <p v-if="!reviews.length && !changes.length">暂无验收和变更记录</p>
              <p v-for="r in reviews" :key="'review'+r.id">第 {{ r.roundNo }} 轮 · {{ labels[r.status] || r.status }} · {{ r.reviewNote || r.completionNote }}</p>
              <p v-for="c in changes" :key="'change'+c.id">变更 #{{ c.id }} · {{ labels[c.status] || c.status }} · {{ c.changeReason }}</p>
              <router-link :to="'/projects/'+report.projectId+'/board?issue='+row.id" target="_blank" rel="noopener">打开工作项 ↗</router-link>
            </template>
          </div>
        </article>
      </template>
    </section>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getReportEvidence, type ReportEvidence } from '@/api/report'
import { listIssueReviews, listIssueChangeRequests } from '@/api/issue-governance'
import type { IssueReview, IssueChangeRequest } from '@/types/governance'

const props = defineProps<{ report: { id: number; projectId: number; reportDate: string; type: string } }>()
const emit = defineEmits<{ close: [] }>()
const loading = ref(true)
const failed = ref(false)
const items = ref<ReportEvidence[] | null>(null)
const keyword = ref('')
const selected = ref('期间完成')
const expanded = ref<number>()
const pending = ref(false)
const unavailable = ref(false)
const reviews = ref<IssueReview[]>([])
const changes = ref<IssueChangeRequest[]>([])
const labels: Record<string,string> = {
  TODO:'待办', IN_PROGRESS:'进行中', DONE:'已完成', APPROVED:'通过', REJECTED:'打回', PENDING:'待处理', CANCELLED:'已撤销',
}
const time = (value: string) => value.replace('T',' ').slice(0,19)
const groups = computed(() => {
  const rows = items.value || []
  return [
    { name:'期间完成', rows:rows.filter(r => r.completedAt) },
    { name:'期末完成', rows:rows.filter(r => r.status === 'DONE') },
    { name:'进行中', rows:rows.filter(r => r.status === 'IN_PROGRESS') },
    { name:'待办', rows:rows.filter(r => r.status === 'TODO' || (r.type === 'BUG' && r.bugStatus === 'NEW')) },
    { name:'缺陷', rows:rows.filter(r => r.type === 'BUG') },
    { name:'全部', rows },
  ]
})
const visible = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  return groups.value.find(g => g.name === selected.value)?.rows.filter(r =>
    [r.issueKey, r.title, r.completionTitle].join(' ').toLowerCase().includes(query)) || []
})
async function load() {
  loading.value = true
  failed.value = false
  try {
    items.value = (await getReportEvidence(props.report.id)).data
    if (!groups.value[0].rows.length) selected.value = '全部'
  } catch { failed.value = true }
  finally { loading.value = false }
}
let sequence = 0
function choose(name: string) {
  sequence++
  selected.value = name
  expanded.value = undefined
  keyword.value = ''
}
async function toggle(row: ReportEvidence) {
  const ticket = ++sequence
  expanded.value = expanded.value === row.id ? undefined : row.id
  if (!expanded.value) return
  pending.value = true
  unavailable.value = false
  try {
    const reviewList = await listIssueReviews(row.id)
    if (ticket !== sequence) return
    const changeList = await listIssueChangeRequests(row.id)
    if (ticket !== sequence) return
    reviews.value = reviewList.data || []
    changes.value = changeList.data || []
  } catch {
    if (ticket === sequence) unavailable.value = true
  } finally {
    if (ticket === sequence) pending.value = false
  }
}
onMounted(load)
</script>

<style scoped>
.evidence { color:var(--text-primary); font-size:14px; }
.caption,.hint { margin:0 0 16px; line-height:1.6; color:var(--text-secondary); }
.metrics { display:grid; grid-template-columns:repeat(3,1fr); gap:8px; margin-bottom:16px; }
.metrics button { border:1px solid var(--border-color); background:var(--bg-card); color:inherit; text-align:left; border-radius:12px; padding:12px; cursor:pointer; }
.metrics button[aria-pressed=true] { background:#075b58; color:white; border-color:#075b58; }
.metrics strong { display:block; font-size:24px; margin-top:6px; font-variant-numeric:tabular-nums; }
.entry { display:flex; gap:12px; align-items:center; width:100%; padding:16px 0; text-align:left; color:inherit; background:none; border:0; border-bottom:1px solid var(--border-color); cursor:pointer; }
.entry b { flex:1; overflow-wrap:anywhere; }
.entry span,.detail a { color:var(--el-color-primary); }
.key { max-width:32%; overflow-wrap:anywhere; }
.detail { background:var(--bg-subtle); padding:14px; line-height:1.7; overflow-wrap:anywhere; }
.detail p { margin:0 0 6px; }
.detail h4 { margin:14px 0 6px; }
</style>
