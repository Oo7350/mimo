<template>
  <div class="inbox-page">
    <div class="inbox-header">
      <h2>收件箱</h2>
      <div class="inbox-header__actions">
        <el-select
          v-model="selectedAccountId"
          placeholder="选择邮箱账户"
          class="account-picker"
          @change="switchAccount"
        >
          <el-option
            v-for="a in accounts"
            :key="a.id"
            :label="a.emailAddress + (a.isDefault === 1 ? ' (默认)' : '')"
            :value="a.id"
          />
        </el-select>
        <el-input-number
          v-model="limit"
          :min="5"
          :max="100"
          :step="5"
          style="width: 120px"
          @change="reload"
        />
        <el-button type="primary" :loading="loading" @click="reload">
          <el-icon><Refresh /></el-icon> 刷新
        </el-button>
      </div>
    </div>

    <PageHint>只读查看最近的邮件。搜索和筛选仅针对已加载的邮件，阅读不会修改邮箱的已读状态。</PageHint>

    <el-skeleton v-if="accountsLoading" :rows="4" animated />
    <el-alert v-else-if="accountsFailed" type="error" :closable="false">
      邮箱账户加载失败 <el-button type="primary" link @click="loadAccounts">重试</el-button>
    </el-alert>
    <el-alert v-else-if="listFailed" type="error" :closable="false">
      收件箱加载失败 <el-button type="primary" link @click="reload">重试</el-button>
    </el-alert>
    <el-empty v-else-if="!accounts.length" description="尚未绑定任何邮箱，请先去「邮箱绑定」页绑定" >
      <el-button type="primary" @click="goBind">前往绑定</el-button>
    </el-empty>

    <div v-else-if="!loading && messages.length === 0" class="empty-tip">
      <el-empty description="收件箱为空" />
    </div>

    <div v-else v-loading="loading" class="inbox-body" :class="{'reading':selectedSeq !== null}">
      <!-- 邮件列表 -->
      <div class="mail-list">
        <div class="mail-tools">
          <el-input v-model="keyword" placeholder="搜索发件人、主题或摘要" clearable />
          <div>
            <el-checkbox v-model="unreadOnly">只看未读</el-checkbox>
            <span>{{ filtered.length }} / {{ messages.length }} 封</span>
          </div>
        </div>
        <el-empty v-if="!loading && !filtered.length" description="没有匹配的邮件" :image-size="60">
          <el-button text type="primary" @click="clearFilters">清空筛选</el-button>
        </el-empty>
        <button type="button"
          v-for="m in filtered"
          :key="m.messageSeq"
          class="mail-item"
          :class="{ 'mail-item--unread': !m.seen, 'mail-item--active': selectedSeq === m.messageSeq }"
          @click="loadDetail(m)"
        >
          <div class="mail-item__row1">
            <span class="mail-item__from">{{ formatFrom(m) }}</span>
            <span class="mail-item__date">{{ formatTime(m.sentDate) }}</span>
          </div>
          <div class="mail-item__subject">{{ m.subject || '(无主题)' }}</div>
          <div v-if="m.snippet" class="mail-item__snippet">{{ m.snippet }}</div>
        </button>
      </div>

      <!-- 邮件详情 -->
      <div class="mail-detail" ref="reader">
        <el-button class="mail-back" text type="primary" @click="clearDetail">返回邮件列表</el-button>
        <el-skeleton v-if="detailLoading" :rows="4" animated />
        <el-alert v-else-if="detailFailed" type="error" :closable="false">
          邮件正文加载失败 <el-button type="primary" link @click="retryDetail">重试</el-button>
        </el-alert>
        <el-empty v-else-if="!detail" description="点击左侧邮件查看详情" />
        <div v-else>
          <h3 class="mail-detail__subject">{{ detail.subject || '(无主题)' }}</h3>
          <div class="mail-detail__meta">
            <span><strong>发件人：</strong>{{ formatAddr(detail.from, detail.fromPersonal) }}</span>
            <span v-if="detail.to"><strong>收件人：</strong>{{ detail.to }}</span>
            <span v-if="detail.sentDate"><strong>时间：</strong>{{ formatTime(detail.sentDate) }}</span>
          </div>
          <el-divider />
          <div v-if="detail.textBody" class="mail-detail__text">{{ detail.textBody }}</div>
          <div v-else-if="detail.htmlBody" class="mail-detail__html" v-html="sanitizedHtml"></div>
          <el-empty v-else description="(无正文)" />
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { wasReported } from '@/api/request'

import PageHint from "@/components/common/PageHint.vue"
import { ref, computed, onMounted, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import {
  listEmailAccounts,
  getInbox,
  getMailDetail,
  type EmailAccountVO,
  type MailSummaryVO,
  type MailDetailVO,
} from '@/api/email'
import { sanitizeHtml } from '@/utils/markdown'

const route = useRoute()
const router = useRouter()
const accounts = ref<EmailAccountVO[]>([])
const selectedAccountId = ref<number | undefined>(undefined)
const messages = ref<MailSummaryVO[]>([])
const detail = ref<MailDetailVO | null>(null)
const selectedSeq = ref<number | null>(null)
const loading = ref(false)
const limit = ref(20)

const accountsLoading = ref(true)
const accountsFailed = ref(false)
const listFailed = ref(false)
const detailFailed = ref(false)
const detailLoading = ref(false)
const keyword = ref('')
const unreadOnly = ref(false)
const reader = ref<HTMLElement>()
let listVersion = 0
let detailVersion = 0

const filtered = computed(() => {
  const term = keyword.value.trim().toLowerCase()
  return messages.value.filter(m => (!unreadOnly.value || !m.seen) &&
    (!term || [m.from, m.fromPersonal, m.subject, m.snippet].some(s => s?.toLowerCase().includes(term))))
})

function clearFilters() {
  keyword.value = ''
  unreadOnly.value = false
}

function clearDetail() {
  detailVersion++
  selectedSeq.value = null
  detail.value = null
  detailFailed.value = detailLoading.value = false
}

watch(filtered, list => {
  if (selectedSeq.value !== null && !list.some(m => m.messageSeq === selectedSeq.value)) clearDetail()
})

async function loadAccounts() {
  accountsLoading.value = true
  accountsFailed.value = false
  try {
    const res = await listEmailAccounts()
    accounts.value = res.data || []
    if (!accounts.value.length) return
    const selected = accounts.value.find(a => a.id === Number(route.query.accountId))
    selectedAccountId.value = (selected || accounts.value.find(a => a.isDefault === 1) || accounts.value[0]).id
    void reload()
  } catch (e: any) {
    accountsFailed.value = true
    if (!wasReported(e)) ElMessage.error(e?.message || '加载邮箱账户失败')
  } finally { accountsLoading.value = false }
}

function switchAccount() {
  clearFilters()
  void reload()
}

async function reload() {
  const id = selectedAccountId.value
  if (!id) return
  const version = ++listVersion
  clearDetail()
  messages.value = []
  listFailed.value = false
  loading.value = true
  try {
    const res = await getInbox(id, limit.value || 20)
    if (version === listVersion) messages.value = res.data?.messages || []
  } catch (e: any) {
    if (version !== listVersion) return
    listFailed.value = true
    if (!wasReported(e)) ElMessage.error(e?.message || '拉取收件箱失败')
  } finally {
    if (version === listVersion) loading.value = false
  }
}

async function loadDetail(m: MailSummaryVO) {
  const id = selectedAccountId.value
  if (!id) return
  const version = ++detailVersion
  selectedSeq.value = m.messageSeq
  detail.value = null
  detailFailed.value = false
  detailLoading.value = true
  if (reader.value) reader.value.scrollTop = 0
  try {
    const res = await getMailDetail(id, m.messageSeq)
    if (version === detailVersion) {
      detail.value = res.data
      detailFailed.value = !res.data
    }
  } catch (e: any) {
    if (version !== detailVersion) return
    detailFailed.value = true
    if (!wasReported(e)) ElMessage.error(e?.message || '加载邮件详情失败')
  } finally {
    if (version === detailVersion) detailLoading.value = false
  }
}

function retryDetail() {
  const item = messages.value.find(m => m.messageSeq === selectedSeq.value)
  if (item) void loadDetail(item)
}

function goBind() {
  router.push({ name: 'EmailAccounts' })
}

function formatFrom(m: MailSummaryVO): string {
  return formatAddr(m.from, m.fromPersonal) || '(未知发件人)'
}

function formatAddr(addr?: string, personal?: string): string {
  if (!addr) return ''
  return personal ? `${personal} <${addr}>` : addr
}

function formatTime(s?: string): string {
  if (!s) return ''
  const d = new Date(s)
  if (isNaN(d.getTime())) return s
  const now = new Date()
  const sameDay = d.toDateString() === now.toDateString()
  return sameDay
    ? d.toLocaleTimeString('zh-CN', { hour12: false })
    : d.toLocaleDateString('zh-CN') + ' ' + d.toLocaleTimeString('zh-CN', { hour12: false, hour: '2-digit', minute: '2-digit' })
}

// 邮件正文是**外部来信**写的，必须当不可信 HTML 处理：
// 和 Markdown 渲染共用同一套 DOMPurify 白名单（见 utils/markdown.ts 的说明），
// 原来的正则版本连 javascript: 链接都不挡。
const sanitizedHtml = computed(() => sanitizeHtml(detail.value?.htmlBody || ''))

watch(() => route.query.accountId, async (v) => {
  if (v && typeof v === 'string') {
    const matched = accounts.value.find(a => a.id === Number(v))
    if (matched && matched.id !== selectedAccountId.value) {
      selectedAccountId.value = matched.id
      switchAccount()
    }
  }
})

onMounted(loadAccounts)
</script>

<style scoped>
.account-picker { width: 260px; max-width: 100%; }
.mail-tools { position: sticky; top: 0; padding: 8px 0; background: var(--bg-page); z-index: 1; }
.mail-tools > div:last-child { display:flex; align-items:center; justify-content:space-between; font-size:12px; color:var(--text-secondary); }
.mail-back { display:none; }
.mail-detail { min-width:0; overflow-wrap:anywhere; }
.mail-item { width:100%; display:block; text-align:left; background:var(--bg-card); }

.inbox-page { padding: 24px; max-width: 1280px; margin: 0 auto; height: calc(100vh - 60px); display: flex; flex-direction: column; }
.inbox-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; gap: 12px; flex-wrap: wrap; }
.inbox-header h2 { margin: 0; }
.inbox-header__actions { display: flex; flex-wrap:wrap; min-width:0; gap: 8px; align-items: center; }
.inbox-body { flex: 1; display: flex; gap: 12px; overflow: hidden; }
.mail-list { width: 360px; overflow-y: auto; border-right: 1px solid var(--el-border-color-lighter); padding-right: 8px; }
.mail-item { padding: 12px; border-radius: 6px; cursor: pointer; border: 1px solid transparent; margin-bottom: 6px; }
.mail-item:hover { background: var(--el-fill-color-light); }
.mail-item--unread { background: var(--el-color-primary-light-9); }
.mail-item--unread .mail-item__subject { font-weight: 600; }
.mail-item--active { border-color: var(--el-color-primary); }
.mail-item__row1 { display: flex; justify-content: space-between; gap: 8px; font-size: 12px; color: var(--el-text-color-secondary); margin-bottom: 4px; }
.mail-item__from { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mail-item__date { white-space: nowrap; }
.mail-item__subject { font-size: 14px; color: var(--el-text-color-primary); margin-bottom: 4px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mail-item__snippet { font-size: 12px; color: var(--el-text-color-secondary); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mail-detail { flex: 1; overflow-y: auto; padding: 16px; background: var(--el-bg-color-page); border-radius: 6px; }
.mail-detail__subject { margin: 0 0 8px 0; }
.mail-detail__meta { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: var(--el-text-color-secondary); }
.mail-detail__text { white-space: pre-wrap; line-height: 1.7; font-size: 14px; }
.mail-detail__html { line-height: 1.7; font-size: 14px; }
.mail-detail__html :deep(img) { max-width: 100%; }
.empty-tip { flex: 1; display: flex; align-items: center; justify-content: center; }
@media (max-width: 960px) {
  .inbox-page { padding: 0; height: calc(100dvh - 100px); }
  .inbox-header { margin-bottom:8px; }
  .account-picker { width:100%; }
  .mail-list { width:100%; padding-right:0; border:0; }
  .inbox-body.reading .mail-list, .inbox-body:not(.reading) .mail-detail { display:none; }
  .mail-back { display:inline-flex; margin-bottom:12px; }
}
</style>