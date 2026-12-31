<template>
  <div class="user-manage-page">
    <header class="directory-head">
      <div>
        <h1>账号管理 <span v-if="!loadFailed && !loading">{{ total }} 人</span></h1>
        <p>查看团队归属、交接工作，管理账号的登录权限。</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>
    <section class="directory">
      <form class="filter-form" @submit.prevent="onSearch">
        <el-input v-model="keyword" clearable :prefix-icon="Search" placeholder="用户名或邮箱" aria-label="搜索账号" @clear="onSearch" />
        <el-button type="primary" native-type="submit">查询</el-button>
        <el-button text @click="resetFilters">重置</el-button>
        <div class="status-filter" role="group" aria-label="账号状态">
          <button v-for="item in states" :key="item.value" type="button"
            :aria-pressed="status === item.value" @click="status = item.value; onSearch()">{{ item.label }}</button>
        </div>
      </form>
      <details class="policy">
        <summary>停用、交接和删除有什么区别？</summary>
        停用后账号无法继续访问，可以恢复。交接可转移未完成工作，但不会更换群主或项目负责人。
        删除不可撤销，未交接的工作项将变为未指派。请先转交团队和项目的负责人身份。
      </details>
      <el-alert v-if="loadFailed" type="error" :closable="false">
        账号列表加载失败 <el-button link type="primary" @click="load">重试</el-button>
      </el-alert>
      <div class="member-grid directory-labels" aria-hidden="true">
        <span>账号与状态</span><span>团队与工作</span><span>创建时间</span><span>操作</span>
      </div>
      <el-table :data="users" v-loading="loading" :show-header="false" aria-label="账号列表">
        <el-table-column label="账号信息及操作">
          <template #default="{ row }">
          <div class="member-grid">
            <div class="identity">
              <span class="monogram" aria-hidden="true">{{ row.username.slice(0,1).toUpperCase() }}</span>
              <div>
                <div class="row-main">
                  <b>{{ row.username }}</b>
                  <span class="state" :class="{ active: row.status === 'ACTIVE' }">{{ row.status === 'ACTIVE' ? '正常' : '已停用' }}</span>
                  <el-tag v-if="row.systemAdmin" size="small" type="warning">系统管理员</el-tag>
                </div>
                <div class="row-sub">{{ row.email }}</div>
                <div v-if="row.status !== 'ACTIVE'" class="row-sub">
                  {{ formatTime(row.disabledAt) }}<span v-if="row.disabledReason"> · {{ row.disabledReason }}</span>
                </div>
              </div>
            </div>
            <div class="relations">
              <div>{{ row.teamCount }} 个团队 · {{ row.projectCount }} 个项目</div>
              <span class="row-sub">未完成工作项 <b>{{ row.openIssueCount }}</b></span>
              <div v-if="row.ownedTeamCount || row.ownedProjectCount" class="row-sub flag-danger">
                负责 {{ row.ownedTeamCount }} 个团队、{{ row.ownedProjectCount }} 个项目，删除前需转交
              </div>
              <div v-if="row.ownedTeams?.length" class="owned-teams">
                <router-link v-for="team in row.ownedTeams" :key="team.id" :to="`/teams/${team.id}`">
                  转交群主 · {{ team.name }}
                </router-link>
              </div>
            </div>
            <time class="row-sub"><span>创建于 </span>{{ formatTime(row.createdAt) }}</time>
            <div class="row-actions">
            <template v-if="row.manageable">
              <el-button
                v-if="row.status === 'ACTIVE'"
                size="small"
                :loading="busyId === row.id"
                @click="onDisable(row)"
              >停用</el-button>
              <el-button
                v-else
                size="small"
                type="primary"
                :loading="busyId === row.id"
                @click="onEnable(row)"
              >恢复</el-button>

              <el-button
                size="small"
                type="warning"
                plain
                :disabled="row.openIssueCount === 0"
                :title="
                  row.openIssueCount === 0
                    ? '他名下没有未完成的工作项，不需要交接'
                    : '把他名下的活转给别人'
                "
                @click="openHandover(row)"
              >交接</el-button>

              <el-tooltip
                :disabled="canDelete(row)"
                content="他还是团队群主或项目负责人，先在团队/项目里转交再删"
                placement="top"
              >
                <span>
                  <el-button
                    size="small"
                    type="danger"
                    text
                    :disabled="!canDelete(row)"
                    :loading="busyId === row.id"
                    @click="onDelete(row)"
                  >删除</el-button>
                </span>
              </el-tooltip>
            </template>
            <span v-else class="row-sub">不在你管理的团队里</span>
            </div>
          </div>
          </template>
        </el-table-column>
        <template #empty>
          <EmptyGuide v-if="!loading && !loadFailed" icon="nav-team" title="没有匹配的账号" reason="试试其他关键词，或重置筛选条件。" />
        </template>
      </el-table>

      <el-pagination v-if="total > 0"
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        :page-sizes="[20, 50, 100]"
        layout="total, sizes, prev, pager, next"
        style="margin-top: 16px; justify-content: flex-end"
        :pager-count="5"
        @change="load"
      />
    </section>

    <!-- 离职交接（v2.22.39）：停用/删除只是关掉登录门，他名下的活得有人接 -->
    <el-dialog v-model="showHandover" title="交接工作" width="min(520px, 94vw)">
      <div v-if="handoverTarget" class="handover">
        <p class="handover__lead">
          把「<b>{{ handoverTarget.username }}</b>」名下
          <b>{{ handoverTarget.openIssueCount }}</b> 个未完成工作项交给：
        </p>
        <el-select
          v-model="handoverToId"
          filterable remote clearable
          :remote-method="findCandidates" :loading="finding"
          :disabled="handoverBusy"
          placeholder="按用户名或邮箱查找可登录的接手人"
          style="width: 100%"
        >
          <el-option
            v-for="u in handoverCandidates"
            :key="u.id"
            :label="`${u.username}（${u.email}）`"
            :value="u.id"
          />
        </el-select>
        <div v-if="candidateFailed" role="alert">
          接手人加载失败 <el-button link type="primary" @click="findCandidates(lastQuery)">重试</el-button>
        </div>
        <el-checkbox :disabled="handoverBusy" v-model="handoverMembers" class="handover__check">
          连同他的项目成员 / 团队身份一起交给接手人
        </el-checkbox>
        <p class="handover__tip">
          接手人如果还不在那些项目里，系统会自动把他加进项目成员并通知他 ——
          否则他连这些工作项都看不到。群主 / 项目负责人<strong>不会</strong>跟着交接，那两件请走「转交」。
        </p>
      </div>
      <template #footer>
        <el-button @click="showHandover = false">取消</el-button>
        <el-button type="primary" :disabled="!handoverToId || finding || candidateFailed" :loading="handoverBusy" @click="confirmHandover">
          确认交接
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import EmptyGuide from '@/components/common/EmptyGuide.vue'
import {
  listUsers,
  disableUser,
  enableUser,
  deleteUser,
  handoverUser,
  type AdminUserVO,
} from '@/api/user-admin'

const loading = ref(false)
const users = ref<AdminUserVO[]>([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const keyword = ref('')
const states = [{ label: '全部', value: '' }, { label: '正常', value: 'ACTIVE' }, { label: '已停用', value: 'DISABLED' }]
const status = ref('')
const busyId = ref<number | null>(null)

function formatTime(s?: string) {
  if (!s) return '-'
  return s.replace('T', ' ').substring(0, 19)
}

/** 群主 / 项目负责人不能删：按钮直接禁掉，并写明为什么（不让用户点了才知道） */
function canDelete(row: AdminUserVO) {
  return !row.ownedTeamCount && !row.ownedProjectCount
}

let listRequest = 0
const loadFailed = ref(false)
async function load() {
  const requestId = ++listRequest
  loadFailed.value = false
  loading.value = true
  try {
    const res = await listUsers({
      keyword: keyword.value.trim() || undefined,
      status: status.value || undefined,
      page: page.value,
      size: size.value,
    })
    if (requestId !== listRequest) return
    users.value = res.data.records || []
    total.value = res.data.total || 0
  } catch {
    // 请求层已报告原因，不能把请求失败当作空结果。
    if (requestId !== listRequest) return
    loadFailed.value = true
    users.value = []
    total.value = 0
  } finally {
    if (requestId === listRequest) loading.value = false
  }
}

function onSearch() {
  page.value = 1
  load()
}

function resetFilters() {
  keyword.value = ''
  status.value = ''
  page.value = 1
  load()
}

async function onDisable(row: AdminUserVO) {
  let reason = ''
  try {
    const { value } = await ElMessageBox.prompt(
      `停用「${row.username}」后，他下一次请求就进不来（手上的 token 立刻失效）。原因会原样显示给他，也会写进审计。`,
      '停用账号',
      { confirmButtonText: '停用', cancelButtonText: '取消', inputPlaceholder: '原因（可留空）' }
    )
    reason = value || ''
  } catch {
    return
  }
  busyId.value = row.id
  try {
    const res = await disableUser(row.id, reason || undefined)
    ElMessage.success((res as any).message || '已停用')
    await load()
  } finally {
    busyId.value = null
  }
}

async function onEnable(row: AdminUserVO) {
  busyId.value = row.id
  try {
    const res = await enableUser(row.id)
    ElMessage.success((res as any).message || '已恢复')
    await load()
  } finally {
    busyId.value = null
  }
}

/**
 * 删除是两步：先按"不强制"问一次，后端若因为"手上还有活"拒绝（409），
 * 就用它**自己返回的数量**再问一次要不要强制 —— 数字必须来自后端，前端猜一个会骗人。
 */
async function onDelete(row: AdminUserVO) {
  const extra = row.openIssueCount > 0
    ? `\n他手上还有 ${row.openIssueCount} 个未完成工作项，删除后会变成「未指派」。`
    : ''
  try {
    await ElMessageBox.confirm(
      `确定删除账号「${row.username}」吗？这一步不可恢复：他的团队成员/项目成员关系、角色授权、通知都会被清掉，账号也从所有列表里消失。${extra}`,
      '删除账号',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  busyId.value = row.id
  try {
    let res
    try {
      res = await deleteUser(row.id, false)
    } catch (e: any) {
      // 409「手上还有 N 个未完成的工作项」：把后端那句话原样拿来问第二次，不自己编数字
      const msg: string = e?.response?.data?.message || ''
      if (!msg.includes('未完成的工作项')) throw e
      try {
        await ElMessageBox.confirm(msg, '确认强制删除', {
          confirmButtonText: '强制删除',
          cancelButtonText: '取消',
          type: 'warning',
        })
      } catch (reason) {
        if (reason === 'cancel' || reason === 'close') return
        throw reason
      }
      res = await deleteUser(row.id, true)
    }
    const kept = res?.data?.keptHistory?.length
      ? `（他的${res.data.keptHistory.join('、')}作为历史保留）`
      : ''
    ElMessage.success(((res as any)?.message || '已删除') + kept)
    await load()
  } finally {
    busyId.value = null
  }
}

// ── 离职交接（v2.22.39） ──────────────────────────────────────────
const showHandover = ref(false)
const handoverTarget = ref<AdminUserVO | null>(null)
const handoverToId = ref<number | null>(null)
const handoverMembers = ref(false)
const handoverBusy = ref(false)
const handoverCandidates = ref<AdminUserVO[]>([])

async function openHandover(row: AdminUserVO) {
  handoverTarget.value = row
  handoverToId.value = null
  handoverMembers.value = false
  showHandover.value = true
  handoverCandidates.value = []
  await findCandidates('')
}

const finding = ref(false)
const candidateFailed = ref(false)
let candidateRequest = 0
let lastQuery = ''
async function findCandidates(query: string) {
  const requestId = ++candidateRequest
  lastQuery = query
  finding.value = true
  candidateFailed.value = false
  try {
    const res = await listUsers({ status: 'ACTIVE', keyword: query.trim() || undefined, page: 1, size: 100 })
    if (requestId !== candidateRequest) return
    handoverCandidates.value = (res.data.records || []).filter(
      (u: AdminUserVO) => u.id !== handoverTarget.value?.id && u.status === 'ACTIVE'
    )
  } catch {
    if (requestId !== candidateRequest) return
    candidateFailed.value = true
    handoverCandidates.value = []
  } finally {
    if (requestId === candidateRequest) finding.value = false
  }
}

async function confirmHandover() {
  const target = handoverTarget.value
  if (!target) return
  if (!handoverToId.value) {
    ElMessage.warning('先选一个接手人')
    return
  }
  const to = handoverCandidates.value.find((u) => u.id === handoverToId.value)
  if (handoverBusy.value || finding.value) return
  if (!to) {
    ElMessage.warning('请重新选择接手人')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定把「${target.username}」名下 ${target.openIssueCount} 个未完成工作项交给「${to?.username || ''}」吗？交接后会通知双方，并在审计里留一条记录。`,
      '确认交接',
      { confirmButtonText: '交接', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  handoverBusy.value = true
  try {
    const res = await handoverUser(target.id, {
      toUserId: to.id,
      moveIssues: true,
      moveMemberships: handoverMembers.value,
    })
    const r = (res as any).data || {}
    const extra = r.addedProjectCount
      ? `，并把他补进了 ${r.addedProjectCount} 个项目的成员`
      : ''
    ElMessage.success(
      ((res as any).message || '已交接') + extra
    )
    showHandover.value = false
    await load()
  } finally {
    handoverBusy.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.user-manage-page { container-type:inline-size; max-width:1440px; margin:auto; padding-bottom:72px }
.directory-head, .filter-form, .row-actions, .row-main, .identity { display:flex; align-items:center; gap:8px }
.directory-head { justify-content:space-between; margin:8px 0 20px }
.directory-head h1 { font-size:24px; margin:0; color:var(--text-primary) }
.directory-head h1 span { font-size:13px; padding:3px 9px; border-radius:20px; background:var(--el-color-primary-light-9); color:var(--el-color-primary); vertical-align:middle }
.directory-head p { margin:5px 0 0; font-size:13px; color:var(--text-regular) }
.directory { background:var(--bg-card); border:1px solid var(--border-color); border-radius:16px; overflow:hidden }
.filter-form { padding:16px 16px 0; flex-wrap:wrap }
.filter-form :deep(.el-input) { flex:1; min-width:130px; max-width:360px }
.directory :deep(.el-button + .el-button) { margin-left:0 }
.status-filter { margin-left:auto; display:flex; padding:3px; background:var(--bg-subtle); border-radius:10px }
.status-filter button { border:0; padding:6px 14px; cursor:pointer; color:var(--text-regular); background:none; border-radius:8px; font:inherit; font-size:13px }
.status-filter [aria-pressed=true] { background:var(--el-color-primary); color:white }
.policy { padding:10px 18px 14px; font-size:13px; color:var(--text-regular); line-height:1.7 }
.policy summary { cursor:pointer; width:fit-content; color:var(--el-color-primary) }
.member-grid { display:grid; align-items:center; gap:14px; grid-template-columns:minmax(0,1.6fr) minmax(0,1fr) 144px 178px; overflow-wrap:anywhere; font-size:13px; line-height:1.6 }
.directory-labels { padding:10px 16px; background:var(--bg-subtle); font-weight:600; color:var(--text-regular) }
.directory-labels :last-child { text-align:right; padding-right:12px }
.directory :deep(.el-table .cell) { white-space:normal; padding:6px 16px }
.identity { gap:12px }
.monogram { flex:none; display:grid; place-items:center; width:36px; height:36px; border-radius:12px; color:var(--el-color-primary); background:var(--el-color-primary-light-9); font-size:16px; font-weight:700 }
.row-main { flex-wrap:wrap; color:var(--text-primary); font-size:14px }
.state { font-size:12px; white-space:nowrap }
.state::before { content:""; display:inline-block; width:6px; height:6px; background:currentColor; border-radius:50%; margin-right:4px; vertical-align:2px }
.active { color:var(--el-color-primary) }
.row-sub { color:var(--text-regular); font-size:12px }
.owned-teams { display:flex; flex-wrap:wrap; gap:8px; min-width:0 }
.owned-teams a { display:inline-flex; align-items:center; min-height:28px; color:var(--el-color-primary); overflow-wrap:anywhere }
.row-actions { justify-content:flex-end; gap:6px }
time span { display:none }
.directory :deep(.el-pagination) { padding:0 14px 16px; flex-wrap:wrap; gap:6px }
@container (max-width: 900px) {
  .member-grid { grid-template-columns:minmax(0,1.5fr) minmax(0,1fr) 172px; row-gap:2px }
  .directory-labels span:nth-child(3) { display:none }
  .identity,.row-actions { grid-row:1/3 }
  .row-actions { grid-column:3 }
  time { grid-column:2 }
  time span { display:inline }
}
@container (max-width: 635px) {
  .member-grid.directory-labels { display:none }
  .member-grid { display:flex; flex-direction:column; align-items:stretch; gap:6px }
  .row-actions { justify-content:flex-start }
  .relations { display:flex; gap:8px; flex-wrap:wrap }
  .status-filter { width:100% }
  .status-filter button { flex:1; padding-inline:2px }
  .directory-head p { max-width:22ch }
  .filter-form { padding:12px 10px 0; gap:4px }
  .filter-form :deep(.el-button) { padding-inline:9px }
}
.handover__lead { margin: 0 0 12px; font-size: 14px; line-height: 1.7; }
.handover__check { margin-top: 14px; }
.handover__tip {
  margin: 10px 0 0;
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}
.flag-danger { color: var(--el-color-danger); }
</style>
