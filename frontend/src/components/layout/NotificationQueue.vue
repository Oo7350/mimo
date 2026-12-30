<template>
  <div class="action-queue">
    <div class="queue-summary">
      <span>{{ overdue ? '我的逾期任务' : '待我审批或验收' }} · {{ rows.length }} 项</span>
      <el-button link type="primary" :disabled="loading" @click="load">刷新</el-button>
    </div>
    <el-skeleton v-if="loading" :rows="3" animated />
    <div v-else-if="failed" role="alert">暂时无法加载，请点击刷新重试。</div>
    <p v-else-if="!rows.length">{{ overdue ? '没有逾期任务' : '暂时没有待处理的审批或验收' }}</p>
    <button v-for="row in rows" v-else :key="row.key" type="button" class="queue-row" @click="$emit('open',row.id,row.tab)">
      <span><small>{{ row.project }} · {{ row.code }}</small><strong>{{ row.title }}</strong>
        <small v-if="row.note">{{ row.note }}</small></span>
      <b :class="{late:overdue}">{{ row.label }} →</b>
    </button>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { getMyWorkbench } from '@/api/workbench'
import type { WorkbenchData } from '@/types/workbench'
const props = defineProps<{overdue:boolean; revision:number}>()
defineEmits<{open:[id:number,tab:string]}>()
const data = ref<WorkbenchData>()
const loading = ref(false)
const failed = ref(false)
let seq = 0
async function load() {
  const version = ++seq
  loading.value = true
  failed.value = false
  try {
    const res = await getMyWorkbench()
    if (version === seq) data.value = res.data
  } catch {
    if (version === seq) { failed.value = true; data.value = undefined }
  } finally {
    if (version === seq) loading.value = false
  }
}
watch(() => [props.overdue,props.revision],load,{ immediate:true })
const rows = computed(() => {
  const work = data.value
  if (!work) return []
  if (props.overdue) return [...work.overdue].sort((a,b)=>(a.dueDate || '').localeCompare(b.dueDate || '')).map(t=>({
    key:'due'+t.id, id:t.id, title:t.title, project:t.projectName, code:t.issueKey,
    note:'截止 '+t.dueDate, label:'查看', tab:'basic'
  }))
  return [...work.pendingChangeReviews,...work.pendingTaskReviews]
    .sort((a,b)=>(a.submittedAt || '').localeCompare(b.submittedAt || '')).map(r=>({
      key:r.kind+r.id, id:r.issueId, title:r.issueTitle, project:r.projectName, code:r.issueKey,
      note:r.submittedByName, label:r.kind==='CHANGE'?'去审批':'去验收', tab:r.kind==='CHANGE'?'governance':'reviews'
    }))
})
</script>

<style scoped>
.action-queue { padding:0 16px 12px; overflow:auto; font-size:13px; color:var(--text-secondary); }
.queue-summary,.queue-row { display:flex; justify-content:space-between; align-items:center; gap:12px; padding:12px 0; }
.queue-row { text-align:left; background:none; border:0; border-top:1px solid var(--border-color); cursor:pointer; width:100%; color:inherit; }
.queue-row span { display:grid; gap:5px; overflow-wrap:anywhere; }
.queue-row strong { color:var(--text-primary); }
.queue-row b { flex:none; color:var(--color-primary); }
.queue-row .late { color:var(--el-color-danger); }
.queue-row:hover strong { color:var(--color-primary); }
</style>
