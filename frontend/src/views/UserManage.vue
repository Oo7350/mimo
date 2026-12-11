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

        <el-table-column label="操作" width="220" fixed="right">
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

onMounted(load)
</script>

<style scoped>
.user-manage-page { padding: 16px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.filter-form :deep(.el-form-item) { margin-bottom: 8px; }
.row-main { display: flex; align-items: center; gap: 6px; color: var(--el-text-color-primary); }
.row-sub { font-size: 12px; color: var(--el-text-color-secondary); line-height: 1.6; }
.mini-tag { transform: scale(0.9); }
.flag-danger { color: var(--el-color-danger); }
</style>
