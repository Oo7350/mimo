<template>
  <el-empty v-if="!rows.length" description="当前没有已排期的工作项" />
  <div v-else class="timeline">
    <div class="timeline-head"><strong>工作项 / 计划起止</strong><span class="ticks"><span v-for="tick in ticks" :key="tick.offset" :style="{left:tick.position}">{{ tick.label }}</span></span></div>
    <div class="timeline-body">
      <button v-for="row in rows" :key="row.id" :title="row.info" @click="$emit('open',row.id)">
        <span class="task"><strong>{{ row.title }}</strong>
          <small>{{ row.planStartDate }} 至 {{ row.planEndDate }}</small>
        </span>
        <span class="track"><span :style="{left:row.x+'%', width:(row.end-row.x)+'%', background:row.paint}">
          {{ row.finished ? '已完成' : '' }}
        </span></span>
      </button>
      <svg aria-hidden="true">
        <defs><marker id="depends" markerWidth="6" markerHeight="6" refX="4" refY="3" orient="auto"><path d="M0 0 L5 3 L0 6" fill="#84959b"/></marker></defs>
        <line v-for="(link,i) in links" :key="i" :x1="link.from.end+'%'" :y1="link.from.y" :x2="link.to.x+'%'" :y2="link.to.y" stroke="#84959b" stroke-width="1.5" marker-end="url(#depends)" />
      </svg>
    </div>
  </div>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import type { GanttItem } from '@/api/gantt'
const props = defineProps<{ data: GanttItem[] }>()
defineEmits<{ open: [id: number] }>()
const sorted = computed(() => [...props.data].sort((a,b)=>a.planStartDate.localeCompare(b.planStartDate)))
const first = computed(()=> sorted.value[0]?.planStartDate)
const last = computed(()=> sorted.value.reduce((date,item)=>item.planEndDate > date ? item.planEndDate : date,''))
const day = (value:string)=> Date.parse(value.slice(0,10))/86400000
const colors: Record<string,string> = { STORY:'#4f46e5', TASK:'#0ea5e9', BUG:'#ef4444' }
const ticks = computed(()=>{
  if (!first.value) return []
  const duration = day(last.value) - day(first.value)
  const count = duration <= 6 ? duration : 4
  return Array.from({length:count+1},(_,i)=>{
    const offset = Math.round(i*duration/(count || 1))
    const label = new Date((day(first.value)+offset)*86400000).toISOString().slice(5,10)
    return {offset,label,position:'clamp(16px,'+((offset+0.5)*100/(duration+1))+'%,100% - 16px)'}
  })
})
const rows = computed(()=>{
  if (!first.value) return []
  const start = day(first.value)
  const scale = 100 / Math.max(1,day(last.value)-start+1)
  const now = new Date()
  const today = Date.UTC(now.getFullYear(),now.getMonth(),now.getDate())/86400000
  return sorted.value.map((item,index)=>{
    const finished = ['DONE','CLOSED'].includes(item.status || '')
    const color = colors[item.type || ''] || '#64748b'
    const elapsed = Math.max(0,Math.min(100,100*(today-day(item.planStartDate))/(day(item.planEndDate)-day(item.planStartDate)+1)))
    const paint = finished ? '#10b981' : 'linear-gradient(to right,'+color+' '+elapsed+'%, '+color+'66 '+elapsed+'%)'
    return {...item, finished, paint,
      x:(day(item.planStartDate)-start)*scale, end:(day(item.planEndDate)-start+1)*scale, y:index*68+34,
      info:[item.issueKey,item.title,item.status,item.planStartDate,item.planEndDate].filter(Boolean).join(' · ')}
  })
})
const links = computed(()=>{
  const byId = new Map(rows.value.map(row=>[row.id,row]))
  return rows.value.flatMap(to=>{
    let ids:unknown
    try { ids = JSON.parse(to.dependencies || '[]') } catch { return [] }
    if (!Array.isArray(ids)) return []
    return ids.flatMap(id=>{
      const from = byId.get(Number(id))
      return from ? [{from,to}] : []
    })
  })
})
</script>
<style scoped>
.timeline {--label:clamp(170px,32%,290px); margin-top:20px}
.timeline-head,.timeline button {display:grid; grid-template-columns:var(--label) 1fr;align-items:center;font-size:13px}
.timeline-head {padding-bottom:12px;color:var(--el-text-color-secondary)}
.ticks {position:relative;height:16px;font-size:11px;container-type:inline-size}
.ticks span {position:absolute;transform:translateX(-50%);white-space:nowrap}
@container (max-width:300px){.ticks span:not(:first-child):not(:last-child){display:none}}
.timeline-body {position:relative}
.timeline button {height:68px; width:100%;padding:0;border:0;border-top:1px solid var(--el-border-color-lighter);color:inherit;background:none;cursor:pointer;text-align:left}
.timeline button:hover {background:var(--el-fill-color-light)}
.task {min-width:0;padding-right:8px}
.task strong,.task small {display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.task small {color:var(--el-text-color-secondary);margin-top:5px;font-size:11px}
.track {position:relative;height:100%; border-inline:1px solid var(--el-border-color-lighter)}
.track span {position:absolute;top:23px;text-align:center;font-size:11px;line-height:22px;height:22px;min-width:2px;white-space:nowrap;overflow:hidden;border-radius:5px;color:#06352a}
svg {position:absolute;top:0;left:var(--label);width:calc(100% - var(--label));height:100%;pointer-events:none;overflow:visible}
@media(max-width:600px){.timeline{--label:150px}.ticks span:not(:first-child):not(:last-child){display:none}}
</style>
