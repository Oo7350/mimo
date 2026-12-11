<template>
  <div class="recycle-page">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>回收站</span>
          <el-button :loading="loading" @click="load">刷新</el-button>
        </div>
      </template>

      <PageHint>
        删掉的项目、迭代、工作项会先落到这里 —— <b>删除是可以撤销的</b>。恢复一个项目时，
        那次删除一起带走的工作项和迭代会一并还原（按"同一次删除"认，不会把更早单独删掉的卡也翻出来）。
      </PageHint>
      <PageHint>
        两件要说清的事：① <b>保留期只是提示，到期不会自动清理</b> —— 数据一直在这儿，直到有人彻底删除；
        ② <b>彻底删除是不可恢复的</b>，所以它只给系统管理员 / 团队管理员，项目负责人也不行。
      </PageHint>

      <el-tabs v-model="type" @tab-change="onTabChange">
        <el-tab-pane name="PROJECT">
          <template #label>
            项目<span class="tab-count">{{ counts.projects }}</span>
          </template>
        </el-tab-pane>
        <el-tab-pane name="SPRINT">
          <template #label>
            迭代<span class="tab-count">{{ counts.sprints }}</span>
          </template>
        </el-tab-pane>
        <el-tab-pane name="ISSUE">
          <template #label>
            工作项<span class="tab-count">{{ counts.issues }}</span>
          </template>
        </el-tab-pane>
      </el-tabs>

      <el-form :inline="true" class="filter-form">
        <el-form-item label="搜索">
          <el-input
            v-model="keyword"
            clearable
            :placeholder="searchPlaceholder"
            style="width: 220px"
            @keyup.enter="onSearch"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table :data="rows" v-loading="loading" style="margin-top: 12px" stripe>
        <el-table-column label="名称" min-width="260">
          <template #default="{ row }">
            <div class="row-main">{{ row.name }}</div>
            <div class="row-sub">{{ row.subtitle || '—' }}</div>
          </template>
        </el-table-column>

        <el-table-column label="团队" width="150">
          <template #default="{ row }">{{ row.teamName || '—' }}</template>
        </el-table-column>

        <el-table-column label="删除" width="230">
          <template #default="{ row }">
            <div class="row-main">{{ row.deletedByName || '未知' }}</div>
            <div class="row-sub">{{ formatTime(row.deletedAt) }}</div>
          </template>
        </el-table-column>

        <el-table-column label="保留期" width="150">
          <template #default="{ row }">
            <el-tag :type="row.daysLeft <= 7 ? 'warning' : 'info'" size="small">
              还剩 {{ row.daysLeft }} 天
            </el-tag>
            <div class="row-sub">共 {{ row.retentionDays }} 天 · 不自动清理</div>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="primary" :loading="busyKey === rowKey(row)" @click="onRestore(row)">
              恢复
            </el-button>
            <el-tooltip
              v-if="!canPurge"
              content="彻底删除是不可恢复的操作，只给系统管理员或团队管理员"
              placement="top"
            >
              <span class="btn-disabled-wrap">
                <el-button size="small" type="danger" disabled>彻底删除</el-button>
              </span>
            </el-tooltip>
            <el-button
              v-else
              size="small"
              type="danger"
              :loading="busyKey === rowKey(row)"
              @click="onPurge(row)"
            >
              彻底删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <EmptyGuide
        v-if="!loading && rows.length === 0"
        title="回收站是空的"
        :reason="emptyDescription"
      />

      <el-pagination
        v-if="total > size"
        class="pager"
        :current-page="page"
        :page-size="size"
        :total="total"
        layout="prev, pager, next, total"
        @current-change="onPage"
      />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHint from '@/components/common/PageHint.vue'
import EmptyGuide from '@/components/common/EmptyGuide.vue'
import { useUserStore } from '@/store/user'
import {
  getRecycleCounts,
  listRecycleBin,
  purgeFromRecycleBin,
  restoreFromRecycleBin,
  type RecycleCounts,
  type RecycleItem,
  type RecycleType,
} from '@/api/recycle-bin'

const userStore = useUserStore()

const loading = ref(false)
const rows = ref<RecycleItem[]>([])
const type = ref<RecycleType>('PROJECT')
const keyword = ref('')
const page = ref(1)
const size = ref(20)
const total = ref(0)
const busyKey = ref('')
const counts = ref<RecycleCounts>({ projects: 0, sprints: 0, issues: 0 })

/** 彻底删除只给管理员 / 团队管理员 —— 与后端同口径（后端还会再判一次，这里只是别给点不动的按钮） */
const canPurge = computed(() => userStore.isManager)

const searchPlaceholder = computed(() => {
  if (type.value === 'PROJECT') return '项目名或 key'
  if (type.value === 'SPRINT') return '迭代名'
  return '标题或编号'
})

const emptyDescription = computed(() => {
  if (keyword.value) return `没有匹配「${keyword.value}」的记录。换个词，或清掉筛选再看看。`
  if (type.value === 'PROJECT') return '这里一个项目都没有 —— 删掉的项目会出现在这一页，可以恢复。'
  if (type.value === 'SPRINT') return '没有删掉的迭代。迭代现在删掉也留着，恢复回来还是原来那个（含燃尽快照）。'
  return '没有删掉的工作项。删一张卡会先落到这里，随时能恢复。'
})

function rowKey(row: RecycleItem) {
  return `${row.type}-${row.id}`
}

function formatTime(s?: string | null) {
  if (!s) return '时间未知'
  return s.replace('T', ' ').substring(0, 19)
}

async function load() {
  loading.value = true
  try {
    const [res, c] = await Promise.all([
      listRecycleBin({
        type: type.value,
        keyword: keyword.value || undefined,
        page: page.value,
        size: size.value,
      }),
      getRecycleCounts(),
    ])
    rows.value = res.data.records || []
    total.value = res.data.total || 0
    counts.value = c.data
  } finally {
    loading.value = false
  }
}

function onTabChange() {
  page.value = 1
  keyword.value = ''
  load()
}

function onSearch() {
  page.value = 1
  load()
}

function resetFilters() {
  keyword.value = ''
  page.value = 1
  load()
}

function onPage(p: number) {
  page.value = p
  load()
}

async function onRestore(row: RecycleItem) {
  const extra =
    row.type === 'PROJECT'
      ? '\n这次删除一起带走的工作项和迭代会一并还原回来。'
      : ''
  try {
    await ElMessageBox.confirm(
      `把「${row.name}」恢复到原来的位置？${extra}`,
      '从回收站恢复',
      { confirmButtonText: '恢复', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  busyKey.value = rowKey(row)
  try {
    const res = await restoreFromRecycleBin(row.type, row.id)
    // 数字来自后端：删项目时带走多少，就还原回来多少
    const parts = [`已恢复「${res.data.name}」`]
    if (res.data.restoredIssues) parts.push(`工作项 ${res.data.restoredIssues} 个`)
    if (res.data.restoredSprints) parts.push(`迭代 ${res.data.restoredSprints} 个`)
    ElMessage.success(parts.join('，'))
    await load()
  } finally {
    busyKey.value = ''
  }
}

async function onPurge(row: RecycleItem) {
  try {
    await ElMessageBox.confirm(
      `彻底删除「${row.name}」？\n这一步不可恢复：它的从属数据（评论、附件、版本、快照等）会一起被物理删除，` +
        '数据库里不会再有这条记录。',
      '彻底删除',
      { confirmButtonText: '彻底删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  busyKey.value = rowKey(row)
  try {
    const res = await purgeFromRecycleBin(row.type, row.id)
    const d = res.data
    const parts: string[] = [`已彻底删除「${d.name}」`]
    if (d.removedIssues) parts.push(`工作项 ${d.removedIssues} 个`)
    if (d.removedSprints) parts.push(`迭代 ${d.removedSprints} 个`)
    if (d.removedColumns) parts.push(`看板列 ${d.removedColumns} 个`)
    if (d.removedMembers) parts.push(`成员 ${d.removedMembers} 条`)
    if (d.removedRelated) parts.push(`从属记录 ${d.removedRelated} 条`)
    ElMessage.success(parts.join('，'))
    await load()
  } finally {
    busyKey.value = ''
  }
}

onMounted(load)
</script>

<style scoped>
.recycle-page {
  padding: 4px;
}
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.filter-form {
  margin-top: 8px;
}
.tab-count {
  margin-left: 6px;
  padding: 0 6px;
  border-radius: 8px;
  background: var(--el-fill-color);
  font-size: 12px;
}
.row-main {
  font-weight: 600;
}
.row-sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.btn-disabled-wrap {
  display: inline-block;
  margin-left: 8px;
}
.pager {
  margin-top: 12px;
  display: flex;
  justify-content: flex-end;
}
</style>
