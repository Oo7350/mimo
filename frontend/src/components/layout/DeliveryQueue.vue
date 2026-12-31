<template>
  <section class="risk-queue" aria-label="交付风险">
    <header>
      <el-button v-if="focusedId" link type="primary" @click="resetFocus">返回全部风险</el-button>
      <template v-else>
        <button v-for="tab in ['待跟进','已解除']" :key="tab" :aria-pressed="filter === tab"
          @click="filter = tab; confirming = ''">{{ tab }}</button>
      </template>
      <el-button link type="primary" :disabled="busy || !!sending" @click="load">刷新</el-button>
    </header>
    <el-skeleton v-if="busy && (!items.length || focusedId)" :rows="3" animated />
    <p v-else-if="failed" role="alert">风险清单加载失败，请刷新重试。</p>
    <template v-else>
      <p v-if="focusedId">{{ rows.length ? (rows[0].resolved ? '这条提醒的风险已解除' : '这条提醒仍待跟进') : '这条提醒已过期或不再适用，请查看全部风险。' }}</p>
      <p v-else>{{ filter === '待跟进' ? '我负责的项目和分给我的事项' : '近 7 天提醒过、当前风险已解除的事项' }} · {{ rows.length }} 项</p>
      <p v-if="!focusedId && !rows.length">{{ filter === '待跟进' ? '当前没有需要跟进的风险' : '暂无解除记录' }}</p>
      <article v-for="r in rows" :key="key(r)">
        <button class="open" @click="$emit('open',r.id,r.kind === 'REVIEW' ? 'reviews' : 'basic')">
          <small>{{ r.project }} · {{ r.code }}</small>
          <strong>{{ r.title }} →</strong>
          <span :class="{ resolved:r.resolved }">{{ r.reason || (r.kind === 'REVIEW' ? '已退出待验收' : '已无逾期或阻塞') }}</span>
        </button>
        <footer>
          <small>{{ r.recipient || (r.kind === 'TASK' ? '未指派或账号不可用' : '暂无可提醒的报告人') }}
            <template v-if="r.lastSent"> · {{ time(r.lastSent) }} 已提醒</template>
            <span v-if="r.previousReview" class="receipt">本轮验收尚未提醒</span>
            <span v-else-if="r.acknowledgedAt" class="receipt accepted">{{ time(r.acknowledgedAt) }} 已确认跟进</span>
            <span v-else-if="r.lastSent && !r.resolved" class="receipt">待确认跟进</span>
          </small>
          <el-button v-if="r.canRemind && confirming !== key(r)" size="small" :disabled="busy || !!sending"
            @click="confirming = key(r)">提醒{{ r.kind === 'TASK' ? '指派人' : '报告人' }}</el-button>
          <el-button v-if="r.canAcknowledge && confirming !== key(r)" size="small" type="primary" plain
            :disabled="busy || !!sending" @click="confirming = key(r)">我来跟进</el-button>
        </footer>
        <div v-if="confirming === key(r)" class="confirm">
          <template v-if="r.canAcknowledge">通知项目负责人你会跟进？确认后仍需处理{{ r.kind === 'REVIEW' ? '验收' : '任务' }}。</template>
          <template v-else>发站内提醒给 {{ r.recipient }}？同类每天一次。</template>
          <div>
            <el-button size="small" :disabled="!!sending" @click="confirming = ''">取消</el-button>
            <el-button size="small" type="primary" :loading="!!sending" @click="send(r)">{{ r.canAcknowledge ? '确认跟进' : '确认发送' }}</el-button>
          </div>
        </div>
      </article>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import { acknowledgeReminder, getDeliveryQueue, sendReminder, type ReminderItem } from '@/api/notification'
const props = defineProps<{ revision:number; visible:boolean }>()
const emit = defineEmits<{ open:[id:number,tab:string]; count:[count:number] }>()
const items = ref<ReminderItem[]>([])
const filter = ref('待跟进')
const focusedId = ref<number>()
const rows = computed(() => items.value.filter(i =>
  focusedId.value ? i.reminderId === focusedId.value : i.resolved === (filter.value === '已解除')))
function showReminder(id:number) {
  focusedId.value = id
  void load()
}
function resetFocus() {
  focusedId.value = undefined
  filter.value = '待跟进'
  confirming.value = ''
}
defineExpose({ showReminder })
const time = (value:string) => value.replace('T',' ').slice(5,16)
const key = (r:ReminderItem) => [r.id,r.kind,r.recipientId,r.reminderId].join('-')
const confirming = ref('')
const sending = ref('')
const busy = ref(false)
const failed = ref(false)
let seq = 0
let disposed = false
onUnmounted(() => { disposed = true; seq++ })
async function load() {
  const version = ++seq
  busy.value = true
  failed.value = false
  confirming.value = ''
  try {
    const res = await getDeliveryQueue()
    if (seq !== version) return
    items.value = res.data
    emit('count',items.value.filter(i => !i.resolved).length)
  } catch {
    if (seq === version) { failed.value = true; items.value = []; emit('count',0) }
  } finally {
    if (seq === version) busy.value = false
  }
}
async function send(row:ReminderItem) {
  if (sending.value || busy.value || !(row.canRemind || row.canAcknowledge)) return
  sending.value = key(row)
  try {
    if (row.canAcknowledge) {
      const res = await acknowledgeReminder(row)
      if (!disposed) ElMessage.success(res.data ? '已通知项目负责人' : '这条提醒已确认跟进')
    } else {
      const res = await sendReminder(row)
      if (!disposed) ElMessage.success(res.data ? '站内提醒已发送' : '今天已经提醒过了')
    }
  } catch {
    // 请求层已展示失败原因，重新读取最新的收件人和风险状态。
  } finally {
    sending.value = ''
    if (!disposed) await load()
  }
}
watch(() => props.revision, load, { immediate:true })
watch(() => props.visible, visible => {
  if (!visible && focusedId.value) resetFocus()
  confirming.value = ''
})
</script>

<style scoped>
.risk-queue { overflow:auto; padding:10px 16px; font-size:13px; color:var(--text-secondary); overflow-wrap:anywhere }
header,footer { display:flex; align-items:center; gap:8px }
header button,.open { border:0; background:none; color:inherit; font:inherit; cursor:pointer }
header button { padding:6px 10px; border-radius:8px }
header button[aria-pressed=true],.confirm { background:var(--bg-subtle); color:var(--color-primary) }
header .el-button { margin-left:auto }
article { border-top:1px solid var(--border-color); padding:12px 0 }
p { margin:10px 0 }
.open { display:grid; width:100%; text-align:left; padding:0; gap:5px }
strong { color:var(--text-primary) }
.open:hover strong,.resolved { color:var(--color-primary) }
.open span:not(.resolved) { color:var(--el-color-danger) }
footer { justify-content:space-between; flex-wrap:wrap; margin-top:6px }
.receipt { display:block; margin-top:4px; color:var(--text-regular) }
.receipt.accepted { color:var(--color-primary) }
.confirm { padding:10px; border-radius:10px; margin-top:8px }
.confirm div { text-align:right; margin-top:8px }
</style>
