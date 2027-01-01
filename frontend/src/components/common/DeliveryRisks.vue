<template>
  <section class="risks ov-card" aria-label="交付风险">
    <header>
      <strong>交付风险</strong>
      <el-button text size="small" :icon="Refresh" @click="$emit('refresh')">刷新概览</el-button>
    </header>
    <div class="metrics">
      <button v-for="g in groups" :key="g.key" :aria-pressed="selected === g.key"
        :class="{ warn:g.warn }" @click="choice = g.key">
        {{ g.label }} <b>{{ g.value }}</b>
      </button>
    </div>
    <div class="detail" aria-live="polite">
      <template v-if="selected === 'sprint'">
        <span v-if="failed || error">迭代数据加载失败，请刷新概览重试</span>
        <span v-else-if="busy">正在核对迭代进度…</span>
        <template v-else-if="health">
          <strong>{{ health.sprintName }}</strong> · 时间已用 {{ health.timeProgress }}%，工作完成 {{ health.workProgress }}%
          <p>{{ health.riskReasons.join('；') || '当前没有发现延期信号' }}</p>
        </template>
        <span v-else>项目暂无进行中的迭代</span>
        <router-link :to="base + '/sprints'">查看迭代 →</router-link>
      </template>
      <template v-else-if="selected === 'load'">
        <p>本项目未完成 ≥ 8 项或逾期 ≥ 2 项。展开成员可查看并重新指派工作项。</p>
        <details v-for="m in members" :key="m.id">
          <summary>{{ m.name }} · 未完成 {{ m.items.length }} 项，逾期 {{ m.late }} 项</summary>
          <router-link v-for="i in m.items" :key="i.id" :to="link(i)">{{ i.issueKey }} {{ i.title }}</router-link>
        </details>
        <span v-if="!members.length">暂无成员达到预警线</span>
      </template>
      <template v-else>
        <span v-if="!rows.length">暂无{{ current.label }}工作项</span>
        <div class="row" v-for="i in rows" :key="i.id">
          <router-link :to="link(i, selected === 'review')">{{ i.issueKey }} {{ i.title }}</router-link>
          <span v-if="selected === 'blocked'">先处理
            <router-link v-for="dep in blocked.get(i.id)" :key="dep.id" :to="link(dep)">{{ dep.issueKey }}</router-link>
          </span>
          <router-link v-else :to="link(i, selected === 'review')" class="info">{{ i.assigneeName || '未指派' }} · {{ selected === 'review' ? '查看验收 →' : i.dueDate + ' 到期' }}</router-link>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { delayMetric, getSprintHealth, type SprintHealthVO } from '@/api/sprint'
import type { IssueCard } from '@/types'

const props = defineProps<{
  projectId:number, issues:IssueCard[], today:string, pending:number[],
  sprintId?:number, loading:boolean, failed:boolean
}>()
defineEmits(['refresh'])
const base = computed(() => '/projects/' + props.projectId)
const link = (i:IssueCard, review=false) => base.value + '/board?issue=' + i.id + (review ? '&tab=reviews' : '')
const health = ref<SprintHealthVO>()
const error = ref(false)
const fetching = ref(false)
const busy = computed(() => fetching.value || (!props.sprintId && props.loading))
watch(() => props.sprintId, async (id, _, cleanup) => {
  let stale = false
  cleanup(() => { stale = true })
  health.value = undefined
  error.value = false
  fetching.value = !!id
  if (!id) return
  try {
    const res = await getSprintHealth(id)
    if (!stale) health.value = res.data
  } catch {
    if (!stale) error.value = true
  } finally {
    if (!stale) fetching.value = false
  }
}, { immediate:true })

const open = computed(() => props.issues.filter(i => i.status !== 'DONE'))
const late = (i:IssueCard) => !!i.dueDate && i.dueDate < props.today
const overdue = computed(() => open.value.filter(late).sort((a,b) => a.dueDate!.localeCompare(b.dueDate!)))
const reviews = computed(() => {
  const ids = new Set(props.pending)
  return props.issues.filter(i => ids.has(i.id))
})
const blocked = computed(() => {
  const unfinished = new Map(open.value.map(i => [i.id, i]))
  const result = new Map<number,IssueCard[]>()
  for (const i of open.value) {
    if (!i.dependencies) continue
    let ids:unknown
    try { ids = JSON.parse(i.dependencies) } catch { continue }
    if (!Array.isArray(ids)) continue
    const deps = [...new Set(ids.map(Number))].map(id => unfinished.get(id))
      .filter((d):d is IssueCard => !!d && d.id !== i.id)
    if (deps.length) result.set(i.id,deps)
  }
  return result
})
const members = computed(() => {
  const byId = new Map<number,IssueCard[]>()
  for (const i of open.value) {
    if (!i.assigneeId) continue
    if (!byId.has(i.assigneeId)) byId.set(i.assigneeId, [])
    byId.get(i.assigneeId)!.push(i)
  }
  return [...byId].map(([id, items]) => ({ id, items, name:items[0].assigneeName || '成员 #' + id, late:items.filter(late).length }))
    .filter(m => m.items.length >= 8 || m.late >= 2)
    .sort((a,b) => b.late-a.late || b.items.length-a.items.length)
})
const groups = computed(() => {
  const h = health.value
  const days = h?.estimatedDelayDays || 0
  return [
    { key:'late', label:'已逾期', value:overdue.value.length, warn:!!overdue.value.length },
    { key:'blocked', label:'受阻', value:blocked.value.size, warn:!!blocked.value.size },
    { key:'load', label:'高负载', value:members.value.length+' 人', warn:!!members.value.length },
    { key:'review', label:'待验收', value:reviews.value.length, warn:!!reviews.value.length },
    { key:'sprint', label:h ? delayMetric(h).label : '预计延期', warn:days > 0 || (!!h && h.healthLevel !== 'HEALTHY'),
      value:props.failed || error.value ? '加载失败' : busy.value ? '…' : !h ? '无迭代' : delayMetric(h).value },
  ]
})
const choice = ref('')
const current = computed(() => groups.value.find(g => g.key === choice.value) || groups.value.find(g => g.warn) || groups.value[0])
const selected = computed(() => current.value.key)
const rows = computed(() => selected.value === 'late' ? overdue.value : selected.value === 'review'
  ? reviews.value : open.value.filter(i => blocked.value.has(i.id)))
</script>

<style scoped>
.risks { margin-bottom:16px; container-type:inline-size; font-size:13px; color:var(--text-regular) }
header,.row,button { display:flex; align-items:center; justify-content:space-between; gap:8px }
header { font-size:15px; margin-bottom:10px }
.metrics { display:grid; grid-template-columns:repeat(5,minmax(0,1fr)); gap:8px }
.metrics button { flex-wrap:wrap; font:inherit; cursor:pointer; color:inherit; padding:10px; background:var(--bg-subtle); border:1px solid transparent; border-radius:10px }
.metrics button:is(:hover,[aria-pressed=true]) { border-color:var(--color-primary); background:var(--el-color-primary-light-9) }
b { font-size:15px }
.warn b { color:var(--el-color-danger) }
.detail { margin-top:10px; max-height:152px; overflow:auto; overflow-wrap:anywhere; line-height:1.8 }
.row { padding:6px 0; flex-wrap:wrap; border-bottom:1px solid var(--el-border-color-lighter) }
a { color:var(--el-color-primary); font-weight:600; margin-right:6px }
.info { font-weight:400; color:inherit; margin:0 }
a:hover { text-decoration:underline }
details a { display:block; padding:4px 16px }
summary { cursor:pointer; padding:4px 0 }
p { margin:0 0 4px }
@container (max-width:580px) {
  .metrics { grid-template-columns:repeat(2,minmax(0,1fr)) }
  .metrics button:last-child { grid-column:1/-1 }
}
</style>
