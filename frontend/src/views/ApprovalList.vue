<template>
  <div class="approval-page">
    <PageHeader title="审批管理" :subtitle="pageSubtitle" />

    <!-- 从通知点进来时高亮那条请求：否则用户落到一个列表页，还得自己找刚收到的是哪一条 -->
    <el-alert
      v-if="highlightId"
      class="approval-page__from-notif"
      type="info"
      show-icon
      closable
      :title="highlightFound ? `来自通知 · 审批 #${highlightId}` : `审批 #${highlightId} 不在当前列表，请核对筛选条件或切换页签`"
      @close="highlightId = null"
    />

    <el-tabs v-model="activeTab" @tab-change="onTabChange">
      <!--
        「待审批」只对管理员/团队管理员显示（v2.22.30 / BUG-207）。
        普通成员没有待审批，但他**必须**能进这一页看自己提过的申请 —— 通知里那个
        「审批已通过」的点击就是指向这里的，把整页弹回工作台等于把他的申请进度藏起来
        （CI run #112 就是这么红的：chain-links 用 lisi 点通知，lisi 在全新库里不是团队管理员）。
      -->
      <el-tab-pane v-if="isManager" label="待审批" name="pending">
        <!--
          读不出来 ≠ 没有请求（v2.22.30 / BUG-207）。
          以前 fetchData 把两个接口塞进一个 Promise.all，还配一个空 catch：
          普通成员调 /approvals/pending 必然 403，于是「待审批」和「我的申请」**同时**被丢掉，
          界面显示"你还没提过审批请求"——而他其实提过 100 条。空状态在撒谎。
        -->
        <div v-if="pendingError" class="approval-page__error">
          <el-alert
            type="error"
            show-icon
            :closable="false"
            title="待审批列表没读出来（不是「没有请求」）"
            :description="pendingError"
          />
          <el-button size="small" type="primary" plain @click="fetchPending">重试</el-button>
        </div>

        <el-alert v-for="r in failures" :key="r.id" type="error" :closable="false" show-icon>
          <template #title>申请 #{{ r.id }} 已通过，但执行失败</template>
          {{ approvalImpact(r) }}
          <el-button link type="primary" :disabled="actingId !== null" @click="handleDecision(r,true,true)">重新执行</el-button>
        </el-alert>
        <div v-if="!pendingError && pendingList.length" class="approval-search">
          <el-input v-model="keyword" clearable placeholder="搜索编号、请求、申请人、团队或类型" aria-label="搜索待审批" />
          <el-select v-model="kind" clearable placeholder="全部类型" aria-label="按申请类型筛选">
            <el-option v-for="key in kinds" :key="key" :label="typeLabel(key)" :value="key" />
          </el-select>
          <span>{{ filteredPending.length }} / {{ pendingList.length }} 项</span>
        </div>
        <el-table
          v-if="!pendingError"
          :data="filteredPending"
          v-loading="pendingLoading"
          :row-class-name="highlightRowClass"
        >
          <!-- 表格空态也要说清"这条流程长什么样"，不能只写"暂无" -->
          <template #empty>
            <el-button v-if="(keyword.trim() || kind) && pendingList.length" link type="primary" @click="keyword = kind = ''">无匹配结果，清空搜索</el-button>
            <EmptyGuide v-else
              :icon="Stamp"
              title="现在没有需要你审批的请求"
              :reason="pendingDenied
                ? '你是这个团队的成员，但不是审批人 —— 审批由团队管理员处理，所以这一栏对你一直是空的。你提过的申请在「我的申请」里。'
                : '别人删项目、改项目这类敏感操作会先落到这里，由你通过或拒绝；处理完会通知申请人。你所在的团队/项目里有人提请求时，这里会自动出现。'"
            />
          </template>
          <el-table-column label="待处理请求">
            <template #default="{ row }">
              <article class="request-line">
                <div>
                  <div class="request-meta">
                    <el-tag size="small" :type="row.targetType === 'PROJECT_DELETE' ? 'danger' : 'info'">{{ typeLabel(row.targetType) }}</el-tag>
                    <span>#{{ row.id }}</span>
                    <time :title="row.createdAt">{{ formatTime(row.createdAt) }}</time>
                  </div>
                  <strong>{{ row.title }}</strong>
                  <div class="impact" :class="{ danger:row.targetType === 'PROJECT_DELETE' }">{{ approvalImpact(row) }}</div>
                  <div class="request-meta">{{ requester(row) }} · {{ teamLabel(row) }}<template v-if="row.projectName"> · {{ row.projectName }}</template></div>
                  <details v-if="row.description && row.description !== row.title">
                    <summary>申请说明</summary>{{ row.description }}
                  </details>
                </div>
                <div class="decision">
                  <el-button :type="row.targetType === 'PROJECT_DELETE' ? 'danger' : 'primary'" :disabled="actingId !== null" @click="handleDecision(row,true)">{{ row.targetType === 'ISSUE_CLAIM' ? '同意认领' : row.targetType === 'PROJECT_DELETE' ? '审核删除' : '通过' }}</el-button>
                  <el-button type="danger" plain :disabled="actingId !== null" @click="handleDecision(row,false)">拒绝</el-button>
                </div>
              </article>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane v-if="isManager" label="审批历史" name="history">
        <ApprovalHistory v-if="activeTab === 'history'" />
      </el-tab-pane>
      <el-tab-pane label="我的申请" name="mine">
        <!-- 同理：这里读失败也不能显示成"你还没提过" -->
        <div v-if="myError" class="approval-page__error">
          <el-alert
            type="error"
            show-icon
            :closable="false"
            title="你的申请列表没读出来（不是「你没提过」）"
            :description="myError"
          />
          <el-button size="small" type="primary" plain @click="fetchMine">重试</el-button>
        </div>

        <el-table v-else :data="myList" v-loading="myLoading" :row-class-name="highlightRowClass">
          <template #empty>
            <EmptyGuide
              :icon="DocumentChecked"
              title="你还没提过审批请求"
              reason="删项目、改项目这类动到别人东西的操作，不会直接生效，而是先在这里生成一条请求，等管理员通过；工作项的删除由它的负责人、创建人或管理员直接操作（不需要走这里）。列表里能看到自己提交过的每一条和它们的处理结果。"
            />
          </template>
          <el-table-column label="申请与处理结果">
            <template #default="{ row }">
              <article class="request-line">
                <div>
                  <div class="request-meta">#{{ row.id }} · {{ typeLabel(row.targetType) }} · {{ formatTime(row.createdAt) }}</div>
                  <strong>{{ row.title }}</strong>
                  <div class="request-meta">{{ teamLabel(row) }}<template v-if="row.approverUsername"> · 处理人 {{ row.approverUsername }}</template></div>
                  <div v-if="row.rejectReason">拒绝原因：{{ row.rejectReason }}</div>
                  <div v-if="row.execStatus === 'FAILED'" class="execution-error">执行失败 {{ row.execError }}</div>
                </div>
                <el-tag :type="row.status === 'APPROVED' ? 'success' : row.status === 'REJECTED' ? 'danger' : 'warning'">
                  {{ row.status === 'APPROVED' ? '通过' : row.status === 'REJECTED' ? '拒绝' : row.status === 'WITHDRAWN' ? '已撤回' : '待处理' }}
                </el-tag>
              </article>
            </template>
          </el-table-column>
        </el-table>

        <!-- v2.22.46：真分页（以前 page/size 收下就丢，这一页永远等于"全部"） -->
        <el-pagination
          v-if="myTotal > 0"
          v-model:current-page="myPage"
          v-model:page-size="mySize"
          class="approval-page__pager"
          :total="myTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @size-change="onMySizeChange"
          @current-change="fetchMine"
        />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ApprovalHistory from './ApprovalHistory.vue'
import { getPendingApprovals, getAllPendingApprovals, getMyApprovals } from '@/api/approval'
import { approvalImpact, useApprovalDecision } from '@/composables/useApprovalDecision'
import { getMyTeams } from '@/api/team'
import { useUserStore } from '@/store/user'
import PageHeader from '@/components/common/PageHeader.vue'
import EmptyGuide from '@/components/common/EmptyGuide.vue'
import { Stamp, DocumentChecked } from '@element-plus/icons-vue'
import { formatRelativeTime } from '@/utils/constants'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/** 审批人（系统管理员 / 团队管理员）才看「待审批」；普通成员只有「我的申请」 */
const isManager = computed(() => userStore.isManager)
const pageSubtitle = computed(() =>
  isManager.value ? '处理团队成员的审批请求' : '你提过的审批请求与处理结果'
)

const activeTab = ref('pending')
const pendingLoading = ref(false)
const myLoading = ref(false)
const pendingList = ref<any[]>([])
const { actingId, failures, handleDecision } = useApprovalDecision(fetchPending)
const keyword = ref('')
const kind = ref('')
const kinds = computed(() => [...new Set<string>(pendingList.value.map(row => row.targetType).filter(Boolean))])
const requester = (row: any) => row.requesterUsername || (row.requesterId ? `申请人 #${row.requesterId}` : '申请人信息缺失')
const teamLabel = (row: any) => row.teamName || (row.teamId ? `团队 #${row.teamId}` : '未关联团队')
const filteredPending = computed(() => {
  const term = keyword.value.trim().toLowerCase()
  return pendingList.value.filter(row => (!kind.value || row.targetType === kind.value)
    && (!term || [`#${row.id}`, row.title, requester(row), teamLabel(row), row.projectName, approvalImpact(row), typeLabel(row.targetType)]
      .some(value => value?.toLowerCase().includes(term))))
})
watch(kinds, keys => { if (!keys.includes(kind.value)) kind.value = '' })
const myList = ref<any[]>([])
// v2.22.46：我的申请分页（total 由后端算，别拿列表长度当"我提过几条"）
const myPage = ref(1)
const mySize = ref(20)
const myTotal = ref(0)
/** 「读取失败」与「真的没有」必须分开：前者要能重试并说明原因，后者才是空状态 */
const pendingError = ref('')
const myError = ref('')
/** 普通成员：后端明确拒绝他看待审批（不是空，是没这个权限） */
const pendingDenied = ref(false)

/** 通知里带过来的审批 id，用来高亮那一行（通知点击 → /admin/approvals?id=…） */
const highlightId = ref<number | null>(
  route.query.id ? Number(route.query.id) || null : null
)

watch(() => route.query.id, value => {
  highlightId.value = Number(value) || null
  keyword.value = kind.value = ''
  if (!highlightId.value) return
  if (activeTab.value === 'pending' && isManager.value) void fetchPending()
  else void fetchMine()
})

const highlightFound = computed(() => (activeTab.value === 'pending' ? filteredPending.value : myList.value)
  .some(row => Number(row.id) === highlightId.value))
watch([highlightId, highlightFound, activeTab], () => {
  if (highlightId.value && highlightFound.value) {
    document.querySelector('.approval-page .el-tab-pane:not([aria-hidden="true"]) .approval-row--highlight')
      ?.scrollIntoView({ block: 'nearest' })
  }
}, { flush: 'post' })

function highlightRowClass({ row }: { row: any }) {
  return highlightId.value && Number(row.id) === highlightId.value ? 'approval-row--highlight' : ''
}

function typeLabel(t: string) {
  const m: Record<string, string> = {
    PROJECT_CREATE: '创建项目', PROJECT_UPDATE: '修改项目', PROJECT_DELETE: '删除项目',
    PROJECT_MEMBER_ADD: '添加成员', ISSUE_CLAIM: '认领任务'
  }
  return m[t] || t
}

function formatTime(s: string) { return formatRelativeTime(s) }

/** 把请求层抛出来的错误压成一句人话（接口有时只给 message，有时给 response.data.message） */
function describeError(e: any): string {
  return (
    e?.response?.data?.message ||
    e?.response?.data?.msg ||
    e?.message ||
    '未知错误'
  )
}

/**
 * 待审批：按后端给的作用域取。
 *
 * - `SYSTEM`（系统管理员）：`GET /approvals/pending`，全员的那一份。
 * - `TEAM`（团队管理员）：`GET /approvals/team/{id}/pending`，一个团队一份。
 *   以前这里无脑调系统管理员接口，团队管理员必然被 403 挡住，偏偏页面又是给团队管理员用的。
 * - `NONE`（普通成员）：不发请求，直接把"为什么你没有"讲清楚。
 */
async function fetchPending() {
  if (pendingLoading.value) return
  pendingLoading.value = true
  pendingError.value = ''
  pendingDenied.value = false
  try {
    if (userStore.adminScope === 'SYSTEM') {
      const r = await getAllPendingApprovals()
      pendingList.value = r.data || []
      return
    }
    if (userStore.adminScope === 'NONE') {
      pendingList.value = []
      pendingDenied.value = true
      return
    }
    // 团队管理员的团队可能有好几个：逐个问，后端对"我不是这个团队审批人"的会 403，跳过即可
    const teams = (await getMyTeams()).data || []
    const merged = new Map<number, any>()
    let readable = 0
    for (const t of teams) {
      try {
        const r = await getPendingApprovals(t.id)
        readable += 1
        ;(r.data || []).forEach((a: any) => merged.set(a.id, a))
      } catch (error: any) {
        // 仅无审批权限的团队可以跳过，网络或服务故障需要展示重试入口。
        if (error?.response?.status !== 403 && error?.response?.data?.code !== 403) throw error
      }
    }
    pendingList.value = [...merged.values()]
    pendingDenied.value = readable === 0
  } catch (e: any) {
    pendingError.value = describeError(e)
    pendingList.value = []
  } finally {
    pendingLoading.value = false
  }
}

/** 我的申请：独立请求、独立报错。它的成败不该被"待审批"连坐 */
let mineRequest = 0
async function fetchMine(): Promise<void> {
  const seq = ++mineRequest
  myLoading.value = true
  myError.value = ''
  try {
    const r = await getMyApprovals({ page: myPage.value, size: mySize.value })
    if (seq !== mineRequest) return
    myList.value = r.data?.records || []
    myTotal.value = r.data?.total || 0
    // 最后一页被移空（撤回一条之后）：退回最后一页，别留个空表格
    if (myList.value.length === 0 && myTotal.value > 0 && myPage.value > 1) {
      myPage.value = Math.max(1, Math.ceil(myTotal.value / mySize.value))
      return fetchMine()
    }
  } catch (e: any) {
    if (seq !== mineRequest) return
    myError.value = describeError(e)
    myList.value = []
    myTotal.value = 0
  } finally {
    if (seq === mineRequest) myLoading.value = false
  }
}

function onMySizeChange() {
  myPage.value = 1
  fetchMine()
}

function onTabChange(name: string | number) {
  if (name === 'pending') fetchPending()
  else if (name === 'mine') fetchMine()
  if (name === 'history' || route.query.tab === 'history') {
    const query = { ...route.query }
    if (name === 'history') {
      query.tab = 'history'
      delete query.id
      failures.value = []
    } else delete query.tab
    void router.replace({ query })
  }
}



/**
 * 进页面先确认"我是谁"再决定取哪一份（v2.22.30）。
 *
 * 为什么要等 `GET /auth/profile`：刷新 / 从通知直接进来时 token 在 localStorage 里，
 * `userInfo` 还是空的，`adminScope` 会退回 `NONE` —— 管理员会被当成普通成员，
 * 「待审批」标签直接不渲染（第一版就是这里翻的车，CI run #112 红在 chain-links）。
 */
onMounted(async () => {
  if (!userStore.userInfo) await userStore.fetchUserInfo()
  if (isManager.value) {
    if (route.query.tab === 'history') activeTab.value = 'history'
    else fetchPending()
  } else {
    activeTab.value = 'mine'
  }
  fetchMine()
})

// 身份晚到（profile 请求慢）时补一次：标签出现了再去取那一份数据
watch(isManager, (yes) => {
  if (yes && !pendingList.value.length) fetchPending()
})
</script>

<style scoped>
.approval-search { display:flex; align-items:center; gap:12px; margin-bottom:14px; color:var(--text-secondary); font-size:13px; }
.approval-search .el-input { max-width:360px; min-width:0; }
.approval-search span { white-space:nowrap; }
.approval-page__from-notif {
  margin-bottom: 12px;
}

/* v2.22.46：我的申请分页条 */
.approval-page__pager {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}

.approval-page__error {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  margin: 4px 0 12px;
}

/* 通知带来的那条请求：用左侧色条 + 淡背景标出来，不刺眼但能一眼找到 */
:deep(.approval-row--highlight) > td {
  background: var(--color-primary-lighter) !important;
}

:deep(.approval-row--highlight) > td:first-child {
  box-shadow: inset 3px 0 0 var(--color-primary);
}

.approval-page { container-type:inline-size; padding-bottom:68px }
.approval-search { flex-wrap:wrap }
.approval-search .el-input { flex:1 1 205px }
.approval-search .el-select { width:148px }
.request-line { display:flex; align-items:center; justify-content:space-between; gap:12px; padding:7px 4px; line-height:1.6; overflow-wrap:anywhere; word-break:normal }
.request-line strong { color:var(--text-primary); display:block; margin:4px 0; font-size:15px }
.request-meta { display:flex; align-items:center; gap:8px; flex-wrap:wrap; color:var(--text-regular); font-size:12px }
.request-line summary { cursor:pointer; color:var(--el-color-primary); width:fit-content }
.approval-page :deep(.el-alert) { margin-bottom:12px }
.impact { color:var(--color-primary); font-size:13px; overflow-wrap:anywhere; margin:5px 0 }
.impact.danger { color:var(--el-color-danger) }
.decision { display:flex; flex:none }
.execution-error { color:var(--el-color-danger) }
.approval-page__pager { flex-wrap:wrap; gap:6px }
@container(max-width:520px) {
  .request-line { align-items:flex-start; flex-direction:column }
  .approval-search .el-input { max-width:none; flex-basis:100% }
}
</style>
