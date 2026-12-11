<template>
  <div class="user-manage-page">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>账号管理</span>
          <el-button :loading="loading" @click="load">刷新</el-button>
        </div>
      </template>

      <PageHint>
        这里管的是"人还在不在这个系统里"：<b>停用</b>可恢复（请假、临时冻结），他手上那张 token
        下一次请求就进不来；<b>删除</b>不可恢复，会把他名下的工作项改成「未指派」。
        他是团队群主或项目负责人时删不掉 —— 那两个位置必须先转交，不然团队/项目就没人负责了。
      </PageHint>

      <el-form :inline="true" class="filter-form">
        <el-form-item label="搜索">
          <el-input
            v-model="keyword"
            clearable
            placeholder="用户名或邮箱"
            style="width: 200px"
            @keyup.enter="onSearch"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="status" clearable placeholder="全部" style="width: 130px">
            <el-option label="正常" value="ACTIVE" />
            <el-option label="已停用" value="DISABLED" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table :data="users" v-loading="loading" style="margin-top: 12px" stripe>
        <el-table-column label="账号" min-width="220">
          <template #default="{ row }">
            <div class="row-main">
              {{ row.username }}
              <el-tag v-if="row.systemAdmin" size="small" type="danger" class="mini-tag">系统管理员</el-tag>
            </div>
            <div class="row-sub">{{ row.email }}</div>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="200">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small">
              {{ row.status === 'ACTIVE' ? '正常' : '已停用' }}
            </el-tag>
            <div v-if="row.status !== 'ACTIVE'" class="row-sub">
              {{ formatTime(row.disabledAt) }}<span v-if="row.disabledReason"> · {{ row.disabledReason }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="关系" width="200">
          <template #default="{ row }">
            <div class="row-sub">
              {{ row.teamCount }} 个团队 · {{ row.projectCount }} 个项目
            </div>
            <div class="row-sub">
              手上还有 <b>{{ row.openIssueCount }}</b> 个未完成工作项
            </div>
            <div v-if="row.ownedTeamCount || row.ownedProjectCount" class="row-sub flag-danger">
              是 {{ row.ownedTeamCount }} 个团队的群主、{{ row.ownedProjectCount }} 个项目的负责人（删除前要先转交）
            </div>
          </template>
        </el-table-column>

        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>

        <el-table-column label="操作" width="300" fixed="right">
          <template #default="{ row }">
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
                    plain
                    :disabled="!canDelete(row)"
                    :loading="busyId === row.id"
                    @click="onDelete(row)"
                  >删除</el-button>
                </span>
              </el-tooltip>
            </template>
            <span v-else class="row-sub">不在你管理的团队里</span>
          </template>
        </el-table-column>
      </el-table>

      <EmptyGuide
        v-if="!loading && users.length === 0"
        icon="nav-team"
        title="没有匹配的账号"
        reason="换个关键字，或者把状态筛选清空再看一次。"
      />

      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        :page-sizes="[20, 50, 100]"
        layout="total, sizes, prev, pager, next"
        style="margin-top: 16px; justify-content: flex-end"
        @size-change="load"
        @current-change="load"
      />
    </el-card>

    <!-- 离职交接（v2.22.39）：停用/删除只是关掉登录门，他名下的活得有人接 -->
    <el-dialog v-model="showHandover" title="交接工作" width="520px">
      <div v-if="handoverTarget" class="handover">
        <p class="handover__lead">
          把「<b>{{ handoverTarget.username }}</b>」名下
          <b>{{ handoverTarget.openIssueCount }}</b> 个未完成工作项交给：
        </p>
        <el-select
          v-model="handoverToId"
          filterable
          placeholder="选一个接手人（只列出还能登录的账号）"
          style="width: 100%"
        >
          <el-option
            v-for="u in handoverCandidates"
            :key="u.id"
            :label="`${u.username}（${u.email}）`"
            :value="u.id"
          />
        </el-select>
        <el-checkbox v-model="handoverMembers" class="handover__check">
          连同他的项目成员 / 团队身份一起交给接手人
        </el-checkbox>
        <p class="handover__tip">
          接手人如果还不在那些项目里，系统会自动把他加进项目成员并通知他 ——
          否则他连这些工作项都看不到。群主 / 项目负责人<strong>不会</strong>跟着交接，那两件请走「转交」。
        </p>
      </div>
      <template #footer>
        <el-button @click="showHandover = false">取消</el-button>
        <el-button type="primary" :loading="handoverBusy" @click="confirmHandover">
          确认交接
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHint from '@/components/common/PageHint.vue'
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

async function load() {
  loading.value = true
  try {
    const res = await listUsers({
      keyword: keyword.value || undefined,
      status: status.value || undefined,
      page: page.value,
      size: size.value,
    })
    users.value = res.data.records || []
    total.value = res.data.total || 0
  } finally {
    loading.value = false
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
      await ElMessageBox.confirm(`${msg}`, '确认强制删除', {
        confirmButtonText: '强制删除',
        cancelButtonText: '取消',
        type: 'warning',
      })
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
  // 接手人候选：只列还能登录的账号（后端默认就排除已停用），并去掉他自己
  try {
    const res = await listUsers({ status: 'ACTIVE', page: 1, size: 100 })
    handoverCandidates.value = (res.data.records || []).filter(
      (u: AdminUserVO) => u.id !== row.id
    )
  } catch {
    handoverCandidates.value = []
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
      toUserId: handoverToId.value,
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
.user-manage-page { padding: 16px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.filter-form :deep(.el-form-item) { margin-bottom: 8px; }
.row-main { display: flex; align-items: center; gap: 6px; color: var(--el-text-color-primary); }
.row-sub { font-size: 12px; color: var(--el-text-color-secondary); line-height: 1.6; }
.mini-tag { transform: scale(0.9); }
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
