<template>
  <section v-if="topic || actions.length || failed || loading" class="actions" aria-label="改进任务">
    <header>
      <strong>改进任务</strong>
      <el-button text :loading="loading" :disabled="saving" @click="refresh">{{ failed ? '重新加载' : '刷新进度' }}</el-button>
    </header>
    <p v-if="failed" role="alert">任务进度读取失败，请重新加载后核对。</p>
    <template v-else>
      <div v-if="topic && !linked && !loading" class="proposal">
        <p>{{ topic.label }} · {{ topic.issueIds.length }} 项</p>
        <el-button v-if="!editing" type="primary" plain @click="start">创建改进任务</el-button>
        <el-form v-else label-position="top" @submit.prevent="submit">
          <el-form-item label="任务标题" required>
            <el-input v-model="form.title" maxlength="200" placeholder="例如，为重开任务补充回归用例" />
          </el-form-item>
          <el-form-item label="验收标准" required>
            <el-input v-model="form.criterion" type="textarea" :rows="3" maxlength="500" show-word-limit
              placeholder="如何判断这项改进已经完成？" />
          </el-form-item>
          <div class="planning">
            <el-form-item label="负责人">
              <el-select v-model="form.assigneeId" clearable filterable placeholder="暂不指派" :loading="fetching">
                <el-option v-for="m in members" :key="m.userId" :label="m.username" :value="m.userId" />
              </el-select>
            </el-form-item>
            <el-form-item label="计划迭代">
              <el-select v-model="form.sprintId" clearable placeholder="暂不排期" :loading="fetching"
                no-data-text="暂无计划中的迭代">
                <el-option v-for="s in sprints" :key="s.id" :label="s.name" :value="s.id" />
              </el-select>
            </el-form-item>
          </div>
          <p v-if="optionsFailed">选项加载失败。<el-button text @click="options">重试加载</el-button></p>
          <p>确认后将在项目看板创建一张项目成员可见的任务，保留报告原文。</p>
          <el-button type="primary" native-type="submit" :loading="saving" :disabled="!valid">确认创建</el-button>
          <el-button :disabled="saving" @click="editing = false">取消</el-button>
        </el-form>
      </div>
      <p v-if="notice" role="status">{{ notice }}</p>
      <article v-for="row in visible" :key="row.task.code">
        <template v-if="row.task.issueId">
          <div class="task">
            <router-link :to="'/projects/'+report.projectId+'/board?issue='+row.task.issueId" target="_blank" rel="noopener">
              {{ row.task.issueKey }} · {{ row.task.title }} ↗
            </router-link>
            <el-tag size="small" :type="row.task.status === 'DONE' ? 'success' : 'info'">
              {{ states[row.task.status || ''] || row.task.status }}
            </el-tag>
          </div>
          <p>{{ row.task.assignee || '未指派' }} · {{ row.task.sprint || '未排期' }}</p>
        </template>
        <p v-else>关联任务已不可用，如在回收站可恢复原任务。</p>
        <button type="button" class="origin" :disabled="!row.issueIds.length" @click="inspect(row)">
          {{ row.label }} · 查看 {{ row.issueIds.length }} 项依据
        </button>
        <p>来源任务完成数 · 期末 {{ row.baselineDone }} → 现在 {{ row.currentDone }}
          <span v-if="row.unavailable">（{{ row.unavailable }} 项不可用）</span>
        </p>
      </article>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { createReportAction, getReportActions, type ActionInput, type ActionProgress, type RetroTopic } from '@/api/report'
import { getProjectMembers, type ProjectMemberVO } from '@/api/project'
import { getSprints, type SprintVO } from '@/api/sprint'

const props = defineProps<{ report: { id:number; projectId:number }; topic?:RetroTopic }>()
const emit = defineEmits<{ inspect:[topic:RetroTopic] }>()
const states:Record<string,string> = { TODO:'待办', IN_PROGRESS:'进行中', DONE:'已完成' }
const actions = ref<ActionProgress[]>([])
const visible = computed(() => actions.value.filter(r => !props.topic || r.task.code === props.topic.code))
const linked = computed(() => visible.value.length > 0)
const loading = ref(false)
const failed = ref(false)
const editing = ref(false)
const saving = ref(false)
const fetching = ref(false)
const optionsFailed = ref(false)
const members = ref<ProjectMemberVO[]>([])
const sprints = ref<SprintVO[]>([])
const notice = ref('')
const form = ref<ActionInput>({ code:'', title:'', criterion:'' })
const valid = computed(() => !fetching.value && !optionsFailed.value && !loading.value && !failed.value &&
  form.value.code === props.topic?.code && form.value.title.trim() && form.value.criterion.trim())

function inspect(row:ActionProgress) {
  emit('inspect', { code:row.task.code, label:row.label, issueIds:row.issueIds, question:'' })
}
async function refresh() {
  if (loading.value) return
  loading.value = true
  try {
    actions.value = (await getReportActions(props.report.id)).data
    failed.value = false
    if (linked.value) editing.value = false
  } catch { failed.value = true }
  finally { loading.value = false }
}
watch(() => props.topic?.code, () => { editing.value = false; notice.value = '' })
async function options() {
  if (fetching.value) return
  fetching.value = true
  optionsFailed.value = false
  try {
    members.value = (await getProjectMembers(props.report.projectId)).data
    const res = await getSprints(props.report.projectId)
    sprints.value = (res.data as SprintVO[]).filter(s => s.status === 'PLANNING')
  } catch { optionsFailed.value = true }
  finally { fetching.value = false }
}
function start() {
  if (!props.topic || saving.value) return
  form.value = { code:props.topic.code, title:'', criterion:'' }
  editing.value = true
  options()
}
async function submit() {
  if (!valid.value || saving.value || linked.value || !editing.value) return
  saving.value = true
  try {
    const input = { ...form.value, title:form.value.title.trim(), criterion:form.value.criterion.trim() }
    const { data } = await createReportAction(props.report.id, input)
    notice.value = '已创建 ' + data.issueKey
    editing.value = false
  } catch {
    // 请求层已提示错误。回读以处理并发确认或提交后断线。
    notice.value = '请核对最新进度，若尚未创建可修改后重试。'
  } finally {
    await refresh()
    saving.value = false
  }
}
onMounted(refresh)
</script>

<style scoped>
.actions { margin-bottom:16px; border:1px solid var(--border-color); border-radius:14px; padding:10px 14px; }
header,.task { display:flex; align-items:center; justify-content:space-between; gap:10px; }
article,.proposal { border-top:1px solid var(--border-color); padding:12px 0 4px; }
p { color:var(--text-secondary); font-size:13px; line-height:1.6; margin:4px 0 9px; overflow-wrap:anywhere; }
.task a,.origin { color:var(--el-color-primary); font-weight:600; overflow-wrap:anywhere; }
.origin { text-align:left; padding:0; background:none; border:none; cursor:pointer; font-size:13px; }
.origin:hover { text-decoration:underline; }
.planning { display:grid; grid-template-columns:repeat(auto-fit,minmax(155px,1fr)); gap:0 12px; }
.el-form-item { margin-bottom:12px; }
</style>
