<template>
  <section class="risk-queue" aria-label="交付风险">
    <header>
      <button v-for="tab in ['待跟进','已解除']" :key="tab" :aria-pressed="filter === tab"
        @click="filter = tab; confirming = ''">{{ tab }}</button>
      <el-button link type="primary" :disabled="busy || !!sending" @click="load">刷新</el-button>
    </header>
    <el-skeleton v-if="busy && !items.length" :rows="3" animated />
    <p v-else-if="failed" role="alert">风险清单加载失败，请刷新重试。</p>
    <template v-else>
      <p>{{ filter === '待跟进' ? '我负责的项目和分给我的事项' : '近 7 天提醒过、当前风险已解除的事项' }} · {{ rows.length }} 项</p>
      <p v-if="!rows.length">{{ filter === '待跟进' ? '当前没有需要跟进的风险' : '暂无解除记录' }}</p>
      <article v-for="r in rows" :key="key(r)">
        <button class="open" @click="$emit('open',r.id,r.kind === 'REVIEW' ? 'reviews' : 'basic')">
          <small>{{ r.project }} · {{ r.code }}</small>
          <strong>{{ r.title }} →</strong>
          <span :class="{ resolved:r.resolved }">{{ r.reason || (r.kind === 'REVIEW' ? '已退出待验收' : '已无逾期或阻塞') }}</span>
        </button>
        <footer>
          <small>{{ r.recipient || (r.kind === 'TASK' ? '未指派或账号不可用' : '暂无可提醒的报告人') }}
            <template v-if="r.lastSent"> · {{ r.lastSent.replace('T',' ').slice(5,16) }} 已提醒</template>
          </small>
          <el-button v-if="r.canRemind && confirming !== key(r)" size="small" :disabled="busy || !!sending"
            @click="confirming = key(r)">提醒{{ r.kind === 'TASK' ? '指派人' : '报告人' }}</el-button>
        </footer>
        <div v-if="confirming === key(r)" class="confirm">
          发站内提醒给 {{ r.recipient }}？同类每天一次。
          <div>
            <el-button size="small" :disabled="!!sending" @click="confirming = ''">取消</el-button>
            <el-button size="small" type="primary" :loading="!!sending" @click="send(r)">确认发送</el-button>
          </div>
        </div>
      </article>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getDeliveryQueue, sendReminder, type ReminderItem } from '@/api/notification'
const props = defineProps<{ revision:number; visible:boolean }>()
const emit = defineEmits<{ open:[id:number,tab:string]; count:[count:number] }>()
const items = ref<ReminderItem[]>([])
const filter = ref('待跟进')
const rows = computed(() => items.value.filter(i => i.resolved === (filter.value === '已解除')))
const key = (r:ReminderItem) => r.id + '-' + r.kind + '-' + r.recipientId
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
  if (sending.value || !row.canRemind || busy.value) return
  sending.value = key(row)
  try {
    const res = await sendReminder(row)
    if (!disposed) ElMessage.success(res.data ? '站内提醒已发送' : '今天已经提醒过了')
  } catch {
    // 请求层已展示失败原因，重新读取最新的收件人和风险状态。
  } finally {
    sending.value = ''
    if (!disposed) await load()
  }
}
watch(() => props.revision, load, { immediate:true })
watch(() => props.visible, () => { confirming.value = '' })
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
span:not(.resolved) { color:var(--el-color-danger) }
footer { justify-content:space-between; margin-top:6px }
.confirm { padding:10px; border-radius:10px; margin-top:8px }
.confirm div { text-align:right; margin-top:8px }
</style>
