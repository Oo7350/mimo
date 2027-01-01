<template>
  <el-button class="adjust-open" type="primary" plain @click="open">预演迭代调整</el-button>
  <el-dialog v-model="visible" append-to-body width="min(680px, 94vw)" top="5vh"
    title="迭代调整" class="adjust-dialog" :close-on-click-modal="false" :show-close="!busy" :close-on-press-escape="!busy">
    <div v-if="snapshot" class="adjust">
      <div v-if="finished" role="status">
        <strong>已改派 {{ applied }} 项 · 待审批 {{ pending }} 项 · 失败 {{ chosen.length - applied - pending }} 项</strong>
        <p>{{ moving ? '移期审批通过后才会改变排期。' : '' }}点击工作项，在「版本与变更」查看记录。</p>
        <p v-if="health !== snapshot">当前迭代还剩 {{ health.totalIssues - health.completedIssues }} 项 ·
          {{ delayMetric(health).label }} {{ delayMetric(health).value }}</p>
        <div v-for="item in chosen" :key="item.id" class="receipt">
          <router-link :to="'/projects/' + snapshot.projectId + '/board?issue=' + item.id">{{ item.issueKey }} {{ item.title }}</router-link>
          <span>{{ results[item.id] }}</span>
        </div>
      </div>
      <template v-else>
        <el-radio-group v-model="mode" :disabled="busy" @change="reset">
          <el-radio-button value="move">申请移期</el-radio-button>
          <el-radio-button value="assign">改派成员</el-radio-button>
        </el-radio-group>
        <el-select v-model="target" :disabled="busy" :loading="loading" filterable
          :placeholder="moving ? '选择后续迭代' : '选择接手成员'" @change="selected = []">
          <el-option v-for="option in options" :key="option.id" :label="option.label" :value="option.id" />
        </el-select>
        <p v-if="!options.length && !loading">{{ moving ? '请先创建在本迭代结束后开始的规划中迭代。' : '没有可选成员，请重新打开重试。' }}</p>
        <p v-else>{{ moving ? '优先检查低优先级工作。移期不会解除依赖或改变截止日。' : '成员旁为本迭代未完成项数。改派不改变交付日期预测。' }}</p>
        <div class="adjust-list">
          <label v-for="item in rows" :key="item.id">
            <input v-model="selected" type="checkbox" :value="item.id"
              :disabled="busy || !target || (!moving && item.assigneeId === target)" />
            <span>{{ item.issueKey }} {{ item.title }}
              <small>{{ priorities[item.priority] || item.priority }} · {{ item.assigneeName || '未指派' }} · {{ item.dueDate || '未设截止日' }}
                <b v-if="item.blockers.length"> · 受阻</b>
                <b v-if="affected.has(item.id)"> · 有其他工作依赖</b>
              </small>
            </span>
          </label>
        </div>
        <div class="adjust-preview" aria-live="polite">
          <strong>已选 {{ chosen.length }} 项{{ targetName ? ' → ' + targetName : '' }}</strong>
          <small v-if="changed" role="alert">工作项已更新，预演仍按打开时的数据计算。关闭再打开可重新核对。</small>
          <template v-if="moving && chosen.length">
            <div>若全部通过，剩余 {{ rows.length }} → {{ rows.length - chosen.length }} 项</div>
            <div>交付预测 · {{ current }} → {{ projected }}</div>
            <div v-if="stillBlocked">仍有 {{ stillBlocked }} 项依赖拟移出的工作，请先核对前置关系。</div>
            <div v-if="early">有 {{ early }} 项截止日早于目标迭代开始日，请核对日期。</div>
          </template>
          <template v-else-if="!moving && chosen.length">
            <div v-for="line in loads" :key="line">{{ line }}</div>
          </template>
        </div>
        <el-input v-model="reason" maxlength="200" show-word-limit placeholder="填写调整原因" :disabled="busy" />
        <span v-if="busy">正在处理 {{ Object.keys(results).length }} / {{ chosen.length }}</span>
      </template>
    </div>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">{{ finished ? '完成' : '取消' }}</el-button>
      <el-button v-if="!finished" type="primary" :loading="busy" :disabled="!chosen.length || !reason.trim() || !targetName" @click="run">
        {{ moving ? '提交移期申请' : '确认改派' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, shallowRef, onBeforeUnmount } from 'vue'
import { ElMessageBox } from 'element-plus'
import { getProjectMembers, type ProjectMemberVO } from '@/api/project'
import { adjustSprintItem, delayMetric, type SprintHealthVO, type SprintVO } from '@/api/sprint'

const props = defineProps<{ health: SprintHealthVO, sprints: SprintVO[] }>()
const emit = defineEmits<{ refresh: [] }>()
const visible = ref(false)
const snapshot = shallowRef<SprintHealthVO>()
const mode = ref('move')
const moving = computed(() => mode.value === 'move')
const selected = ref<number[]>([])
const target = ref<number>()
const reason = ref('')
const members = ref<ProjectMemberVO[]>([])
const loading = ref(false)
const busy = ref(false)
const finished = ref(false)
const results = ref<Record<number, string>>({})
const applied = ref(0)
const pending = ref(0)
const priorities: Record<string, string> = { LOWEST: '最低', LOW: '低', MEDIUM: '中', HIGH: '高', HIGHEST: '最高' }
const rank = Object.keys(priorities)
const rows = computed(() => [...(snapshot.value?.forecast?.items || [])].sort((a,b) =>
  rank.indexOf(a.priority) - rank.indexOf(b.priority) || a.id - b.id))
const affected = computed(() => new Set(rows.value.flatMap(i => i.blockers.map(b => b.id))))
const chosen = computed(() => rows.value.filter(i => selected.value.includes(i.id)))
const remaining = computed(() => rows.value.filter(i => !selected.value.includes(i.id)))
const changed = computed(() => {
  const current = props.health.forecast?.items || []
  const byId = new Map(current.map(i => [i.id, i]))
  return current.length !== rows.value.length || props.health.calculatedDate !== snapshot.value?.calculatedDate ||
    props.health.completedIssues !== snapshot.value?.completedIssues ||
    rows.value.some(i => i.version !== byId.get(i.id)?.version || i.assigneeId !== byId.get(i.id)?.assigneeId)
})
const counts = computed(() => {
  const totals = new Map<number, number>()
  for (const i of rows.value) {
    const id = i.assigneeId || 0
    totals.set(id, (totals.get(id) || 0) + 1)
  }
  return totals
})
const count = (id: number) => counts.value.get(id) || 0
const options = computed(() => moving.value
  ? props.sprints.filter(s => s.status === 'PLANNING' && s.startDate > props.health.endDate)
    .sort((a,b) => a.startDate.localeCompare(b.startDate)).map(s => ({ id:s.id, label:s.name + ' · ' + s.startDate }))
  : members.value.map(m => ({ id:m.userId, label:m.username + ' · ' + count(m.userId) + ' 项' })))
const targetName = computed(() => options.value.find(o => o.id === target.value)?.label)
const stillBlocked = computed(() => remaining.value.filter(i => i.blockers.some(b => selected.value.includes(b.id))).length)
const early = computed(() => {
  const start = props.sprints.find(s => s.id === target.value)?.startDate
  return start ? chosen.value.filter(i => i.dueDate && i.dueDate < start).length : 0
})
const loads = computed(() => {
  const changes = new Map<number, number>()
  for (const item of chosen.value) {
    const id = item.assigneeId || 0
    changes.set(id, (changes.get(id) || 0) - 1)
  }
  changes.set(target.value!, chosen.value.length)
  return [...changes].map(([id, delta]) => {
    const before = count(id)
    const name = id ? members.value.find(m => m.userId === id)?.username || '#' + id : '未指派'
    return name + ' · ' + before + ' → ' + (before + delta) + ' 项'
  })
})
const current = computed(() => {
  const h = snapshot.value!
  if (h.forecast?.status === 'OVERDUE') return '已超期 ' + h.estimatedDelayDays + ' 天'
  return h.forecast?.projectedFinish ? (h.estimatedDelayDays ? '延期 ' + h.estimatedDelayDays + ' 天' : '按期') : '待估算'
})
const projected = computed(() => {
  const h = snapshot.value!
  if (!remaining.value.length) return '无剩余工作'
  if (h.forecast?.status !== 'PROJECTED') return current.value
  // 与健康度相同。移走最后一个缺估点的工作项后，剩余范围可能恢复按点计算。
  const points = h.forecast.unestimatedCount === chosen.value.filter(i => !(Number(i.storyPoints) > 0)).length
  const left = points ? remaining.value.reduce((sum,i) => sum + Number(i.storyPoints), 0) : remaining.value.length
  const done = points ? h.completedStoryPoints : h.completedIssues
  const delay = Math.ceil(left * h.elapsedDays / done) - h.remainingDays
  return (delay > 0 ? '延期 ' + delay + ' 天' : '按期') + (points ? '（按点）' : '（按项）')
})

let generation = 0
let disposed = false
onBeforeUnmount(() => { disposed = true })
function reset() {
  target.value = undefined
  selected.value = []
  reason.value = ''
}
async function open() {
  snapshot.value = props.health
  mode.value = 'move'
  reset()
  results.value = {}
  applied.value = pending.value = 0
  finished.value = false
  visible.value = true
  members.value = []
  loading.value = true
  const seq = ++generation
  try {
    const response = await getProjectMembers(props.health.projectId)
    if (seq === generation) members.value = response.data
  } catch { /* 请求层提示失败，仍可操作移期 */ }
  finally { if (seq === generation) loading.value = false }
}
async function run() {
  if (busy.value || !target.value || !targetName.value || !chosen.value.length || !reason.value.trim()) return
  busy.value = true
  const destination = moving.value ? { targetSprintId: target.value } : { assigneeId: target.value }
  try {
    try {
      await ElMessageBox.confirm(chosen.value.length + ' 项 → ' + targetName.value +
        (moving.value ? '。审批通过后才改变排期。' : '。改派立即生效。') + '每项独立保存，失败不回滚其他项。',
        '确认调整', { confirmButtonText: '确认执行', cancelButtonText: '返回预演' })
    } catch { return }
    for (const row of chosen.value) {
      if (disposed) break
      let detail = ''
      try {
        const { data } = await adjustSprintItem(snapshot.value!.sprintId, row, reason.value.trim(), destination, text => { detail = text })
        if (data.status === 'PENDING') {
          pending.value++
          results.value[row.id] = '待审批 #' + data.requestId
        } else {
          applied.value++
          results.value[row.id] = '已改派'
        }
      } catch (error: any) {
        results.value[row.id] = detail || error?.response?.data?.message || '请求未确认，请刷新核对'
      }
    }
    finished.value = true
    emit('refresh')
  } finally { busy.value = false }
}
</script>

<style scoped>
.adjust-open { margin-top: 12px; }
.adjust { display: grid; gap: 12px; max-height: 65vh; overflow: auto; overflow-wrap: anywhere; }
.adjust p { margin: 0; color: var(--text-regular); line-height: 1.6; }
.adjust-list { max-height: 24vh; overflow: auto; border-block: 1px solid var(--border-color); }
.adjust-list label, .receipt { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; padding: 9px 0; cursor: pointer; }
.adjust-list label span { flex: 1; min-width: 0; }
.adjust-list small { display: block; margin-top: 4px; color: var(--text-regular); font-size: 12px; }
.adjust-preview { padding: 12px; border-radius: 8px; background: var(--el-fill-color-light); line-height: 1.7; }
.adjust-preview small { display: block; color: var(--text-regular); font-size: 12px; }
.receipt { justify-content: space-between; border-bottom: 1px solid var(--border-color); }
.receipt a { color: var(--el-color-primary); }
</style>
