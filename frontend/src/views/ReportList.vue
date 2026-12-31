<template>
  <div class="report-page">
    <el-tabs v-model="activeTab" class="report-page__tabs">
      <el-tab-pane label="报告列表" name="list">
        <PageHeader title="日报 / 周报" subtitle="日报按当天统计，周报包含所选日期及前六天。提交后正文锁定。">
          <template #action>
            <div class="report-page__actions">
              <el-select v-model="filterType" placeholder="全部类型" aria-label="报告类型" style="width: 120px" @change="fetchReports">
                <el-option label="全部" value="" />
                <el-option label="日报" value="DAILY" />
                <el-option label="周报" value="WEEKLY" />
              </el-select>
              <el-button type="primary" @click="showGenerate = true">
                <el-icon><Plus /></el-icon> 生成报告
              </el-button>
            </div>
          </template>
        </PageHeader>

        <div v-if="listing" class="report-page__loading"><el-skeleton :rows="4" animated /></div>
        <div v-else-if="!failed && reports.length" class="settings-card">
          <el-table :data="reports" :show-header="false" aria-label="项目报告">
            <el-table-column label="报告">
              <template #default="{ row }">
                <div class="report-entry">
                  <div class="report-date">
                    <strong>{{ row.reportDate }}</strong>
                    <span>{{ row.type === 'DAILY' ? '日报' : '周报' }}</span>
                    <el-tag size="small" :type="row.status === 'SUBMITTED' ? 'success' : 'info'">
                      {{ row.status === 'SUBMITTED' ? '已提交' : '草稿' }}
                    </el-tag>
                  </div>
                  <div class="report-excerpt">
                    <b>{{ row.projectName }}</b>
                    <p>{{ summary(row.content) }}</p>
                  </div>
                  <div class="report-entry__actions">
                    <el-button size="small" @click="viewReport(row)">{{ row.status === 'DRAFT' ? '编辑' : '查看' }}</el-button>
                    <el-button v-if="row.status !== 'SUBMITTED'" size="small" type="primary" :disabled="busy" @click="handleSubmit(row.id)">提交</el-button>
                    <el-button size="small" @click="exportToPdf(row)">导出</el-button>
                  </div>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </div>

    <el-empty v-if="!listing && !failed && reports.length === 0" description="暂无报告">
      <template #image>
        <el-icon :size="60" color="#c0c4cc"><Document /></el-icon>
      </template>
      <template #description>
        <p style="color: var(--text-secondary); margin-bottom: 12px">{{ filterType ? "没有符合当前类型的报告" : "还没有生成过报告" }}</p>
        <p style="color: var(--text-secondary); font-size: 12px">点击上方「生成报告」按钮创建日报或周报</p>
      </template>
      <el-button type="primary" @click="showGenerate = true">
        <el-icon><Plus /></el-icon> 立即生成
      </el-button>
    </el-empty>

    <el-alert v-if="failed" type="error" :closable="false">
      报告列表加载失败 <el-button link @click="fetchReports">重新加载</el-button>
    </el-alert>
    <!-- 生成报告 Dialog -->
    <el-dialog v-model="showGenerate" title="生成报告" width="min(400px, 94vw)">
      <el-form label-position="top">
        <el-form-item label="类型">
          <el-select v-model="genType" style="width: 100%">
            <el-option label="日报" value="DAILY" />
            <el-option label="周报" value="WEEKLY" />
          </el-select>
        </el-form-item>
        <el-form-item label="日期">
          <el-date-picker v-model="genDate" type="date" style="width: 100%" value-format="YYYY-MM-DD" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showGenerate = false">取消</el-button>
        <el-button type="primary" :loading="busy" @click="handleGenerate">生成</el-button>
      </template>
    </el-dialog>

    <!-- 查看报告 Dialog -->
    <el-dialog @opened="onReportOpened" v-model="showViewDialog" :title="draft ? '编辑报告草稿' : '报告详情 · 已定稿'"
      width="min(760px, 94vw)" :close-on-click-modal="false" :before-close="confirmClose">
      <div class="report-tools">
        <el-button text type="primary" @click="showEvidence = true">统计依据</el-button>
        <span>{{ viewingReport?.reportDate }} · {{ viewingReport?.type === 'WEEKLY' ? '周报' : '日报' }}</span>
        <el-radio-group v-if="draft" v-model="editing" size="small">
          <el-radio-button :value="true">编辑</el-radio-button>
          <el-radio-button :value="false">预览</el-radio-button>
        </el-radio-group>
      </div>
      <el-input v-if="draft && editing" v-model="viewingContent" type="textarea" :rows="15"
        aria-label="报告正文" :disabled="busy" placeholder="输入报告正文，支持 Markdown" />
      <div v-else ref="preview" class="markdown-body" v-html="renderMarkdown(viewingContent)"></div>
      <template #footer>
        <span v-if="draft && dirty" class="report-dirty">有未保存的修改</span>
        <el-button :disabled="busy" @click="exportPdfFromView">导出 PDF</el-button>
        <el-button v-if="draft" type="primary" :loading="busy"
          :disabled="!dirty || !viewingContent.trim()" @click="handleUpdateContent">保存草稿</el-button>
      </template>
    </el-dialog>
    <ReportEvidenceDrawer v-if="showEvidence && viewingReport" :report="viewingReport" @close="showEvidence = false" />
      </el-tab-pane>

      <!-- 数据看板 Tab -->
      <el-tab-pane label="数据看板" name="stats">
        <PageHeader title="数据看板" subtitle="查看当前任务构成、近七天活动和已完成迭代的交付情况">
          <template #action><el-button :loading="statsLoading" @click="loadStats">刷新数据</el-button></template>
        </PageHeader>
        <el-skeleton v-if="statsLoading" animated :rows="6" />
        <el-alert v-else-if="statsFailed" type="error" :closable="false">
          统计加载失败 <el-button link type="primary" @click="loadStats">重试</el-button>
        </el-alert>
        <div v-else class="stats-grid">
          <section class="stats-card" v-for="group in breakdowns" :key="group.title">
            <h3>{{ group.title }} <span>{{ group.caption }}</span></h3>
            <div v-for="item in group.rows" :key="item.label" class="distribution">
              <span>{{ item.label }}</span>
              <div class="track"><i :style="{ width: (total ? Math.min(100, 100 * item.count / total) : 0) + '%', background:item.color }" /></div>
              <b>{{ item.count }}</b>
            </div>
          </section>
          <!-- 每日活动（始终有数据） -->
          <div class="stats-card stats-card--wide">
            <h3>近 7 天任务活动</h3>
            <div v-if="hasActivity" ref="activityChartRef" class="stats-chart"></div>
            <p v-else class="no-activity">近七天没有新建或更新的任务。</p>
          </div>

          <!-- 原有图表：仅在数据可用时显示 -->
          <div v-if="hasWeeklyData" class="stats-card">
            <h3>近 7 天完成任务（按日去重，仅含有完成记录的任务）</h3>
            <div ref="weeklyChartRef" class="stats-chart"></div>
          </div>
          <div v-if="hasMemberData" class="stats-card">
            <h3>成员任务完成分布</h3>
            <div ref="memberChartRef" class="stats-chart"></div>
          </div>
          <div v-if="hasSprintData" class="stats-card">
            <h3>迭代故事点 · 总量与已完成</h3>
            <div ref="sprintChartRef" class="stats-chart"></div>
          </div>
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { wasReported } from '@/api/request'

import { ref, computed, onMounted, nextTick, onBeforeUnmount } from "vue";
import { usePanelCharts } from "@/composables/usePanelCharts"
import { useRoute, useRouter } from "vue-router";
import { generateReport, getReports, submitReport, updateReport, getProjectStats } from "@/api/report";
import { renderMarkdown } from "@/utils/markdown";
import { ElMessage, ElMessageBox } from "element-plus";
import { Plus, Document, User, TrendCharts, DataAnalysis } from "@element-plus/icons-vue";
import PageHeader from "@/components/common/PageHeader.vue";

import ReportEvidenceDrawer from "@/components/report/ReportEvidenceDrawer.vue"
const showEvidence = ref(false)
const route = useRoute();
const router = useRouter();
const projectId = Number(route.params.id);
const reports = ref<any[]>([]);
const filterType = ref("");
const showGenerate = ref(false);
const genType = ref("DAILY");
const genDate = ref("");
const showViewDialog = ref(false);
const viewingReport = ref<any>(null);
const viewingContent = ref("");

function summary(content: string) {
  return (content || "").replace(/^## (日报|周报)\s+\*\*日期\*\*[^\n]*/, "")
    .replace(/[#*]+/g, "").replace(/\s+/g, " ").trim().slice(0, 90) || "暂无正文"
}

const busy = ref(false)
const listing = ref(false)
const failed = ref(false)
const editing = ref(false)
const preview = ref<HTMLElement>()
const draft = computed(() => viewingReport.value?.status === "DRAFT")
const dirty = computed(() => viewingContent.value !== viewingReport.value?.content)
let requestNo = 0

async function fetchReports() {
  const seq = ++requestNo
  listing.value = true
  failed.value = false
  try {
    const res = await getReports({ projectId, type: filterType.value || undefined })
    if (seq === requestNo) reports.value = res.data || []
  } catch (error) {
    if (seq === requestNo) failed.value = true
  } finally {
    if (seq === requestNo) listing.value = false
  }
}

async function writeReport(action: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  try {
    await action()
  } catch (error) {
    if (!wasReported(error)) ElMessage.error("操作失败，请稍后重试")
  } finally {
    busy.value = false
    await fetchReports()
  }
}

function handleGenerate() {
  return writeReport(async () => {
    const result = await generateReport({ projectId, type: genType.value, reportDate: genDate.value || undefined })
    showGenerate.value = false
    if (filterType.value) filterType.value = genType.value
    viewReport(result.data)
  })
}

function viewReport(report: any) {
  viewingReport.value = report
  viewingContent.value = report.content || ""
  editing.value = draft.value
  showViewDialog.value = true
}

async function confirmClose(done: () => void) {
  if (busy.value) return
  if (draft.value && dirty.value) {
    try {
      await ElMessageBox.confirm("关闭后将丢失本次修改。", "放弃编辑？", { confirmButtonText: "放弃修改", cancelButtonText: "继续编辑" })
    } catch { return }
  }
  exportOnOpen = false
  done()
}

async function handleSubmit(id: number) {
  try {
    await ElMessageBox.confirm("提交后将锁定已保存的正文，仍可查看和导出。", "确认定稿？",
      { confirmButtonText: "提交定稿", cancelButtonText: "取消" })
  } catch { return }
  await writeReport(async () => {
    await submitReport(id)
    ElMessage.success("报告已定稿")
  })
}

function handleUpdateContent() {
  return writeReport(async () => {
    await updateReport({ id: viewingReport.value.id, content: viewingContent.value })
    showViewDialog.value = false
    ElMessage.success("草稿已保存")
  })
}

let exportOnOpen = false
function exportToPdf(report: any) {
  exportOnOpen = true
  viewReport(report)
  editing.value = false
}

async function onReportOpened() {
  if (!exportOnOpen) return
  exportOnOpen = false
  await exportPdfFromView()
}

async function exportPdfFromView() {
  if (!viewingReport.value) return
  editing.value = false
  await nextTick()
  const el = preview.value
  if (!el) { ElMessage.error("无法获取报告内容"); return }
  const reportDate = viewingReport.value.reportDate || "report";
  const filename = `report-${reportDate}.pdf`;
  const opt = {
    margin: [10, 10, 10, 10],
    filename,
    image: { type: "jpeg", quality: 0.98 },
    html2canvas: { scale: 2, useCORS: true },
    jsPDF: { unit: "mm", format: "a4", orientation: "portrait" as const },
  };
  try {
    // 按需加载：html2pdf（含 html2canvas + jsPDF）约 950 kB，只在首次导出 PDF 时才下载
    const { default: html2pdf } = await import("html2pdf.js");
    await (html2pdf() as any).set(opt).from(el).save();
    ElMessage.success("PDF 已导出");
  } catch (e) {
    if (!wasReported(e)) ElMessage.error("导出失败");
  }
}

onMounted(() => {
  void fetchReports()
  if (route.query.draft !== '1') return
  const now = new Date()
  genDate.value = [now.getFullYear(), String(now.getMonth()+1).padStart(2,'0'), String(now.getDate()).padStart(2,'0')].join('-')
  showGenerate.value = true
  const query = { ...route.query }
  delete query.draft
  void router.replace({ query, hash:route.hash })
})

// Stats Tab
const activeTab = ref("list");
const statsLoading = ref(false);
const statsFailed = ref(false)
const total = ref(0)
type Measure = { label: string; count: number; color: string }
const breakdowns = ref<{title:string; caption:string; rows:Measure[]}[]>([])
const activityChartRef = ref<HTMLElement>();
// 原有图表 refs
const weeklyChartRef = ref<HTMLElement>();
const memberChartRef = ref<HTMLElement>();
const sprintChartRef = ref<HTMLElement>();
// 数据看板空状态判断
const hasActivity = ref(false)
const hasWeeklyData = ref(false);
const hasMemberData = ref(false);
const hasSprintData = ref(false);
const { createChart, disposeCharts } = usePanelCharts()
let statsRequest = 0
onBeforeUnmount(() => { statsRequest++ })
async function loadStats() {
  const seq = ++statsRequest
  disposeCharts()
  statsFailed.value = false
  statsLoading.value = true
  try {
    const { data } = await getProjectStats(projectId)
    if (seq !== statsRequest) return
    const summary = data.statusOverview || {}
    total.value = summary.totalCount ?? 0
    const done = summary.doneCount ?? 0
    const colors = ['#5272b7','#008478','#ce633e']
    breakdowns.value = [
      { title:'任务类型', caption:`共 ${total.value} 项`, rows:(data.typeDistribution || []).map((item:any,index:number) => ({
        label:item.label, count:item.count, color:colors[index % colors.length],
      })) },
      { title:'任务状态', caption:total.value ? `完成率 ${Math.round(done * 100 / total.value)}%` : '暂无任务', rows:[
        {label:'待办', count:summary.todoCount ?? 0, color:'#8798a6'},
        {label:'进行中', count:summary.inProgressCount ?? 0, color:'#de8b34'},
        {label:'已完成', count:done, color:'#008478'},
      ] },
    ]
    const weekly = data.weeklyCompleted || []
    const members = data.memberDistribution || []
    const sprints = data.sprintVelocity || []
    hasActivity.value = (data.weeklyActivity || []).some((day:any) => day.created || day.updated)
    hasWeeklyData.value = weekly.some((i: any) => i.count > 0)
    hasMemberData.value = members.length > 0
    hasSprintData.value = sprints.length > 0
    // 先挂载画布，再初始化图表。快速切换页签时只使用最后一次响应。
    statsLoading.value = false
    await nextTick()
    if (seq !== statsRequest || activeTab.value !== 'stats') return
    renderActivityChart(data.weeklyActivity || [])
    if (hasWeeklyData.value) renderWeeklyChart(weekly)
    if (hasMemberData.value) renderMemberChart(members)
    if (hasSprintData.value) renderSprintChart(sprints)
  } catch (error) {
    if (seq !== statsRequest) return
    disposeCharts()
    statsFailed.value = true
    if (!wasReported(error)) ElMessage.error('无法展示统计数据')
  } finally {
    if (seq === statsRequest) statsLoading.value = false
  }
}

function renderWeeklyChart(d: any[]) {
  if (!weeklyChartRef.value) return;
  const c = createChart(weeklyChartRef.value);
  c.setOption({
    tooltip: { trigger: 'axis' },
    grid: { top: 12, right: 16, bottom: 54, left: 36 },
    xAxis: { type: 'category', data: d.map((i: any) => i.date?.slice(-5)), axisLabel: { fontSize: 11 } },
    yAxis: { type: 'value', minInterval: 1, axisLabel: { fontSize: 11 } },
    series: [{
      type: 'line', data: d.map((i: any) => i.count),
      smooth: true, lineStyle: { color: '#4f6ef6', width: 2 },
      areaStyle: { color: 'rgba(79,110,246,0.1)' },
      itemStyle: { color: '#4f6ef6' },
    }],
  });
}

function renderMemberChart(d: any[]) {
  if (!memberChartRef.value || !d.length) return;
  const c = createChart(memberChartRef.value);
  c.setOption({
    tooltip: { trigger: 'item' },
    series: [{
      type: 'pie', radius: ['38%', '60%'],
      data: d.map((i: any) => ({ name: i.username, value: i.count })),
      label: { fontSize: 11, width:60, overflow:'truncate' },
      emphasis: { label: { fontWeight: 'bold' } },
    }],
    color: ['#4f6ef6', '#10b981', '#f59e0b', '#ef4444', '#008478', '#ec4899', '#84cc16', '#06b6d4'],
  });
}

function renderSprintChart(d: any[]) {
  if (!sprintChartRef.value || !d.length) return;
  const c = createChart(sprintChartRef.value);
  c.setOption({
    tooltip: { trigger: 'axis' },
    grid: { top: 12, right: 16, bottom: 54, left: 36 },
    xAxis: { type: 'category', data: d.map((i: any) => i.sprintName), axisLabel: { fontSize: 11, width:80, overflow:'truncate' } },
    yAxis: { type: 'value', minInterval: 1, axisLabel: { fontSize: 11 } },
    series: [
      { name: '总故事点', type: 'bar', data: d.map((i: any) => i.totalPoints), itemStyle: { color: '#cbd5e1', borderRadius: [4,4,0,0] }, barGap: '10%' },
      { name: '已完成', type: 'bar', data: d.map((i: any) => i.completedPoints), itemStyle: { color: '#008478', borderRadius: [4,4,0,0] } },
    ],
    legend: { bottom: 0, itemWidth: 10, itemHeight: 10, textStyle: { fontSize: 11 } },
  });
}

/** 每日活动 — 柱状堆叠图 */
function renderActivityChart(d: any[]) {
  if (!activityChartRef.value) return;
  const c = createChart(activityChartRef.value);
  c.setOption({
    tooltip: { trigger: 'axis' },
    grid: { top: 15, right: 18, bottom: 55, left: 38 },
    xAxis: { type: 'category', data: d.map((i: any) => i.date?.slice(-5)), axisLabel: { fontSize: 11 } },
    yAxis: { type: 'value', minInterval: 1, axisLabel: { fontSize: 11 } },
    series: [
      { name: '新建', type: 'bar', stack: 'activity', data: d.map((i: any) => i.created), itemStyle: { color: '#008478', borderRadius: [3,3,0,0] }, barMaxWidth: 28 },
      { name: '更新', type: 'bar', stack: 'activity', data: d.map((i: any) => i.updated), itemStyle: { color: '#edac61', borderRadius: [0,0,3,3] }, barMaxWidth: 28 },
    ],
    legend: { bottom: 0, itemWidth: 10, itemHeight: 10, textStyle: { fontSize: 11 } },
  });
}

// Watch tab switch to load stats
import { watch } from "vue";
watch(activeTab, (v) => {
  if (v === 'stats') void loadStats()
  else { statsRequest++; disposeCharts() }
});
</script>

<style scoped>
.report-page {
  container-type:inline-size;
  max-width: 1100px;
  margin: 0 auto;
}

.report-page__actions {
  display: flex;
  gap: 8px;
  align-items: center;
}

.report-page__loading {
  text-align: center;
  padding: 40px;
  color: var(--text-secondary);
}

.stats-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.stats-card {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-lg);
  padding: 16px;
  box-shadow: var(--shadow-sm);
  transition: box-shadow var(--transition-normal);
}
.stats-card:hover {
  box-shadow: var(--shadow-md);
}
.stats-card--wide {
  grid-column: 1 / -1; /* 占满整行 */
}
.stats-card:nth-child(3) {
  grid-column: 1 / -1;
}
.stats-card h3 {
  font-size: 14px;
  font-weight: 700;
  margin-bottom: 12px;
  color: var(--text-primary);
}
.stats-card__empty-hint {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 16px;
  text-align: center;
  p {
    margin: 10px 0 4px;
    font-size: 13px;
    color: var(--text-secondary);
  }
}
.stats-card__empty-sub {
  font-size: 12px;
  color: var(--text-secondary);
  opacity: 0.7;
}
.stats-chart {
  width: 100%;
  height: 240px;
}
.stats-card:nth-child(3) .stats-chart {
  height: 280px;
}

.settings-card__body--flush {
  padding: 0;
}
</style>

<style scoped>
.report-entry { display:grid; grid-template-columns:128px minmax(0,1fr) auto; align-items:center; gap:16px; padding:10px 6px; overflow-wrap:anywhere }
.report-date { display:flex; flex-wrap:wrap; gap:6px; align-items:center; font-size:12px }
.report-date strong { width:100%; font-size:15px; font-variant-numeric:tabular-nums; color:var(--text-primary) }
.report-excerpt p { margin:3px 0 0; color:var(--text-regular); line-height:1.6; font-size:13px; white-space:normal }
.report-entry__actions { display:flex; gap:6px; flex-wrap:wrap }
.report-entry__actions .el-button { margin:0 }
.no-activity { color:var(--text-regular); font-size:14px; padding:10px 0 }
.stats-card { min-width:0 }
.stats-card h3 span { float:right; color:var(--el-color-primary); font-size:13px }
.distribution { display:grid; align-items:center; gap:12px; grid-template-columns:46px 1fr 40px; padding:8px 0; font-size:13px }
.distribution b { text-align:right; font-variant-numeric:tabular-nums }
.track,.track i { height:10px; border-radius:4px; background:var(--bg-subtle); display:block }
@container(max-width:640px) {
  .stats-grid,.report-entry { grid-template-columns:minmax(0,1fr) }
  .report-entry { gap:10px }
  .report-date strong { width:auto; margin-right:auto }
  .report-page__actions { flex-wrap:wrap }
}
.report-tools { display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:12px; margin-bottom:16px; color:var(--text-secondary); }
.report-dirty { color:var(--text-secondary); margin-right:12px; font-size:13px; }
.markdown-body { overflow-wrap:anywhere; line-height:1.75; }
</style>
