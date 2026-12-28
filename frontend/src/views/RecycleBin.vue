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
      <el-alert
        v-if="policy"
        :type="policy.autoPurgeEnabled ? 'warning' : 'success'"
        :closable="false"
        show-icon
        class="policy-alert"
      >
        <template #title>{{ policyText }}</template>
        <div class="policy-body">
          <span v-if="policy.autoPurgeEnabled">
            到期前 {{ policy.noticeDays }} 天会给负责人发一条通知，删之前还能在回收站里恢复。
            已经过期等着的：<b>{{ policy.overdueCount }}</b> 条。
          </span>
          <span v-else>
            数据会一直留在这里，直到有人手动彻底删除 —— 后台定时任务现在不会删任何东西。
            （已经超过 {{ policy.retentionDays }} 天的有 <b>{{ policy.overdueCount }}</b> 条，开关一打开它们就会被清掉。）
          </span>
          <span class="policy-actions">
            <el-button v-if="canManage" size="small" text @click="openPlan">看清理计划</el-button>
            <!-- v2.22.45（BUG-249）：手动彻底删除现在也会写一行台账，所以入口不能只在"自动清理开着"时出现，
                 否则用户手动删掉的东西在台账里永远看不到（而这一页写着"什么时候真删了都在这儿"） -->
            <el-button v-if="canManage" size="small" text @click="openLedger">
              清理台账
            </el-button>
            <el-button v-if="canRunPurge" size="small" type="danger" plain @click="onRunPurge">
              现在清理一次
            </el-button>
          </span>
        </div>
      </el-alert>
      <PageHint>
        <b>彻底删除是不可恢复的</b>，所以它只给系统管理员 / 团队管理员，项目负责人也不行。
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
            <el-button size="small" type="primary" :loading="busyKey === rowKey(row)" :disabled="!!busyKey" @click="onRestore(row)">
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
              :disabled="!!busyKey"
              :loading="busyKey === 'purge:' + rowKey(row)"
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

      <el-dialog v-model="planVisible" title="清理计划：现在跑一次会彻底删掉这些" width="720px" class="plan-dlg">
        <p class="plan-tip">
          下面是按保留期（{{ policy?.retentionDays }} 天）算出来的真实清单。
          它们是"已经超过保留期"的墓碑 —— 一旦清理，评论、附件、版本、快照会一起没。
        </p>
        <el-table :data="plan" size="small" max-height="360">
          <el-table-column label="类型" width="90">
            <template #default="{ row }">{{ typeLabel(row.type) }}</template>
          </el-table-column>
          <el-table-column prop="name" label="名称" min-width="200" />
          <el-table-column label="删除时间" width="170">
            <template #default="{ row }">{{ formatTime(row.deletedAt) }}</template>
          </el-table-column>
          <el-table-column label="已过期" width="110">
            <template #default="{ row }">{{ row.overdueDays }} 天</template>
          </el-table-column>
          <el-table-column label="提醒过" width="90">
            <template #default="{ row }">{{ row.noticed ? '是' : '否' }}</template>
          </el-table-column>
        </el-table>
        <EmptyGuide
          v-if="plan.length === 0"
          title="没有要清理的东西"
          reason="当前没有超过保留期的墓碑 —— 跑一次也什么都不会删。"
        />
        <template #footer>
          <el-button @click="planVisible = false">关掉</el-button>
          <el-button v-if="canRunPurge && plan.length" type="danger" @click="onRunPurge">
            现在清理这 {{ plan.length }} 条
          </el-button>
        </template>
      </el-dialog>

      <el-drawer v-model="ledgerVisible" title="清理台账" size="620px">
        <p class="plan-tip">自动清理不是黑箱：什么时候提醒过、什么时候真删了、删掉多少行，都在这儿。</p>
        <el-table :data="ledger" size="small">
          <el-table-column label="对象" min-width="200">
            <template #default="{ row }">
              <div class="row-main">{{ row.name }}</div>
              <div class="row-sub">{{ typeLabel(row.type) }} · 删除于 {{ formatTime(row.deletedAt) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="提醒" width="170">
            <template #default="{ row }">
              <div>{{ row.noticedAt ? formatTime(row.noticedAt) : '未提醒' }}</div>
              <div class="row-sub">{{ row.noticeReason || '' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="清理" width="200">
            <template #default="{ row }">
              <div v-if="row.purgedAt">
                {{ formatTime(row.purgedAt) }} · {{ row.triggerType === 'AUTO' ? '自动' : '手动' }}
              </div>
              <div v-else class="row-sub">还没清</div>
              <div class="row-sub">
                工作项 {{ row.removedIssues }} · 迭代 {{ row.removedSprints }} · 从属 {{ row.removedRelated }} ·
          文件 {{ row.removedFiles }}
              </div>
            </template>
          </el-table-column>
        </el-table>
        <EmptyGuide v-if="ledger.length === 0" title="台账是空的" reason="还没有提醒或清理记录。" />
      </el-drawer>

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
import { wasReported } from '@/api/request'

import { h, computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHint from '@/components/common/PageHint.vue'
import EmptyGuide from '@/components/common/EmptyGuide.vue'
import { useUserStore } from '@/store/user'
import {
  getPurgeLedger,
  getPurgePlan,
  getPurgePolicy,
  getRecycleCounts,
  listRecycleBin,
  purgeFromRecycleBin,
  restoreFromRecycleBin,
  getRestoreOptions,
  runPurge,
  type PurgeLedgerRow,
  type PurgePlanItem,
  type PurgePolicy,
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

// ── 保留期策略（v2.22.42）：界面按后端**实际配置**说话，不自己编 ──
const policy = ref<PurgePolicy | null>(null)
const plan = ref<PurgePlanItem[]>([])
const planVisible = ref(false)
const ledgerVisible = ref(false)
const ledger = ref<PurgeLedgerRow[]>([])
const purgeRunning = ref(false)

/** 管得着"要不要清"这件事的人：系统管理员或团队管理员 */
const canManage = computed(() => userStore.isManager)
/** "现在清理一次"只给系统管理员（后端也这么判，这里只是别给点不动的按钮） */
const canRunPurge = computed(() => userStore.adminScope === 'SYSTEM')

/**
 * 提示条文案来自后端配置：
 * 关着的时候必须写"不会删任何东西" —— 一边关着一边显示"到期自动清理"就是界面在撒谎。
 */
const policyText = computed(() => {
  if (!policy.value) return '正在读取保留期策略…'
  if (policy.value.autoPurgeEnabled) {
    const next = policy.value.nextRunAt ? ` · 下次 ${formatTime(policy.value.nextRunAt)}` : ' · 未排期'
    return `保留期 ${policy.value.retentionDays} 天 · 到期会自动彻底删除${next}`
  }
  return `保留期 ${policy.value.retentionDays} 天 · 自动清理未开启，数据不会自己消失`
})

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
  // 策略单独取：普通成员没有权限看（403），那就干脆不显示提示条 —— 不猜、也不编默认值
  if (canManage.value) {
    try {
      const p = await getPurgePolicy()
      policy.value = p.data
    } catch {
      policy.value = null
    }
  }
}

function typeLabel(t: RecycleType) {
  if (t === 'PROJECT') return '项目'
  if (t === 'SPRINT') return '迭代'
  return '工作项'
}

async function openPlan() {
  try {
    const res = await getPurgePlan()
    plan.value = res.data || []
    planVisible.value = true
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '读取清理计划失败')
  }
}

async function openLedger() {
  try {
    const res = await getPurgeLedger()
    ledger.value = res.data.records || []
    ledgerVisible.value = true
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '读取台账失败')
  }
}

/**
 * 现在清理一次：先 dry-run 问后端"会删什么"，再把**后端给的原话**拿给用户确认。
 * 真删的那一次带 dryRun=false，返回值里有逐项计数，界面照抄，不自己算。
 */
async function onRunPurge() {
  let preview
  try {
    const res = await runPurge(true)
    preview = res.data
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '预览失败')
    return
  }
  if (!preview.planned) {
    ElMessage.success('没有超过保留期的记录，这次不会删任何东西')
    return
  }
  try {
    await ElMessageBox.confirm(
      `现在会彻底删除 ${preview.planned} 条（${preview.items
        .slice(0, 5)
        .map((i) => i.name)
        .join('、')}${preview.planned > 5 ? ' 等' : ''}）。\n` +
        '这一步不可恢复：评论、附件、版本、快照会一起被物理删除。',
      '确认彻底删除',
      { confirmButtonText: '彻底删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  purgeRunning.value = true
  try {
    const res = await runPurge(false)
    ElMessage.success(res.data.summary || '已清理')
    planVisible.value = false
    await load()
    if (ledgerVisible.value) await openLedger()
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '清理失败')
  } finally {
    purgeRunning.value = false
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
  if (busyKey.value) return
  busyKey.value = rowKey(row)
  try {
    const options = row.type === 'ISSUE' ? (await getRestoreOptions(row.id)).data : undefined
    if (options?.missingColumn && !options.columns.length) {
      await ElMessageBox.alert('没有与卡片完成状态匹配的列。请先在项目看板创建对应的列，再来恢复。', '无法恢复到看板')
      return
    }
    const column = ref<number>()
    const needsColumn = ref(false)
    const backlog = !!options?.missingSprint
    await ElMessageBox.confirm(() => h('div', [
      h('p', `恢复「${row.name}」？`),
      row.type === 'PROJECT' && h('p', '随项目删除的工作项和迭代也将一并恢复。'),
      options?.missingColumn && h('label', [
        '原列已删除，请选择新的看板列',
        h('select', {
          style: 'width:100%;margin:10px 0;padding:9px;border:1px solid var(--el-border-color);border-radius:8px;color:inherit;background:var(--el-bg-color)',
          value: column.value ?? '',
          onChange: (e: Event) => { column.value = Number((e.target as HTMLSelectElement).value) },
          'aria-invalid': needsColumn.value && !column.value,
        }, [h('option', { value: '', disabled: true }, '请选择列'),
          ...options.columns.map(c => h('option', { value: c.id }, c.name))]),
        needsColumn.value && !column.value && h('span', { role: 'alert', style: 'color:var(--el-color-danger)' }, '请选择新的看板列'),
      ]),
      backlog && h('p', '原迭代不可用。若要保留排期，请取消并先恢复原迭代。'),
    ]), '从回收站恢复', {
      confirmButtonText: backlog ? '恢复并退回 Backlog' : '恢复',
      cancelButtonText: '取消',
      beforeClose(action, _instance, done) {
        if (action === 'confirm' && options?.missingColumn && !column.value) {
          needsColumn.value = true
          return
        }
        done()
      },
    })
    const res = await restoreFromRecycleBin(row.type, row.id, { targetColumnId: column.value, moveToBacklog: backlog })
    // 数字来自后端：删项目时带走多少，就还原回来多少
    const parts = [`已恢复「${res.data.name}」`]
    if (res.data.restoredIssues) parts.push(`工作项 ${res.data.restoredIssues} 个`)
    if (res.data.restoredSprints) parts.push(`迭代 ${res.data.restoredSprints} 个`)
    // v2.22.45：删卡不再把评论/附件/版本/变更申请/验收记录物理删掉，所以恢复时要说清
    // "连同 N 条记录一起回来" —— 只报一句"恢复成功"会让人以为讨论和附件早就没了
    if (res.data.restoredRelated) parts.push(`连同从属记录 ${res.data.restoredRelated} 条一起回来`)
    ElMessage.success(parts.join('，'))
    await load()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close' && !wasReported(error)) ElMessage.error('恢复失败，请刷新后重试')
  } finally {
    busyKey.value = ''
  }
}

async function onPurge(row: RecycleItem) {
  try {
    await ElMessageBox.confirm(
      `彻底删除「${row.name}」？\n这一步不可恢复：它的从属数据（评论、附件、版本、快照等）会一起被物理删除，` +
        '附件文件也会从磁盘上删掉，数据库和磁盘上都不会再有这条记录。',
      '彻底删除',
      { confirmButtonText: '彻底删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  busyKey.value = 'purge:' + rowKey(row)
  try {
    const res = await purgeFromRecycleBin(row.type, row.id)
    const d = res.data
    const parts: string[] = [`已彻底删除「${d.name}」`]
    if (d.removedIssues) parts.push(`工作项 ${d.removedIssues} 个`)
    if (d.removedSprints) parts.push(`迭代 ${d.removedSprints} 个`)
    if (d.removedColumns) parts.push(`看板列 ${d.removedColumns} 个`)
    if (d.removedMembers) parts.push(`成员 ${d.removedMembers} 条`)
    if (d.removedRelated) parts.push(`从属记录 ${d.removedRelated} 条`)
    // v2.22.45（BUG-246）：以前这里只删行不删文件 —— 数字里必须能看到磁盘上到底清没清
    if (d.removedFiles) parts.push(`磁盘文件 ${d.removedFiles} 个`)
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
.policy-alert {
  margin-top: 8px;
}
.policy-body {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  font-size: 12px;
  line-height: 1.7;
}
.policy-actions {
  margin-left: auto;
  display: inline-flex;
  gap: 4px;
}
.plan-tip {
  margin: 0 0 10px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.7;
}
</style>
