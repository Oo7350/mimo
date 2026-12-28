<template>
  <div class="req-page">
    <div class="req-header">
      <div>
        <h2>我的申请</h2>
        <p class="req-header__sub">你提过的两类申请都在这里 —— 不用记得是哪张卡、也不用等通知。</p>
      </div>
      <el-button :loading="loading" @click="loadAll">
        <el-icon><Refresh /></el-icon> 刷新
      </el-button>
    </div>

    <PageHint>
      两条路都会走到这里：<b>变更申请</b>（改别人负责的工作项要审批）和<b>审批申请</b>（建项目 / 删项目这类管理动作）。
      以前变更申请只在那一张工作项的「版本与变更」页签里能看到 —— 提交完如果记不住是哪张卡，就等于没有进度。
      现在按状态一栏一栏列出来：谁在审、驳回了说什么、还能不能撤回。
      如果这条申请一直没人处理（比如你离职了、或者你既是报告人又是唯一能审的人），
      管理员可以在工作项的「版本与变更」里把它<b>作废</b> —— 作废之后那张卡才能重新提交变更。
    </PageHint>

    <el-tabs v-model="activeTab" class="req-tabs" @tab-change="onTabChange">
      <el-tab-pane name="changes">
        <template #label>
          变更申请
          <span v-if="changeCounts.all" class="req-tab-count">{{ changeCounts.all }}</span>
        </template>

        <!-- v2.22.43：按状态筛。以前的列表把待审/通过/作废混在一起，越用越长，"我还有几条在等人处理"只能靠眼睛数 -->
        <div class="req-filters">
          <!-- v2.22.46：栏上带条数（后端 GROUP BY 算的）。分页之后"本页条数"回答不了
               "我还有几条在等人处理" —— 那正是这排按钮存在的理由 -->
          <el-radio-group v-model="changeStatus" size="small" @change="onStatusChange">
            <el-radio-button value="">全部 {{ changeCounts.all || '' }}</el-radio-button>
            <el-radio-button value="PENDING">待处理 {{ changeCounts.pending || '' }}</el-radio-button>
            <el-radio-button value="APPROVED">已通过 {{ changeCounts.approved || '' }}</el-radio-button>
            <el-radio-button value="REJECTED">已驳回 {{ changeCounts.rejected || '' }}</el-radio-button>
            <el-radio-button value="WITHDRAWN">已撤回 {{ changeCounts.withdrawn || '' }}</el-radio-button>
            <el-radio-button value="VOIDED">已作废 {{ changeCounts.voided || '' }}</el-radio-button>
          </el-radio-group>
        </div>

        <SkeletonLoader v-if="loadingChanges" variant="list-item" :count="3" />

        <EmptyGuide
          v-else-if="changeTotal === 0"
          :icon="EditPen"
          title="还没有提交过变更申请"
          reason="在工作项详情 →「版本与变更」里改别人负责的卡，会生成一条变更申请，提交后就会出现在这里。"
          action-label=""
        />

        <el-table v-else :data="changes" class="req-table" stripe>
          <el-table-column label="工作项" min-width="240">
            <template #default="{ row }">
              <div class="req-issue">
                <span class="req-issue__key">{{ row.issueKey || `#${row.issueId}` }}</span>
                <span class="req-issue__title">{{ row.issueTitle }}</span>
              </div>
              <div class="req-issue__sub">
                {{ row.projectName || '未知项目' }}
                <span v-if="row.versionConflict" class="req-issue__conflict">基础版本 v{{ row.baseVersion }} 已过期</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="申请理由" min-width="200">
            <template #default="{ row }">
              <span class="req-reason">{{ row.changeReason || '（未填）' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="提交时间" width="160">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="110">
            <template #default="{ row }">
              <el-tag :type="statusTag(row.status)" size="small" effect="light">
                {{ statusText(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="审批人 / 意见" min-width="200">
            <template #default="{ row }">
              <span v-if="row.reviewerName" class="req-reviewer">{{ row.reviewerName }}</span>
              <span v-else-if="row.status === 'PENDING'" class="req-reviewer req-reviewer--none">
                {{ row.reviewerHint || '还没人处理' }}
              </span>
              <span v-else class="req-reviewer req-reviewer--none">—</span>
              <div v-if="row.reviewNote" class="req-note">{{ row.reviewNote }}</div>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" align="right">
            <template #default="{ row }">
              <el-button
                v-if="row.canWithdraw"
                text
                type="danger"
                :loading="busyId === `c${row.id}`"
                @click="withdrawChange(row)"
              >
                撤回
              </el-button>
              <!-- v2.22.44：被驳回 / 撤回 / 作废之后，这里以前是空的 —— 只能自己记住当初改哪几项 -->
              <el-button
                v-if="canResubmit(row)"
                text
                type="primary"
                @click="resubmit(row)"
              >
                重提
              </el-button>
              <span v-else class="req-muted">—</span>
            </template>
          </el-table-column>
        </el-table>

        <!-- v2.22.46：真分页。以前 page/size 收下就丢，一页永远等于"全部" -->
        <el-pagination
          v-if="changeTotal > 0"
          v-model:current-page="changePage"
          v-model:page-size="changeSize"
          class="req-pager"
          :total="changeTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @size-change="onChangeSizeChange"
          @current-change="loadChanges"
        />
      </el-tab-pane>

      <el-tab-pane name="approvals">
        <template #label>
          审批申请
          <span v-if="approvalCounts.all" class="req-tab-count">{{ approvalCounts.all }}</span>
        </template>

        <SkeletonLoader v-if="loadingApprovals" variant="list-item" :count="3" />

        <EmptyGuide
          v-else-if="approvalTotal === 0"
          :icon="Files"
          title="还没有提交过审批申请"
          reason="普通成员建项目、删项目这类动作要先走审批：在工作台或项目列表触发后会生成一条申请，进度会出现在这里。"
          action-label=""
        />

        <el-table v-else :data="approvals" class="req-table" stripe>
          <el-table-column label="申请内容" min-width="260">
            <template #default="{ row }">
              <div class="req-issue">
                <span class="req-issue__key">{{ approvalTypeText(row.targetType) }}</span>
                <span class="req-issue__title">{{ row.title || '（无标题）' }}</span>
              </div>
              <div class="req-issue__sub">
                {{ row.teamName || row.projectName || '—' }}
              </div>
            </template>
          </el-table-column>
          <el-table-column label="说明" min-width="200">
            <template #default="{ row }">
              <span class="req-reason">{{ row.description || '（未填）' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="提交时间" width="160">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="110">
            <template #default="{ row }">
              <el-tag :type="statusTag(row.status)" size="small" effect="light">
                {{ statusText(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="处理人 / 原因" min-width="180">
            <template #default="{ row }">
              <span v-if="row.approverUsername" class="req-reviewer">{{ row.approverUsername }}</span>
              <span v-else class="req-reviewer req-reviewer--none">还没人处理</span>
              <div v-if="row.rejectReason" class="req-note">{{ row.rejectReason }}</div>
              <div v-if="row.execStatus === 'FAILED'" class="req-note req-note--warn">
                通过后执行失败：{{ row.execError || '未知原因' }}
              </div>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="100" align="right">
            <template #default="{ row }">
              <el-button
                v-if="row.status === 'PENDING'"
                text
                type="danger"
                :loading="busyId === `a${row.id}`"
                @click="withdrawApprovalReq(row)"
              >
                撤回
              </el-button>
              <span v-else class="req-muted">—</span>
            </template>
          </el-table-column>
        </el-table>

        <el-pagination
          v-if="approvalTotal > 0"
          v-model:current-page="approvalPage"
          v-model:page-size="approvalSize"
          class="req-pager"
          :total="approvalTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @size-change="onApprovalSizeChange"
          @current-change="loadApprovals"
        />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { wasReported } from '@/api/request'

import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, EditPen, Files } from '@element-plus/icons-vue'
import PageHint from '@/components/common/PageHint.vue'
import EmptyGuide from '@/components/common/EmptyGuide.vue'
import SkeletonLoader from '@/components/common/SkeletonLoader.vue'
import {
  getMyChangeRequestCounts,
  listMyIssueChangeRequests,
  withdrawIssueChangeRequest,
} from '@/api/issue-governance'
import { getMyApprovalCounts, getMyApprovals, withdrawApproval } from '@/api/approval'
import type { IssueChangeRequest } from '@/types/governance'

interface ApprovalRow {
  id: number
  teamId?: number
  teamName?: string
  projectId?: number
  projectName?: string
  targetType: string
  title?: string
  description?: string
  status: string
  approverUsername?: string
  rejectReason?: string
  execStatus?: string | null
  execError?: string | null
  createdAt: string
}

const activeTab = ref<'changes' | 'approvals'>('changes')
/** v2.22.43：变更申请的状态筛选（空 = 全部） */
const changeStatus = ref('')
const changes = ref<IssueChangeRequest[]>([])
const approvals = ref<ApprovalRow[]>([])
const loadingChanges = ref(false)
const loadingApprovals = ref(false)
const loading = ref(false)
const router = useRouter()
const busyId = ref('')

/**
 * v2.22.46：两个页签各自分页 + 各自计数。
 *
 * 以前这两块都是「一次拉全部」：接口收了 page/size 也不理（BUG-250），
 * 所以页签上的数字其实是「这一页有几条」。现在 total / 每栏条数都由后端算，前端只显示。
 */
const changePage = ref(1)
const changeSize = ref(20)
const changeTotal = ref(0)
const changeCounts = ref({ all: 0, pending: 0, approved: 0, rejected: 0, withdrawn: 0, voided: 0 })
const approvalPage = ref(1)
const approvalSize = ref(20)
const approvalTotal = ref(0)
const approvalCounts = ref({ all: 0, pending: 0, approved: 0, rejected: 0 })

/**
 * 两个页签分开加载：审批申请是所有人的常态数据，变更申请只有提过的人才有 ——
 * 一次拉两份会让"空"和"慢"看起来一样，用户分不清是没数据还是没加载完。
 */
async function loadChanges() {
  loadingChanges.value = true
  try {
    const res: any = await listMyIssueChangeRequests({
      status: changeStatus.value || undefined,
      page: changePage.value,
      size: changeSize.value,
    })
    changes.value = res?.data?.records ?? []
    changeTotal.value = res?.data?.total ?? 0
    // 当前页可能是"最后一页被移空"（撤回一条之后）：退回上一页，别留个空表格说不出话
    if (changes.value.length === 0 && changeTotal.value > 0 && changePage.value > 1) {
      changePage.value = Math.max(1, Math.ceil(changeTotal.value / changeSize.value))
      return loadChanges()
    }
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '变更申请加载失败')
    changes.value = []
    changeTotal.value = 0
  } finally {
    loadingChanges.value = false
  }
}

async function loadChangeCounts() {
  try {
    const res: any = await getMyChangeRequestCounts()
    if (res?.data) changeCounts.value = { ...changeCounts.value, ...res.data }
  } catch {
    // 计数失败不该让整页报错：列表与总数仍然是准的，这里只是少几个角标
  }
}

function onStatusChange() {
  changePage.value = 1
  loadChanges()
}

function onChangeSizeChange() {
  changePage.value = 1
  loadChanges()
}

async function loadApprovals() {
  loadingApprovals.value = true
  try {
    const res: any = await getMyApprovals({ page: approvalPage.value, size: approvalSize.value })
    approvals.value = res?.data?.records ?? []
    approvalTotal.value = res?.data?.total ?? 0
    if (approvals.value.length === 0 && approvalTotal.value > 0 && approvalPage.value > 1) {
      approvalPage.value = Math.max(1, Math.ceil(approvalTotal.value / approvalSize.value))
      return loadApprovals()
    }
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '审批申请加载失败')
    approvals.value = []
    approvalTotal.value = 0
  } finally {
    loadingApprovals.value = false
  }
}

async function loadApprovalCounts() {
  try {
    const res: any = await getMyApprovalCounts()
    if (res?.data) approvalCounts.value = { ...approvalCounts.value, ...res.data }
  } catch {
    // 同上：计数是锦上添花，坏了也不能连累列表
  }
}

function onApprovalSizeChange() {
  approvalPage.value = 1
  loadApprovals()
}

async function loadAll() {
  loading.value = true
  try {
    await Promise.all([loadChanges(), loadApprovals(), loadChangeCounts(), loadApprovalCounts()])
  } finally {
    loading.value = false
  }
}

function onTabChange() {
  // 页签切换不重新拉：数据是同一批，重复请求只会让"刷新"这个按钮失去意义
}

/** 只有"死了"的申请才谈得上重提：待审的等结果、通过的没必要 */
function canResubmit(row: IssueChangeRequest) {
  return ['REJECTED', 'WITHDRAWN', 'VOIDED'].includes(row.status)
}

/**
 * 「基于这条重提」：跳回那张卡，并把原字段带过去（草稿由后端算，含"现在是什么值"）。
 * 之前这里什么都没有 —— 用户只能自己记住当初要改哪几项，再手打一遍。
 */
function resubmit(row: IssueChangeRequest) {
  // 有 projectId 就直接去看板（`?issue=` 是打开详情的那条约定），少走一次中转；
  // 没有就落到 `/issues/:id` 落地页（它会把 query 一起带过去，v2.22.44）
  const query = { resubmit: String(row.id) }
  if (row.projectId) {
    router.push({ path: `/projects/${row.projectId}/board`, query: { ...query, issue: String(row.issueId) } })
  } else {
    router.push({ path: `/issues/${row.issueId}`, query })
  }
}

async function withdrawChange(row: IssueChangeRequest) {
  try {
    await ElMessageBox.confirm(
      `撤回后这条申请就作废了，「${row.issueKey || '#' + row.issueId}」上的改动不会生效。确定撤回？`,
      '撤回变更申请',
      { type: 'warning', confirmButtonText: '撤回', cancelButtonText: '算了' },
    )
  } catch { return }
  busyId.value = `c${row.id}`
  try {
    await withdrawIssueChangeRequest(row.id)
    ElMessage.success('已撤回')
    await Promise.all([loadChanges(), loadChangeCounts()])
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '撤回失败')
  } finally {
    busyId.value = ''
  }
}

async function withdrawApprovalReq(row: ApprovalRow) {
  try {
    await ElMessageBox.confirm(
      `撤回后这条审批申请就作废了，「${row.title || '这条申请'}」不会被执行。确定撤回？`,
      '撤回审批申请',
      { type: 'warning', confirmButtonText: '撤回', cancelButtonText: '算了' },
    )
  } catch { return }
  busyId.value = `a${row.id}`
  try {
    await withdrawApproval(row.id)
    ElMessage.success('已撤回')
    await Promise.all([loadApprovals(), loadApprovalCounts()])
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '撤回失败')
  } finally {
    busyId.value = ''
  }
}

function statusText(status: string) {
  switch (status) {
    case 'PENDING': return '待处理'
    case 'APPROVED': return '已通过'
    case 'REJECTED': return '已驳回'
    case 'WITHDRAWN': return '已撤回'
    case 'VOIDED': return '已作废'
    default: return status || '—'
  }
}

function statusTag(status: string): 'success' | 'warning' | 'danger' | 'info' {
  switch (status) {
    case 'PENDING': return 'warning'
    case 'APPROVED': return 'success'
    case 'REJECTED': return 'danger'
    case 'VOIDED': return 'info'
    default: return 'info'
  }
}

function approvalTypeText(targetType?: string) {
  switch (targetType) {
    case 'PROJECT_CREATE': return '建项目'
    case 'PROJECT_DELETE': return '删项目'
    case 'PROJECT_UPDATE': return '改项目'
    case 'ISSUE_DELETE': return '删任务'
    case 'SPRINT_DELETE': return '删迭代'
    default: return targetType || '申请'
  }
}

function formatTime(v?: string) {
  if (!v) return '—'
  const d = new Date(v)
  if (Number.isNaN(d.getTime())) return v
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

onMounted(loadAll)
</script>

<style scoped>
.req-page {
  padding: 24px;
  max-width: 1180px;
  margin: 0 auto;
}
.req-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 12px;
}
.req-header h2 {
  margin: 0 0 4px;
}
.req-header__sub {
  margin: 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.req-tabs {
  margin-top: 8px;
}
.req-tab-count {
  display: inline-block;
  min-width: 18px;
  margin-left: 6px;
  padding: 0 5px;
  border-radius: 9px;
  background: var(--el-fill-color);
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 18px;
  text-align: center;
}
.req-filters {
  margin: 4px 0 12px;
}
/* v2.22.46：分页条（两个页签共用） */
.req-pager {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}

.req-table {
  width: 100%;
}
.req-issue {
  display: flex;
  align-items: baseline;
  gap: 8px;
}
.req-issue__key {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
}
.req-issue__title {
  font-weight: 600;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.req-issue__sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.req-issue__conflict {
  margin-left: 8px;
  color: var(--el-color-warning);
}
.req-reason {
  color: var(--el-text-color-regular);
  font-size: 13px;
}
.req-reviewer {
  color: var(--el-text-color-regular);
  font-size: 13px;
}
.req-reviewer--none {
  color: var(--el-text-color-placeholder);
}
.req-note {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.req-note--warn {
  color: var(--el-color-danger);
}
.req-muted {
  color: var(--el-text-color-placeholder);
}
</style>
