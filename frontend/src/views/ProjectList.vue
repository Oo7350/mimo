<template>
  <div class="project-list">
    <PageHeader subtitle="你参与的所有项目，快速进入看板或报告">
      <template #title>
        <ShinyText
          text="项目列表"
          color="var(--text-primary)"
          shine-color="#7c3aed"
          :speed="3.2"
        />
      </template>
      <template #action>
        <!-- 空库/想演示时的入口：管理员一键铺一套示例数据（KNOWN-020）；铺过之后这里变成"清除" -->
        <el-button
          v-if="permissionStore.isSuperAdmin && existed"
          :loading="clearing"
          @click="clear(fetchProjects)"
        >清除示例数据</el-button>
        <el-button
          v-else-if="permissionStore.isSuperAdmin"
          :loading="generating"
          @click="generate(fetchProjects)"
        >生成示例数据</el-button>
        <RippleButton :disabled="findingTeam" @click="beginProject">
          <el-icon><Plus /></el-icon> 创建项目
        </RippleButton>
      </template>
    </PageHeader>
    <el-dialog v-model="choosingTeam" title="在哪个团队创建项目？" width="min(420px, 94vw)">
      <el-select v-model="selectedTeam" filterable placeholder="搜索团队名称" @change="openProjectForm">
        <el-option v-for="team in teams" :key="team.id" :value="team.id" :label="team.name">
          {{ team.name }} · {{ team.ownerName }}
        </el-option>
      </el-select>
    </el-dialog>

    <div class="project-tools" v-if="projects.length && !failed">
      <el-input v-model="query" clearable placeholder="搜索项目名、编号或团队" aria-label="搜索项目" prefix-icon="Search" />
      <span aria-live="polite">{{ visibleProjects.length }} 个项目</span>
      <el-radio-group v-model="layout" aria-label="项目布局">
        <el-radio-button value="cards">卡片</el-radio-button>
        <el-radio-button value="rows">列表</el-radio-button>
      </el-radio-group>
    </div>
    <el-skeleton v-if="loading" animated :rows="4" />
    <el-result v-else-if="failed" title="项目列表加载失败">
      <template #extra><el-button @click="fetchProjects">重试</el-button></template>
    </el-result>
    <div v-else-if="visibleProjects.length" class="project-list__grid" :class="layout">
      <div
        v-for="p in visibleProjects"
        :key="p.id"
        class="list-card" tabindex="0" @keydown.enter.self="$router.push(`/projects/${p.id}`)"
        @click="$router.push(`/projects/${p.id}`)"
      >
        <div class="project-stamp">{{ p.key }}</div>
        <div class="list-card__header">
          <div class="list-card__avatar" :style="{ background: avatarGradient(p.name, 'project') }">
            {{ p.name.charAt(0).toUpperCase() }}
          </div>
          <div class="list-card__title">{{ p.name }}</div>
          <el-tag :type="p.template === 'SCRUM' ? 'primary' : 'warning'" size="small" effect="plain">
            {{ p.template === 'SCRUM' ? 'Scrum' : 'Kanban' }}
          </el-tag>
        </div>
        <p class="list-card__desc">
          {{ p.teamName }}
        </p>
        <div class="list-card__actions">
          <el-button size="small" type="primary" plain @click.stop="$router.push(`/projects/${p.id}/board?create=1`)">
            新建任务
          </el-button>
          <el-button size="small" @click.stop="$router.push(`/projects/${p.id}/board`)">
            <el-icon><Grid /></el-icon> 看板
          </el-button>
          <el-button size="small" @click.stop="$router.push(`/projects/${p.id}/sprints`)">
            <el-icon><DataAnalysis /></el-icon> Sprint
          </el-button>
          <el-button size="small" @click.stop="$router.push(`/projects/${p.id}/reports`)">
            <el-icon><Document /></el-icon> 报告
          </el-button>
          <el-button
            type="danger"
            size="small"
            text
            :icon="Delete"
            @click.stop="handleDelete(p)"
          >删除</el-button>
        </div>
      </div>
    </div>

    <el-empty v-else-if="projects.length" description="没有匹配的项目">
      <el-button @click="query = ''">清除搜索</el-button>
    </el-empty>
    <el-empty v-else description="暂无参与的项目">
      <el-button type="primary" @click="beginProject" :loading="findingTeam">创建项目</el-button>
    </el-empty>
  </div>
</template>

<script setup lang="ts">
import { wasReported } from '@/api/request'

import { computed, ref, onMounted } from "vue"
import { getMyProjects, deleteProject } from "@/api/project"
import { createApproval } from "@/api/approval"
import { avatarGradient } from "@/utils/color"
import { ElMessage, ElMessageBox } from "element-plus"
import PageHeader from "@/components/common/PageHeader.vue"
import ShinyText from "@/components/common/ShinyText.vue"
import RippleButton from "@/components/common/RippleButton.vue"
import { Delete, Grid, DataAnalysis, Document } from "@element-plus/icons-vue"
import { useUserStore } from "@/store/user"
import { usePermissionStore } from "@/store/permission"
import { useDemoData } from "@/composables/useDemoData"

import { useRouter } from "vue-router"
import { getMyTeams } from "@/api/team"
import type { TeamVO } from "@/types"

const router = useRouter()
const teams = ref<TeamVO[]>([])
const selectedTeam = ref<number>()
const findingTeam = ref(false)
const choosingTeam = ref(false)

function openProjectForm(id: number) {
  return router.push({ path: `/teams/${id}`, query: { action: 'project' } })
}

async function beginProject() {
  if (findingTeam.value) return
  findingTeam.value = true
  try {
    teams.value = (await getMyTeams()).data || []
    if (!teams.value.length) await router.push('/teams?action=project')
    else if (teams.value.length === 1) await openProjectForm(teams.value[0].id)
    else {
      selectedTeam.value = undefined
      choosingTeam.value = true
    }
  } catch (error) {
    if (!wasReported(error)) ElMessage.error('无法读取团队，请重试')
  } finally {
    findingTeam.value = false
  }
}

const permissionStore = usePermissionStore()
const { generating, clearing, existed, refreshStatus, generate, clear } = useDemoData()

const userStore = useUserStore()
const projects = ref<any[]>([])
const query = ref('')
const layout = ref('cards')
const visibleProjects = computed(() => {
  const term = query.value.trim().toLowerCase()
  return projects.value.filter(p => [p.name, p.key, p.teamName].some(value =>
    String(value ?? '').toLowerCase().includes(term)))
})

// 当前用户是否为系统管理员
const isAdmin = () => userStore.userInfo?.role === 'ROLE_ADMIN'

const loading = ref(false)
const failed = ref(false)
async function fetchProjects() {
  if (loading.value) return
  loading.value = true
  failed.value = false
  try {
    const res = await getMyProjects()
    projects.value = res.data || []
  } catch (error) {
    failed.value = true
    if (!wasReported(error)) throw error
  } finally {
    loading.value = false
  }
}

async function handleDelete(p: any) {
  try {
    await ElMessageBox.confirm(
      `确定删除项目「${p.name}」？它名下的工作项和迭代会一起进「回收站」，在那里可以整份恢复。`,
      '确认删除',
      {
        confirmButtonText: '确定删除',
        cancelButtonText: '取消',
        type: 'warning',
      }
    )

    // 非管理员需要走审批流程
    if (!isAdmin()) {
      try {
        await createApproval({
          teamId: p.teamId || 0,
          projectId: p.id,
          targetType: 'PROJECT_DELETE',
          title: `删除项目: ${p.name}`,
          description: `用户 ${userStore.username} 申请删除项目`,
          dataJson: JSON.stringify({ projectId: p.id }),
        })
        ElMessage.success('审批请求已提交，等待管理员审核')
      } catch (e) {
        console.error('创建审批请求失败:', e)
        if (!wasReported(e)) ElMessage.error('提交审批请求失败，请稍后重试')
      }
      return
    }

    // 管理员直接删除（后端返回403/500时自动降级为审批）
    try {
      await deleteProject(p.id)
      ElMessage.success('项目已删除')
      await fetchProjects()
    } catch (e: any) {
      const status = e?.response?.status
      if (status === 403 || status >= 500) {
        await createApproval({
          teamId: p.teamId || 0,
          projectId: p.id,
          targetType: 'PROJECT_DELETE',
          title: `删除项目: ${p.name}`,
          description: `用户 ${userStore.username} 申请删除项目`,
          dataJson: JSON.stringify({ projectId: p.id }),
        })
        ElMessage.success('已转为审批请求，等待管理员审核')
        return
      }
      throw e
    }
  } catch (e: any) {
    if (e !== 'cancel' && e !== 'close' && !wasReported(e)) throw e
  }
}

onMounted(() => {
  fetchProjects()
  // 决定页头显示"生成示例数据"还是"清除示例数据"
  if (permissionStore.isSuperAdmin) refreshStatus()
})
</script>

<style scoped lang="scss">
.project-list {
  max-width: 1100px;
  margin: 0 auto;

  &__grid {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(330px, 1fr));
    gap: 20px;
  }

  &__key {
    font-family: var(--font-mono);
    font-weight: 700;
    color: var(--color-primary);
    letter-spacing: -0.3px;
  }
}

.list-card {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--border-radius-lg);
  padding: 24px;
  cursor: pointer;
  transition: border-color 0.15s;
  position: relative;
  overflow: hidden;

  // Top accent line
  &::before {
    content: '';
    position: absolute;
    top: 0; left: 0; right: 0;
    height: 3px;
    opacity: 0;
    transition: opacity 0.25s ease;
  }

  &:hover {
    border-color: rgba(0,0,0,0.12);

    &::before { opacity: 1; }
  }

  &__header {
    display: flex;
    align-items: center;
    gap: 14px;
    margin-bottom: 12px;
  }

  &__avatar {
    width: 48px;
    height: 48px;
    border-radius: 14px;
    display: flex;
    align-items: center;
    justify-content: center;
    font-weight: 800;
    font-size: 20px;
    flex-shrink: 0;
    background: #3370ff;
    color: #fff;
  }

  &__title {
    font-size: 17px;
    font-weight: 750;
    color: var(--text-primary);
    letter-spacing: -0.3px;
    flex: 1;
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__desc {
    font-size: 13px;
    color: var(--text-secondary);
    margin-bottom: 16px;
    line-height: 1.55;
  }

  &__actions {
    display: flex;
    gap: 8px;
    flex-wrap: wrap;

    .el-button {
      margin-left: 0;
      border-radius: 9px;
      font-weight: 600;
      font-size: 12.5px;
      transition: opacity 0.15s;

      &:hover { opacity: 0.85; }
    }
  }
}
</style>
