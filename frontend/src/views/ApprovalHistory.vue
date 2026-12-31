<template>
  <section v-loading="loading && rows.length > 0" class="history" aria-label="审批历史">
    <div class="filters">
      <el-select v-model="filter" aria-label="处理结果" @change="first">
        <el-option v-for="(name,key) in labels" :key="key" :label="name" :value="key" />
      </el-select>
      <el-input v-model="search" placeholder="输入申请编号" aria-label="申请编号" clearable
        @clear="first" @keyup.enter="first" />
      <el-button :disabled="loading" @click="first">查询</el-button>
    </div>
    <el-skeleton v-if="loading && !rows.length" :rows="5" animated />
    <div v-else-if="failed" role="alert">历史记录加载失败 <el-button link type="primary" @click="load">重试</el-button></div>
    <el-empty v-else-if="!rows.length" :description="filter==='FAILED' ? '没有匹配的执行失败记录' : '没有匹配的审批历史'" />
    <template v-else>
      <article v-for="r in rows" :key="r.id">
        <header>
          <strong>#{{ r.id }} · {{ r.title }}</strong>
          <el-tag :type="r.execStatus === 'FAILED' ? 'danger' : 'info'">
            {{ labels[r.status] }}{{ r.execStatus === 'FAILED' ? ' · 执行失败' : '' }}
          </el-tag>
        </header>
        <p>{{ r.teamName || '团队 #' + r.teamId }} · {{ r.requesterUsername || '申请人 #' + r.requesterId }}</p>
        <div v-if="r.execStatus === 'FAILED'" class="problem">
          <div>{{ r.execError || '未记录失败原因' }}</div>
          <el-button type="danger" plain size="small" :disabled="loading || actingId !== null"
            @click="handleDecision(r,true,true)">重新执行</el-button>
        </div>
        <details>
          <summary>处理时间线 · {{ time(r.lastExecAt || r.approvedAt || r.updatedAt) }}</summary>
          <p>{{ approvalImpact(r) }}</p>
          <ol>
            <li><time>{{ time(r.createdAt) }}</time>提交申请</li>
            <li><time>{{ time(r.approvedAt || r.updatedAt) }}</time>{{ r.approverUsername }} {{ labels[r.status] }} {{ r.rejectReason }}</li>
            <li v-if="r.status === 'APPROVED'">
              <time>{{ time(r.lastExecAt) }}</time>{{ r.execStatus === 'FAILED' ? '最近执行失败' : r.execStatus === 'SUCCESS' ? '最近执行成功' : '未记录执行结果' }}
              <template v-if="r.execAttempts"> · 累计 {{ r.execAttempts }} 次</template>
            </li>
          </ol>
        </details>
      </article>
      <el-pagination v-if="total > 10" :current-page="page" :page-size="10" :total="total"
        layout="prev, pager, next" :pager-count="5" small @current-change="changePage" />
    </template>
  </section>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { approvalImpact, useApprovalDecision } from '@/composables/useApprovalDecision'
import { getApprovalHistory, type HistoryRow } from '@/api/approval'

const labels:Record<string,string> = { ALL:'全部已处理', FAILED:'执行失败', APPROVED:'已通过', REJECTED:'已拒绝', WITHDRAWN:'已撤回', EXPIRED:'已过期' }
const filter = ref('ALL')
const search = ref('')
const page = ref(1)
const total = ref(0)
const rows = ref<HistoryRow[]>([])
const loading = ref(false)
const failed = ref(false)
const time = (value?:string) => value ? value.replace('T',' ').slice(0,19) : '时间未记录'
let id:number | undefined
let sequence = 0
const { actingId, handleDecision, failures } = useApprovalDecision(async () => {
  if (failures.value.length) ElMessage.warning('重新执行仍未成功，请核对失败原因')
  failures.value = []
  await load()
})
function first() {
  const raw = search.value.trim().replace(/^#/,'')
  if (raw && (!/^[1-9]\d*$/.test(raw) || !Number.isSafeInteger(Number(raw)))) {
    ElMessage.warning('请输入有效的申请编号')
    return
  }
  id = raw ? Number(raw) : undefined
  changePage(1)
}
function changePage(n:number) {
  page.value = n
  void load()
}
async function load():Promise<void> {
  const current = ++sequence
  loading.value = true
  failed.value = false
  try {
    const { data } = await getApprovalHistory({ page:page.value, filter:filter.value, id })
    if (current !== sequence) return
    total.value = data.total
    if (!data.records.length && page.value > 1) {
      changePage(Math.max(1, Math.ceil(data.total/10)))
      return
    }
    rows.value = data.records
  } catch {
    if (current === sequence) failed.value = true
  } finally {
    if (current === sequence) loading.value = false
  }
}
onMounted(load)
</script>

<style scoped>
.history { font-size:14px; overflow-wrap:anywhere }
.filters,header,.problem { display:flex; align-items:center; gap:12px; flex-wrap:wrap }
.filters { margin-bottom:16px }
.filters .el-select { width:148px }
.filters .el-input { flex:1 1 120px; max-width:290px }
article { background:var(--bg-card,var(--el-bg-color)); border:1px solid var(--border-color); border-radius:14px; padding:16px; margin-bottom:12px }
header,.problem { justify-content:space-between }
p,time { color:var(--text-secondary); font-size:13px }
p { margin:8px 0 }
.problem { background:var(--el-color-danger-light-9); padding:12px; border-radius:8px; margin:12px 0 }
.problem div { flex:1 1 180px }
summary { cursor:pointer; color:var(--color-primary); font-weight:600; font-size:13px }
ol { margin:12px 0 0 6px; padding-left:17px; border-left:1px solid var(--border-color); list-style:none }
li { position:relative; line-height:1.8; margin-top:8px }
li::before { content:''; position:absolute; left:-21px; top:9px; background:var(--color-primary); width:7px; height:7px; border-radius:50% }
time { display:inline-block; min-width:156px }
@media (max-width:600px) {
  time { display:block }
  .filters { gap:8px }
  .filters .el-select { width:100% }
  .filters .el-input { max-width:none }
}
</style>
