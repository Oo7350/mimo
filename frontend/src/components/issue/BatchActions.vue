<template>
  <button class="board__tab" type="button" :disabled="!items.length" @click="open">批量操作</button>
  <el-dialog v-model="visible" title="批量操作" class="batch-dialog" append-to-body
    width="min(650px, 95vw)" top="6vh" :close-on-click-modal="false"
    :show-close="!busy" :close-on-press-escape="!busy">
    <div class="batch">
      <div class="controls">
        <el-select v-model="action" aria-label="操作" :disabled="locked" @change="loadOptions">
          <el-option v-for="a in actions" :key="a.key" :label="a.name" :value="a.key"/>
        </el-select>
        <el-button v-if="failed" @click="loadOptions">选项加载失败，重试</el-button>
        <el-select v-else v-model="target" aria-label="目标" placeholder="选择目标" filterable
          :disabled="locked || fetching" :loading="fetching" no-data-text="暂无可用选项">
          <el-option v-for="o in options" :key="o.id" :label="o.name" :value="o.id"/>
        </el-select>
      </div>
      <p v-if="action==='priority'">迭代中的未完成工作项需单独申请变更。</p>
      <p v-else-if="action==='sprint'">仅加入尚未分配迭代的工作项，不替换原迭代。</p>
      <p v-else-if="action==='move'">逐项检查工作流和验收条件。完成缺陷时可能需要选择终态列。</p>
      <p v-else>仅修改指派人。成员收到的通知与单项指派一致。</p>
      <div class="summary">
        <el-checkbox v-model="all" :indeterminate="!!selected.length && !all" :disabled="locked">全选当前结果</el-checkbox>
        <span aria-live="polite">{{ locked ? '成功 '+success+' · 跳过 '+skipped+' · 失败 '+errors.length : '已选 '+selected.length+' / '+rows.length }}</span>
      </div>
      <div class="list">
        <label v-for="i in rows" :key="i.id" :class="{chosen:selected.includes(i.id)}">
          <input type="checkbox" :disabled="locked" v-model="selected" :value="i.id">
          <span><small>{{ i.issueKey }} · {{ i.assigneeName || '未指派' }}</small>
            <strong>{{ i.title }}</strong>
            <small v-if="results[i.id]" :class="results[i.id].kind">{{ results[i.id].text }}</small>
            <small v-else-if="selected.includes(i.id) && target">{{ skip(i) }}</small>
          </span>
        </label>
      </div>
    </div>
    <template #footer>
      <el-button :disabled="busy" @click="visible=false">{{ locked ? '关闭' : '取消' }}</el-button>
      <el-button v-if="!locked" type="primary" :disabled="!target || !selected.length" @click="run(false)">应用到 {{ selected.length }} 项</el-button>
      <el-button v-else-if="busy || errors.length" type="primary" :loading="busy" @click="run(true)">重试失败项</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, onBeforeUnmount } from 'vue'
import { ElMessageBox } from 'element-plus'
import { getProjectMembers } from '@/api/project'
import { getSprints, type SprintVO } from '@/api/sprint'
import { chooseCompletionColumn } from '@/utils/completion'
import request from '@/api/request'
import type { IssueCard } from '@/types'

type Option = { id:number|string; name:string }
type Result = { kind:'ok'|'skip'|'error'; text:string }
const props = defineProps<{ projectId:number; items:IssueCard[]; columns:any[]; bugs:boolean; flow:{key:string;label:string}[] }>()
const emit = defineEmits(['refresh'])
const actions = [{key:'assign',name:'指派成员'},{key:'priority',name:'调整优先级'},{key:'sprint',name:'加入迭代'},{key:'move',name:'移动到列'}]
const visible = ref(false)
const action = ref('assign')
const target = ref<string|number>()
const options = ref<Option[]>([])
const rows = ref<IssueCard[]>([])
const selected = ref<number[]>([])
const results = ref<Record<number,Result>>({})
const busy = ref(false)
const fetching = ref(false)
const failed = ref(false)
const locked = computed(()=>busy.value || Object.keys(results.value).length>0)
const all = computed({
  get:()=>rows.value.length>0 && selected.value.length===rows.value.length,
  set:(v:boolean)=>{selected.value=v ? rows.value.map(i=>i.id) : []}
})
const chosen = computed(()=>rows.value.filter(i=>selected.value.includes(i.id)))
const errors = computed(()=>chosen.value.filter(i=>results.value[i.id]?.kind==='error'))
const success = computed(()=>Object.values(results.value).filter(r=>r.kind==='ok').length)
const skipped = computed(()=>Object.values(results.value).filter(r=>r.kind==='skip').length)
let generation=0
let disposed=false
onBeforeUnmount(()=>{disposed=true; generation++})
function open() {
  rows.value=props.items.map(i=>({...i}))
  selected.value=[]
  results.value={}
  action.value='assign'
  visible.value=true
  void loadOptions()
}
async function loadOptions() {
  const seq=++generation
  target.value=undefined
  options.value=[]
  failed.value=false
  fetching.value=true
  try {
    let list:Option[]
    if(action.value==='assign') list=(await getProjectMembers(props.projectId)).data.map(m=>({id:m.userId,name:m.username}))
    else if(action.value==='sprint') list=((await getSprints(props.projectId)).data || []).filter((s:SprintVO)=>['ACTIVE','PLANNING'].includes(s.status))
    else if(action.value==='priority') list=['HIGHEST','HIGH','MEDIUM','LOW','LOWEST'].map((id,n)=>({id,name:['最高','高','中','低','最低'][n]}))
    else list=props.bugs ? props.flow.map(f=>({id:f.key,name:f.label})) : props.columns
    if(seq===generation) options.value=list
  } catch { if(seq===generation) failed.value=true }
  finally { if(seq===generation) fetching.value=false }
}
function skip(i:IssueCard) {
  if(action.value==='priority' && i.sprintId && i.status!=='DONE' && i.priority!==target.value) return '需单独申请变更'
  if(action.value==='sprint' && i.sprintId) return '已有迭代'
  const old = action.value==='assign' ? i.assigneeId : action.value==='priority' ? i.priority
    : props.bugs ? i.bugStatus || 'NEW' : i.columnId
  return action.value!=='sprint' && old===target.value ? '已是目标值' : ''
}
async function apply(i:IssueCard) {
  let message=''
  const config={ reportInline:(text:string)=>{ message=text } }
  const update=(fields:Record<string,unknown>)=>request.put('/issues',{id:i.id,...fields},config)
  try {
    if(action.value==='move' && !props.bugs) {
      const column=props.columns.find(c=>c.id===target.value)
      if(!column) throw new Error('目标列已不存在')
      await request.put('/board/issue/move',{issueId:i.id,targetColumnId:column.id,sortOrder:column.issues?.length || 0},config)
    } else if(action.value==='move') {
      if(target.value==='CLOSED') {
        const columnId=await chooseCompletionColumn(i.id,config.reportInline)
        if(columnId==null) return {kind:'skip',text:'已取消关闭'} as Result
        await update({status:'DONE',columnId,bugStatus:'CLOSED'})
      } else await update({bugStatus:target.value,status:'IN_PROGRESS'})
    } else if(action.value==='sprint') {
      await update({sprintId:target.value,onlyIfUnscheduled:true})
    } else {
      const key=action.value==='assign'?'assigneeId':'priority'
      await update({[key]:target.value})
    }
    return {kind:'ok',text:'已更新'} as Result
  } catch(e:any) {
    return {kind:'error',text:message || e?.response?.data?.message || e?.message || '操作失败'} as Result
  }
}
async function run(retry:boolean) {
  if(busy.value || !target.value) return
  const batch=retry ? errors.value : chosen.value
  const count=batch.filter(i=>!skip(i)).length
  const name=options.value.find(o=>o.id===target.value)?.name
  if(count) {
    try {
      await ElMessageBox.confirm(`${actions.find(a=>a.key===action.value)?.name} · ${name}，将更新 ${count} 项，跳过 ${batch.length-count} 项。每项独立保存。`,
        '确认批量操作',{confirmButtonText:'确认应用',cancelButtonText:'取消',type:'warning'})
    } catch { return }
  }
  if(disposed || !visible.value) return
  busy.value=true
  try {
    for(const i of batch) {
      if(disposed) break
      const reason=skip(i)
      results.value[i.id]=reason ? {kind:'skip',text:reason} : await apply(i)
    }
  } finally {
    busy.value=false
    if(!disposed && count) emit('refresh')
  }
}
</script>

<style scoped>
.batch { font-size:13px }
.controls { display:grid; grid-template-columns: minmax(110px,2fr) minmax(0,3fr); gap:10px }
p,small { color:var(--text-secondary); margin:8px 0 }
.summary,label { display:flex; align-items:center; gap:10px }
.summary { justify-content:space-between; flex-wrap:wrap }
.list { overflow:auto; max-height:42vh; border-block:1px solid var(--border-color) }
label { padding:8px; cursor:pointer; overflow-wrap:anywhere }
input { accent-color:var(--color-primary); width:16px; height:16px; flex:none }
strong,small { display:block; margin:3px 0 }
.chosen { background:var(--bg-subtle) }
.error { color:var(--el-color-danger) }
.ok { color:var(--color-primary) }
</style>
