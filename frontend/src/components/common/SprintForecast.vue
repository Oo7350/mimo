<template>
  <section v-if="active" class="forecast" aria-label="迭代交付预测">
    <div class="forecast-title">
      <strong v-if="forecast.projectedFinish">预计 {{ forecast.projectedFinish }} 完成</strong>
      <strong v-else-if="forecast.status === 'OVERDUE'">已过计划结束日，仍有未完成工作</strong>
      <strong v-else>{{ health.elapsedDays < 2 ? '首日暂不预测完成日' : '尚无已完成工作，无法推算完成日' }}</strong>
      <span>计划截止 {{ health.endDate }}</span>
    </div>
    <p>
      <span v-if="forecast.dailyPace != null">当前日均 {{ pace(forecast.dailyPace) }}。</span>
      <span v-if="forecast.requiredPace != null">按期完成还需日均 {{ pace(forecast.requiredPace) }}。</span>
      <span v-else-if="health.calculatedDate === health.endDate">今天是最后一天。</span>
      <span v-if="forecast.unestimatedCount">{{ forecast.unestimatedCount }} 项缺少有效估点，全部按项计算。</span>
      <span v-if="forecast.projectedFinish">按当前范围和已过自然日（含今天）估算。</span>
    </p>
    <details v-for="group in groups" :key="group.key">
      <summary>{{ group.title }} · {{ group.items.length }} {{ group.unit }}</summary>
      <ul>
        <li v-for="entry in group.items" :key="entry.key">
          <router-link v-if="entry.source" :to="target(entry.source)">
            {{ entry.source.issueKey }} {{ entry.source.title }}
          </router-link>
          <b v-if="entry.label">{{ entry.label }}</b>
          <router-link v-for="item in entry.items" :key="item.id" :to="target(item)">
            {{ item.issueKey }} {{ item.title }}
            <small>{{ owner(item) }} · {{ item.dueDate || '未设截止日' }}</small>
          </router-link>
        </li>
      </ul>
    </details>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ForecastIssue, ForecastItem, SprintForecast, SprintHealthVO } from '@/api/sprint'

const props = defineProps<{ health: SprintHealthVO, forecast: SprintForecast }>()
const active = computed(() => ['INSUFFICIENT', 'PROJECTED', 'OVERDUE'].includes(props.forecast.status))
const target = (item: ForecastIssue) => '/projects/' + props.health.projectId + '/board?issue=' + item.id
const owner = (item: ForecastItem) => item.assigneeId ? item.assigneeName || '成员 #' + item.assigneeId : '未指派'
const pace = (n: number) => (n < 0.01 ? '<0.01' : Number(n.toFixed(2))) +
  (props.health.trackingBasis === 'STORY_POINTS' ? ' 故事点' : ' 项')

interface Entry {
  key: number
  label?: string
  source?: ForecastIssue
  items: ForecastItem[]
}

const groups = computed(() => {
  const { calculatedDate, endDate } = props.health
  const late = (i: ForecastItem) => !!i.dueDate && i.dueDate < calculatedDate
  const items = [...props.forecast.items].sort((a, b) =>
    (a.dueDate || '9999').localeCompare(b.dueDate || '9999') || a.id - b.id)
  const sources = new Map<number, Entry>()
  const members = new Map<number, ForecastItem[]>()
  for (const item of items) {
    for (const source of item.blockers) {
      if (!sources.has(source.id)) sources.set(source.id, { key: source.id, source, items: [] })
      sources.get(source.id)!.items.push(item)
    }
    if (item.assigneeId) {
      if (!members.has(item.assigneeId)) members.set(item.assigneeId, [])
      members.get(item.assigneeId)!.push(item)
    }
  }
  const blockers = [...sources.values()].sort((a, b) => b.items.length - a.items.length)
    .map(entry => ({ ...entry, label: '影响 ' + entry.items.length + ' 项' }))
  const busy = [...members].map(([key, items]) => ({ key, items, overdue: items.filter(late).length }))
    .filter(m => m.items.length >= 8 || m.overdue >= 2)
    .sort((a, b) => b.overdue - a.overdue || b.items.length - a.items.length)
    .map(m => ({ ...m, label: owner(m.items[0]) + ' · 未完成 ' + m.items.length + ' 项，逾期 ' + m.overdue + ' 项' }))
  const list = (key: string, title: string, match: (i: ForecastItem) => boolean) => ({
    key, title, unit: '项', items: items.filter(match).map(item => ({ key: item.id, items: [item] })),
  })
  const result: { key: string, title: string, unit: string, items: Entry[] }[] = [
    { key: 'blockers', title: '阻塞来源', unit: '个', items: blockers },
    list('late', '已逾期', late),
    list('outside', '截止日晚于迭代结束日', i => !!i.dueDate && i.dueDate > endDate),
    list('unassigned', '未指派', i => !i.assigneeId),
    { key: 'busy', title: '本迭代负载较高', unit: '人', items: busy },
  ]
  return result.filter(group => group.items.length)
})
</script>

<style scoped>
.forecast {
  margin-top: 16px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--text-regular);
  overflow-wrap: anywhere;
}
.forecast-title { display: flex; flex-wrap: wrap; gap: 4px 16px; align-items: baseline; }
.forecast-title strong { color: var(--text-primary); font-size: 15px; }
.forecast p { margin: 4px 0 8px; }
.forecast details { border-top: 1px solid var(--border-color); }
.forecast summary { cursor: pointer; padding: 8px 0; font-weight: 600; }
.forecast ul { margin: 0; padding: 0 0 8px 12px; list-style: none; max-height: 320px; overflow: auto; }
.forecast a { display: block; padding: 7px 0; color: var(--el-color-primary); }
.forecast a:hover, .forecast a:focus-visible { text-decoration: underline; }
.forecast small { display: inline-block; color: var(--text-regular); font-size: 12px; }
.forecast b { display: block; margin-top: 4px; }
</style>
