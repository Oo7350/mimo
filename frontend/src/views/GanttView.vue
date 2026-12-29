<template>
  <div class="gantt-page">
    <div class="gantt-page__hero">
      <el-button @click="$router.push(`/projects/${projectId}`)" text class="gantt-page__back">
        <el-icon><ArrowLeft /></el-icon>
      </el-button>
      <div class="gantt-page__hero-info">
        <h2 class="gantt-page__title">甘特图</h2>
        <p class="gantt-page__subtitle">对照计划日期，查看并行任务和前后依赖</p>
      </div>
      <div class="gantt-page__hero-extra">
        <el-radio-group v-model="filterType" size="small">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="STORY">故事</el-radio-button>
          <el-radio-button value="TASK">任务</el-radio-button>
          <el-radio-button value="BUG">缺陷</el-radio-button>
        </el-radio-group>
      </div>
    </div>

    <div v-if="loading" class="gantt-page__loading">
      <SkeletonLoader variant="card" :count="2" />
    </div>

    <el-alert v-else-if="failed" type="error" :closable="false">排期加载失败 <el-button link @click="load">重试</el-button></el-alert>
    <div v-else class="gantt-page__card">
      <p style="margin-bottom:12px">已排期 {{ filtered.length }} 项 · 已完成 {{ filtered.filter(item => ['DONE','CLOSED'].includes(item.status || '')).length }} 项</p>
      <div class="gantt-page__legend">
        <span class="lg-item"><i class="lg-dot" style="background: #4f46e5"></i> 故事</span>
        <span class="lg-item"><i class="lg-dot" style="background: #0ea5e9"></i> 任务</span>
        <span class="lg-item"><i class="lg-dot" style="background: #ef4444"></i> 缺陷</span>
        <span class="lg-item"><i class="lg-dot" style="background: #10b981"></i> 已完成</span>
        <span class="lg-item"><i class="lg-dot" style="background: #cbd5e1"></i> 依赖</span>
        <span class="gantt-page__legend-spacer" />
        <span class="gantt-page__legend-tip">
          深色表示已过去的计划时间，绿色表示已完成。灰箭头指向后续任务。点击任务可查看或调整排期。
        </span>
      </div>
      <GanttChart :data="filtered" @open="id => $router.push('/projects/'+projectId+'/board?issue='+id)" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { wasReported } from '@/api/request'

import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft } from '@element-plus/icons-vue'
import { getGanttByProject, type GanttItem } from '@/api/gantt'
import GanttChart from '@/components/common/GanttChart.vue'
import SkeletonLoader from '@/components/common/SkeletonLoader.vue'

const route = useRoute()
const projectId = Number(route.params.id)

const failed = ref(false)
const loading = ref(true)
const items = ref<GanttItem[]>([])
const filterType = ref<'' | 'STORY' | 'TASK' | 'BUG'>('')

const filtered = computed(() => {
  if (!filterType.value) return items.value
  return items.value.filter(i => i.type === filterType.value)
})

async function load() {
  failed.value = false
  loading.value = true
  try {
    const res = await getGanttByProject(projectId)
    items.value = res.data || []
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '加载失败')
    failed.value = true
    items.value = []
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.gantt-page { padding: 24px 28px; max-width: 1280px; margin: 0 auto; }
.gantt-page__hero { display: flex; align-items: center; gap: 14px; margin-bottom: 18px; }
.gantt-page__back { font-size: 18px; }
.gantt-page__hero-info { flex: 1; }
.gantt-page__title { font-size: 20px; font-weight: 600; margin: 0; color: var(--text-primary); }
.gantt-page__subtitle { font-size: 13px; color: var(--text-muted); margin: 2px 0 0; }
.gantt-page__hero-extra { display: flex; align-items: center; gap: 8px; }
.gantt-page__loading { padding: 8px 0; }
.gantt-page__card {
  background: var(--bg-card);
  border-radius: 12px;
  padding: 18px 20px 22px;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.04);
}
.gantt-page__legend {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 12px;
  color: var(--text-secondary);
  margin-bottom: 8px;
  flex-wrap: wrap;
}
.lg-item { display: flex; align-items: center; gap: 5px; }
.lg-dot { width: 10px; height: 10px; border-radius: 50%; display: inline-block; }
.gantt-page__legend-spacer { flex: 1; }
.gantt-page__legend-tip { color: var(--text-muted); font-size: 12px; }
.gantt-page__hero {flex-wrap:wrap}
@media(max-width:680px){.gantt-page{padding:0}.gantt-page__card{padding:12px}.gantt-page__hero-extra{width:100%}}
</style>
