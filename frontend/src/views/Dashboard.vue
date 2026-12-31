<template>
  <div class="dashboard">

    <div class="dash-hero">
      <div class="dash-hero__text">
        <div class="dispatch-date">{{ new Date().toLocaleDateString('zh-CN', {month:'long',day:'numeric',weekday:'long'}) }}</div>
        <h1>{{ greeting }}，{{ userStore.username }}</h1>
        <p>
          <!-- 管理员身份在页面第一屏就要看得出来，否则"我能看全员"这件事没人知道 -->
          <AdminBadge v-if="canSeeTeamFlow" size="medium" :label="adminBadgeLabel" class="dash-hero__badge" />
          <template v-if="workbench?.overdue?.length">
            你有 <strong class="text-danger">{{ overdueCount }}</strong> 项任务已逾期，
          </template>
          <template v-if="tasks.length">
            当前共有 <strong>{{ tasks.length }}</strong> 项个人任务
          </template>
          <template v-else-if="!loading && !workbenchFailed && dashboard?.myProjects?.length">
            当前没有待办任务
          </template>
          <template v-else-if="!loading && !dashboardFailed && !workbenchFailed">
            加入或创建团队，开始第一个项目
          </template>
          <template v-if="pendingCount > 0">
            · <strong>{{ pendingCount }}</strong> 项审批或验收等待你处理
          </template>
        </p>
      </div>
      <div class="dash-hero__actions">
        <RippleButton variant="primary" @click="$router.push('/projects')">
          进入项目
        </RippleButton>
        <RippleButton variant="default" @click="$router.push('/teams?action=create')">
          创建团队
        </RippleButton>
        <!--
          管理员的第二个入口（v2.19.8 补）：只把切换放在面板标题里太难找了 ——
          用户实测"没看到这个功能"，所以这里再给一个说得清的按钮，点了滚到面板并切到全员。
        -->
        <button v-if="canSeeTeamFlow" class="dash-hero__admin-entry" @click="openTeamFlow">
          <el-icon><UserFilled /></el-icon>
          全员任务流
        </button>
      </div>
    </div>

    <!-- 统计卡片 — 数字滚动入场 -->
    <el-alert v-if="dashboardFailed || workbenchFailed" type="error" :closable="false" show-icon>
      <template #title>部分工作台数据未能加载
        <el-button link type="primary" @click="retryDashboard">重新加载</el-button>
      </template>
    </el-alert>
    <div v-if="!workbenchFailed" class="dash-stats" v-loading="workbenchLoading">
      <button type="button" class="dash-stat" :disabled="workbenchLoading" aria-controls="dash-tasks" @click="jumpTo('all')">
        <span class="dash-stat__value">
          <CountUp :to="tasks.length" :duration="1.4" />
        </span>
        <span class="dash-stat__label">我的待办</span>
        <el-icon class="dash-stat__icon" style="--tone: var(--color-primary)" aria-hidden="true"><Tickets /></el-icon>
        <span class="dash-stat__arrow" aria-hidden="true">↘</span>
      </button>
      <button type="button" class="dash-stat" :disabled="workbenchLoading" aria-controls="dash-tasks" @click="jumpTo('today')">
        <span class="dash-stat__value">
          <CountUp :to="workbench?.dueToday?.length || 0" :duration="1.4" />
        </span>
        <span class="dash-stat__label">今日到期</span>
        <el-icon class="dash-stat__icon" style="--tone: var(--color-warning)" aria-hidden="true"><Calendar /></el-icon>
        <span class="dash-stat__arrow" aria-hidden="true">↘</span>
      </button>
      <button type="button" class="dash-stat" :disabled="workbenchLoading" aria-controls="dash-pending" @click="jumpTo('pending')">
        <span class="dash-stat__value">
          <CountUp :to="pendingCount" :duration="1.4" />
        </span>
        <span class="dash-stat__label">待我处理</span>
        <el-icon class="dash-stat__icon" style="--tone: var(--color-accent)" aria-hidden="true"><Finished /></el-icon>
        <span class="dash-stat__arrow" aria-hidden="true">↘</span>
      </button>
      <button type="button" class="dash-stat" :disabled="workbenchLoading" aria-controls="dash-week" @click="jumpTo('week')">
        <span class="dash-stat__value">
          {{ weeklySummary.workHours }}
        </span>
        <span class="dash-stat__label">本周工时</span>
        <el-icon class="dash-stat__icon" style="--tone: var(--color-success)" aria-hidden="true"><Clock /></el-icon>
        <span class="dash-stat__arrow" aria-hidden="true">↘</span>
      </button>
    </div>

    <!--
      接下来做什么 —— 把"平台有什么功能"换成"你现在该做什么"。
      空库时给三步上手清单（建项目 → 建迭代 → 拉任务），有数据时给优先级最高的三件事。
      以前这些信息散在下面四五个面板里，用户得自己扫一遍才知道先干哪个。
    -->
    <div class="dispatch-row">
    <div v-if="!loading && !dashboardFailed && !workbenchFailed" class="dash-next">
      <div class="dash-next__hd">
        <span class="dash-next__title">接下来做什么</span>
        <span class="dash-next__hint">{{ nextUpHint }}</span>
      </div>

      <!--
        工作台数据还在路上时必须显示"正在整理"，不能直接说"没有卡在你这儿的事"——
        那是在数据还没到的时候下结论，界面会先撒一次谎再改口。
      -->
      <div v-if="workbenchLoading" class="dash-next__loading">
        <SkeletonLoader variant="list-item" :count="2" />
      </div>

      <!-- 空库：三步上手 -->
      <ol v-else-if="!hasProjects" class="dash-next__steps">
        <li>
          <span class="dash-next__no">1</span>
          <div class="dash-next__step-text">
            <b>建一个项目</b>
            <span>任务、迭代、报告、Wiki 都挂在项目下面，这是第一步</span>
          </div>
          <el-button size="small" type="primary" @click="$router.push('/projects')">去建项目</el-button>
        </li>
        <li>
          <span class="dash-next__no">2</span>
          <div class="dash-next__step-text">
            <b>建一个迭代（Sprint）</b>
            <span>把这一两周要做的事圈起来，才能看速率和燃尽</span>
          </div>
          <span class="dash-next__muted">建项目后可用</span>
        </li>
        <li>
          <span class="dash-next__no">3</span>
          <div class="dash-next__step-text">
            <b>在待办列建第一个任务</b>
            <span>可以直接写一句话，也可以让 AI 从草稿里拆任务</span>
          </div>
          <span class="dash-next__muted">建迭代后可用</span>
        </li>
        <!--
          空库的第四条：别让新用户对着三步发呆。
          管理员可以一键铺一套示例数据（项目 / 迭代 / 15 个工作项 / 评论 / 工时 / 报告），
          这样工作台、迭代健康度、交付分析、审计日志都不是"一堆 0"（KNOWN-020）。
        -->
        <li v-if="permissionStore.isSuperAdmin" class="dash-next__demo">
          <span class="dash-next__no dash-next__no--alt">或</span>
          <div class="dash-next__step-text">
            <b>一键生成示例数据，先看看满起来是什么样</b>
            <span>会建一个示例项目（含 3 个迭代 / 15 个工作项 / 评论 / 工时 / 验收 / 报告），不影响你已有的数据；不想要了在项目列表页头可以一键清除</span>
          </div>
          <el-button v-if="!demoExisted" size="small" :loading="generatingDemo" @click="handleGenerateDemo">
            生成示例数据
          </el-button>
          <el-button v-else size="small" :loading="clearingDemo" @click="handleClearDemo">
            清除示例数据
          </el-button>
        </li>
      </ol>

      <!-- 有数据：三件最该做的事 -->
      <div v-else class="dash-next__list">
        <button
          v-for="(item,index) in nextUps"
          :key="item.key"
          class="dash-next__item"
          @click="item.action()"
        >
          <span class="rank" aria-hidden="true">0{{ index + 1 }}</span>
          <el-tag :type="item.tagType" size="small" effect="light">{{ item.tag }}</el-tag>
          <span class="dash-next__item-title">{{ item.title }}</span>
          <span class="dash-next__item-meta">{{ item.meta }}</span>
          <span class="dash-next__item-go">去处理 →</span>
        </button>
        <div v-if="!nextUps.length" class="dash-next__empty">
          暂无待处理事项。
          <el-button size="small" type="primary" link @click="$router.push('/projects')">
            去项目里挑一件
          </el-button>
        </div>
      </div>
    </div>

    <!-- 快捷操作 — 纯文字按钮，无边框图标 -->


    <div class="dash-shortcuts"><strong>常用入口</strong>
      <button
        v-for="qa in quickActions"
        :key="qa.label"
        class="dash-sc"
        :title="qa.hint || undefined"
        @click="$router.push(qa.route)"
      >
        <el-icon><component :is="qa.icon" /></el-icon>
        {{ qa.label }}
      </button>
    </div>
    </div>
    <!-- Sprint 提示 -->
    <div v-if="dashboard?.activeSprints?.length" class="dash-banner">
      当前有 {{ dashboard.activeSprints.length }} 个活跃 Sprint：
      {{ dashboard.activeSprints.map(s => s.name).join('、') }}
      <el-button
        size="small"
        type="primary"
        link
        @click="$router.push(`/projects/${dashboard.activeSprints[0].projectId}/board`)"
      >
        查看看板 &rarr;
      </el-button>
    </div>

    <!-- 个人任务与待办 -->
    <div class="dash-grid">
      <section id="dash-tasks" tabindex="-1" class="dash-panel dash-panel--tasks" :class="{ 'dash-panel--wide': adminScope === 'team' }">
        <header class="dash-panel__hd">
          <span class="dash-panel__hd-title">
            {{ adminScope === 'team' ? '全员任务流' : '我的任务' }}
            <AdminBadge v-if="canSeeTeamFlow" size="small" icon-only quiet />
          </span>
          <div v-if="canSeeTeamFlow" class="admin-scope" role="tablist" aria-label="查看范围">
            <button
              :class="['admin-scope__option', { 'is-active': adminScope === 'mine' }]"
              role="tab"
              :aria-selected="adminScope === 'mine'"
              @click="adminScope = 'mine'"
            >
              我的
            </button>
            <button
              :class="['admin-scope__option', { 'is-active': adminScope === 'team' }]"
              role="tab"
              :aria-selected="adminScope === 'team'"
              @click="switchToTeamFlow"
            >
              全员
            </button>
            <span class="admin-scope__indicator" :class="{ 'is-right': adminScope === 'team' }" />
          </div>
          <el-button
            v-else
            size="small"
            type="primary"
            link
            @click="$router.push('/projects')"
          >
            跨项目查看
          </el-button>
        </header>

        <!-- 管理员视角：全员任务流（v2.19.8） -->
        <template v-if="adminScope === 'team'">
          <div class="admin-scope__hint">
            <span>{{ teamScopeText }}</span>
            <span class="admin-scope__hint-sep">·</span>
            <span>点任意任务可看详情，不必跳页</span>
            <el-button size="small" link type="primary" :loading="teamLoading" @click="loadTeamWorkbench()">
              刷新
            </el-button>
          </div>
          <div v-if="teamLoading && !teamWorkbench" class="dash-panel__bd">
            <SkeletonLoader variant="list-item" :count="6" />
          </div>
          <div v-else-if="teamError" class="dash-panel__bd">
            <el-alert type="warning" :closable="false" show-icon :title="teamError" />
          </div>
          <div v-else class="dash-panel__bd">
            <TeamFlowBoard
              :data="teamWorkbench"
              :query="teamQuery"
              @open-task="openTeamTask"
              @query-change="onTeamQueryChange"
              @expand-member="expandMemberTasks"
            />
          </div>
        </template>

        <template v-else>
          <div class="task-tabs">
          <button
            v-for="tab in taskTabs"
            :key="tab.value"
            :class="['task-tab', { 'task-tab--active': taskTab === tab.value }]"
            @click="taskTab = tab.value"
          >
            {{ tab.label }}
            <span>{{ tab.count }}</span>
          </button>
        </div>
        <div v-if="workbenchLoading" class="dash-panel__bd">
          <SkeletonLoader variant="list-item" :count="4" />
        </div>
        <el-empty
          v-else-if="!visibleTasks.length"
          :description="emptyTaskText"
          :image-size="56"
        />
        <TransitionGroup v-else name="task-list" tag="div" class="dash-panel__bd">
          <div
            v-for="task in visibleTasks"
            :key="task.id"
            class="dash-row dash-row--task"
            @click="openTask(task)"
          >
            <span class="dash-row__type">{{ typeIcon(task.type) }}</span>
            <div class="dash-row__info">
              <strong>{{ task.title }}</strong>
              <span>
                {{ task.issueKey }}
                <template v-if="task.projectName"> · {{ task.projectName }}</template>
                <template v-if="task.sprintName"> · {{ task.sprintName }}</template>
                <template v-if="task.dueDate"> · {{ task.dueDate }}</template>
              </span>
              <span v-if="task.riskReasons.length" class="risk-reason">
                {{ task.riskReasons.join('；') }}
              </span>
            </div>
            <el-tag
              v-if="task.riskLevel !== 'LOW'"
              size="small"
              :type="task.riskLevel === 'HIGH' ? 'danger' : 'warning'"
              effect="plain"
            >
              {{ task.riskLevel === 'HIGH' ? '高风险' : '关注' }}
            </el-tag>
            <el-tag size="small" :type="priorityType(task.priority)" effect="plain">
              {{ PRIORITY_LABEL[task.priority] }}
            </el-tag>
          </div>
        </TransitionGroup>
        </template>
      </section>

      <section id="dash-pending" tabindex="-1" class="dash-panel">
        <header class="dash-panel__hd">
          <span>待我处理</span>
          <el-tag v-if="pendingCount" size="small" type="warning">{{ pendingCount }}</el-tag>
        </header>
        <div v-if="workbenchLoading" class="dash-panel__bd">
          <SkeletonLoader variant="list-item" :count="3" />
        </div>
        <el-alert v-else-if="workbenchFailed" type="error" :closable="false">
          待处理事项加载失败 <el-button link type="primary" @click="fetchWorkbench">重试</el-button>
        </el-alert>
        <el-empty
          v-else-if="!pendingItems.length"
          description="暂无待审批或待验收事项"
          :image-size="56"
        />
        <div v-else class="dash-panel__bd">
          <div
            v-for="item in pendingItems"
            :key="`${item.kind}-${item.id}`"
            class="dash-row"
            :class="{ 'dash-row--acting': actingKey === pendingKey(item) }"
            @click="openReview(item)"
          >
            <span class="dash-row__type">{{ item.kind === 'CHANGE' ? '审' : '验' }}</span>
            <div class="dash-row__info">
              <strong>{{ item.issueTitle }}</strong>
              <span>
                {{ item.kind === 'CHANGE' ? '变更审批' : '任务验收' }}
                · {{ item.issueKey }}
                <template v-if="item.projectName"> · {{ item.projectName }}</template>
              </span>
              <span v-if="item.summary" class="pending-summary">{{ item.summary }}</span>
            </div>
            <span class="pending-time">{{ formatTime(item.submittedAt) }}</span>
            <div class="dash-row__actions" @click.stop>
              <el-button size="small" type="primary" plain :disabled="!!actingKey" @click="inspectPending(item)">
                {{ item.kind === 'CHANGE' ? '审阅变更' : '查看证据' }}
              </el-button>
              <template v-if="item.kind === 'REVIEW'">
                <el-button size="small" type="success" plain :disabled="!!actingKey" @click="decide(item,true)">通过</el-button>
                <el-button size="small" type="danger" plain :disabled="!!actingKey" @click="decide(item,false)">打回</el-button>
              </template>
            </div>
          </div>
          <p v-if="pendingReviewCount" class="dash-panel__footnote">
            验收通过后工作项不会自动完成，负责人回到看板标记完成（门禁会放行）。
          </p>
        </div>
      </section>
    </div>

    <!-- 周总结与驳回事项 -->
    <div class="dash-grid">
      <section id="dash-week" tabindex="-1" class="dash-panel">
        <header class="dash-panel__hd">
          <span>本周总结</span>
          <span class="week-range">{{ weeklySummary.weekStart }} ~ {{ weeklySummary.weekEnd }}</span>
        </header>
        <div class="dash-panel__bd weekly-panel">
          <div class="weekly-metrics">
            <div class="weekly-metric">
              <span>登记工时</span>
              <b>{{ weeklySummary.workHours }}h</b>
            </div>
            <div class="weekly-metric">
              <span>完成任务</span>
              <b>{{ weeklySummary.completedTaskCount }}</b>
            </div>
            <div class="weekly-metric">
              <span>Sprint 故事点</span>
              <b>
                {{ weeklySummary.activeSprintDoneStoryPoints }}/{{
                  weeklySummary.activeSprintStoryPoints
                }}
              </b>
            </div>
          </div>
          <el-empty
            v-if="!weeklySummary.activeSprints.length"
            description="当前没有进行中的 Sprint 投入"
            :image-size="48"
          />
          <div v-else class="sprint-efforts">
            <div
              v-for="sprint in weeklySummary.activeSprints"
              :key="sprint.id"
              class="sprint-effort"
              @click="openSprint(sprint.projectId, sprint.id)"
            >
              <div class="sprint-effort__head">
                <strong>{{ sprint.name }}</strong>
                <span>{{ sprint.projectName }}</span>
              </div>
              <div class="sprint-effort__meta">
                <span>{{ sprint.assignedTaskCount }} 项任务</span>
                <span>{{ sprint.doneStoryPoints }}/{{ sprint.storyPoints }} 故事点</span>
                <span>{{ sprint.weekHours }}h</span>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section class="dash-panel">
        <header class="dash-panel__hd">
          <span>最近被驳回</span>
          <el-tag v-if="rejectedItems.length" size="small" type="danger">
            {{ rejectedItems.length }}
          </el-tag>
        </header>
        <div v-if="workbenchLoading" class="dash-panel__bd">
          <SkeletonLoader variant="list-item" :count="2" />
        </div>
        <el-empty
          v-else-if="!rejectedItems.length"
          description="没有被驳回的变更或验收"
          :image-size="56"
        />
        <div v-else class="dash-panel__bd">
          <div
            v-for="item in rejectedItems"
            :key="`${item.kind}-${item.id}`"
            class="dash-row"
            @click="openRejected(item)"
          >
            <span class="dash-row__type dash-row__type--danger">
              {{ item.kind === 'CHANGE' ? '变' : '验' }}
            </span>
            <div class="dash-row__info">
              <strong>{{ item.issueTitle }}</strong>
              <span>
                {{ item.kind === 'CHANGE' ? '变更被驳回' : '验收被打回' }}
                · {{ item.issueKey }}
                <template v-if="item.projectName"> · {{ item.projectName }}</template>
              </span>
              <span class="rejected-reason">{{ item.reason || '未填写原因' }}</span>
            </div>
          </div>
        </div>
      </section>
    </div>

    <div class="dash-grid">
      <section class="dash-panel">
        <header class="dash-panel__hd">
          <span>我的项目</span>
          <el-button size="small" type="primary" link @click="$router.push('/projects')">
            查看全部
          </el-button>
        </header>
        <div v-if="loading" class="dash-panel__bd">
          <SkeletonLoader variant="list-item" :count="3" />
        </div>
        <el-empty
          v-else-if="!dashboard?.myProjects?.length"
          description="暂无项目"
          :image-size="56"
        >
          <el-button type="primary" size="small" @click="$router.push('/teams')">
            前往团队
          </el-button>
        </el-empty>
        <div v-else class="dash-panel__bd">
          <div
            v-for="p in dashboard.myProjects"
            :key="p.id"
            class="dash-row"
            @click="$router.push(`/projects/${p.id}`)"
          >
            <span class="dash-row__icon">{{ p.name.charAt(0).toUpperCase() }}</span>
            <div class="dash-row__info">
              <strong>{{ p.name }}</strong>
              <span>
                {{ p.key }} · {{ p.teamName }} ·
                {{ p.template === 'SCRUM' ? 'Scrum' : 'Kanban' }}
              </span>
            </div>
          </div>
        </div>
      </section>

      <section class="dash-panel">
        <header class="dash-panel__hd"><span>近期动态</span></header>
        <div v-if="loading" class="dash-panel__bd">
          <SkeletonLoader variant="list-item" :count="3" />
        </div>
        <el-empty
          v-else-if="!dashboard?.recentActivities?.length"
          description="暂无动态"
          :image-size="56"
        />
        <div v-else class="dash-panel__bd">
          <div
            v-for="act in dashboard.recentActivities.slice(0, 6)"
            :key="act.id"
            class="dash-row dash-row--act"
          >
            <span class="dash-row__dot">{{ act.username.charAt(0).toUpperCase() }}</span>
            <div class="dash-row__info">
              <strong>{{ act.username }}</strong>
              <span>{{ act.detail }} · {{ actionLabel(act.action) }} · {{ act.createdAt }}</span>
            </div>
          </div>
        </div>
      </section>
    </div>

    <!-- 任务详情抽屉：从全员任务流点进来，看完关掉还在原地 -->
    <PendingDecisionDialog
      v-if="selectedPending" :key="pendingKey(selectedPending)" :item="selectedPending" :busy="!!actingKey"
      @close="selectedPending = null" @detail="openReview(selectedPending)"
      @decide="decide(selectedPending, $event)" @refresh="refreshPending"
    />
    <TaskDetailDrawer
      v-model:visible="detailVisible"
      :issue-id="detailIssueId"
      :owner-name="detailOwner"
      :project-name="detailProjectName"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/store/user'
import { usePermissionStore } from '@/store/permission'
import { useDemoData } from '@/composables/useDemoData'
import request from '@/api/request'
import { getMyWorkbench } from '@/api/workbench'
import PendingDecisionDialog from '@/components/issue/governance/PendingDecisionDialog.vue'
import { approveIssueChangeRequest, rejectIssueChangeRequest, approveIssueReview, rejectIssueReview } from '@/api/issue-governance'
import { PRIORITY_LABEL } from '@/utils/constants'
import {
  Grid,
  Tickets, Calendar, Finished, Clock, Reading,
  Plus,
  DataAnalysis,
  Document,
  UserFilled,
} from '@element-plus/icons-vue'
import type { DashboardData, IssueType } from '@/types'
import type {
  PendingWorkbenchReview,
  RejectedWorkbenchItem,
  WorkbenchData,
  WorkbenchTask,
  WorkbenchWeeklySummary,
} from '@/types/workbench'
import SkeletonLoader from '@/components/common/SkeletonLoader.vue'
import CountUp from '@/components/common/CountUp.vue'
import RippleButton from '@/components/common/RippleButton.vue'
import AdminBadge from '@/components/common/AdminBadge.vue'
import TeamFlowBoard from '@/components/workbench/TeamFlowBoard.vue'
import TaskDetailDrawer from '@/components/issue/TaskDetailDrawer.vue'
import { getTeamWorkbench } from '@/api/workbench'
import type { TeamWorkbenchData, TeamWorkbenchQuery } from '@/types/workbench'

type TaskTab = 'all' | 'today' | 'overdue'

const router = useRouter()
const userStore = useUserStore()
const permissionStore = usePermissionStore()
const dashboard = ref<DashboardData | null>(null)
const workbench = ref<WorkbenchData | null>(null)
const loading = ref(true)
const workbenchLoading = ref(true)
const taskTab = ref<TaskTab>('all')

// ==================== 管理员视角：全员任务流（v2.19.8） ====================

/**
 * 能不能看全员任务流：**只读后端给的 `adminScope`**（`userStore.isManager`）。
 *
 * 第一版这里写的是 `isAdmin || has('role.manage') || has('team.manage')`，漏掉了旧字段兜底的
 * 团队管理员（开发库里 zhangsan 就是），于是后端放行、前端把入口藏了——用户看到的就是"没做"。
 * 前端只用来决定"显示不显示入口"，真正的判定在后端，前端藏起来不等于安全。
 */
const canSeeTeamFlow = computed(() => userStore.isManager)

/** mine = 我的任务（原有面板）；team = 全员任务流（管理员专属） */
const adminScope = ref<'mine' | 'team'>('mine')
const teamWorkbench = ref<TeamWorkbenchData | null>(null)
const teamLoading = ref(false)
const teamError = ref('')
/**
 * 全员任务流的查询条件（v2.20.1）。放在父组件，因为**发请求的是父组件**；
 * 筛选/排序/分页全走服务端 —— 前端自己切页再自己筛，"有逾期 3 人"其实只数了当前页。
 */
const teamQuery = ref<TeamWorkbenchQuery>({ page: 1, only: 'all', sort: 'overdue', keyword: '' })

/** 详情抽屉状态：从任务流点进来时记住"是谁的任务流"，让抽屉头部有上下文 */
const detailVisible = ref(false)
const detailIssueId = ref<number | null>(null)
const detailOwner = ref('')
const detailProjectName = ref('')

/** 徽标文案跟着后端给的管理范围走（系统管理员 / 团队管理员），不统一写"管理员"糊过去 */
const adminBadgeLabel = computed(() => (userStore.adminScope === 'SYSTEM' ? '系统管理员' : userStore.managerLabel))

const teamScopeText = computed(() => {  const data = teamWorkbench.value
  if (!data) return '正在统计全员任务…'
  const names = data.teamNames.length ? data.teamNames.join('、') : '暂无团队'
  return data.scope === 'SYSTEM'
    ? `全部团队（${names}）`
    : `你管理的团队（${names}）`
})

async function loadTeamWorkbench(query: TeamWorkbenchQuery = teamQuery.value) {
  teamLoading.value = true
  teamError.value = ''
  try {
    const res = await getTeamWorkbench(query)
    teamWorkbench.value = res.data
    // 页码以服务端为准：请求了第 9 页但只剩 3 页时，服务端会把 memberPage 夹到 3，
    // 这里同步回来，否则"上一页/下一页"的可用状态会和实际内容对不上
    teamQuery.value = {
      page: res.data.memberPage,
      only: query.only ?? 'all',
      sort: query.sort ?? 'overdue',
      keyword: query.keyword ?? '',
    }
  } catch (error: any) {
    // 后端对非管理员返回 403 并带一句说明；把它原样显示出来，而不是"加载失败"
    teamWorkbench.value = null
    teamError.value = error?.response?.data?.message || '全员任务流加载失败，请稍后重试'
  } finally {
    teamLoading.value = false
  }
}

/** 面板里改了筛选/排序/翻页：合并条件后重新请求 */
function onTeamQueryChange(patch: TeamWorkbenchQuery) {
  const next: TeamWorkbenchQuery = { ...teamQuery.value, ...patch }
  if (patch.page === undefined) next.page = 1
  void loadTeamWorkbench(next)
}

/**
 * 点某人卡片下的"还有 N 项没显示"：把每个人的任务上限提到服务端允许的最大值。
 *
 * 单人上限 20 是后端定的（防止一次拉爆），所以这里不可能"无限展开"；
 * 按钮上的文案始终是差额，展开后如果还有剩余，按钮会继续说还有几项 —— 界面不撒谎。
 */
async function expandMemberTasks(member: { taskTotal?: number }) {
  const cap = 20
  const nextLimit = Math.min(cap, member.taskTotal || cap)
  if ((nextLimit || 0) <= (teamQuery.value.taskLimit || 6)) return
  await loadTeamWorkbench({ ...teamQuery.value, taskLimit: nextLimit })
}

/** 切到全员视角时才请求，避免普通用户/管理员每次进工作台都多打一次接口 */
function switchToTeamFlow() {
  adminScope.value = 'team'
  if (!teamWorkbench.value) loadTeamWorkbench()
}

/** Hero 上的入口：切视角并滚到任务面板，避免"点了没反应" */
function openTeamFlow() {
  switchToTeamFlow()
  jumpTo('team')
}

async function jumpTo(target: 'all' | 'today' | 'pending' | 'week' | 'team') {
  if (target === 'all' || target === 'today') {
    adminScope.value = 'mine'
    taskTab.value = target
  }
  await nextTick()
  const key = target === 'pending' || target === 'week' ? target : 'tasks'
  const panel = document.getElementById('dash-' + key)
  panel?.focus({ preventScroll: true })
  panel?.scrollIntoView({ block:'start', behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' })
}

function openTeamTask(
  task: { id: number; projectId: number; projectName?: string },
  ownerName: string,
) {
  detailIssueId.value = task.id
  detailOwner.value = ownerName
  detailProjectName.value = task.projectName || ''
  detailVisible.value = true
}

const { generating: generatingDemo, clearing: clearingDemo, existed: demoExisted, refreshStatus: refreshDemoStatus, generate: generateDemo, clear: clearDemo } = useDemoData()
/** 生成/清除完就地刷新，让页面立刻变样 */
const handleGenerateDemo = () =>
  generateDemo(async () => {
    await Promise.all([fetchDashboard(), fetchWorkbench()])
  })
const handleClearDemo = () =>
  clearDemo(async () => {
    await Promise.all([fetchDashboard(), fetchWorkbench()])
  })

const TYPE_ICONS: Record<IssueType, string> = { STORY: 'S', TASK: 'T', BUG: 'B' }
const EMPTY_WEEKLY: WorkbenchWeeklySummary = {
  weekStart: '',
  weekEnd: '',
  workHours: 0,
  completedTaskCount: 0,
  activeSprintCount: 0,
  activeSprintStoryPoints: 0,
  activeSprintDoneStoryPoints: 0,
  activeSprintHours: 0,
  activeSprints: [],
}

/**
 * 快捷入口必须真的到得了地方。
 *
 * 以前 5 个入口里 4 个 `route: '/projects'`：点「看板视图」「Sprint」「项目报告」都只是回到项目列表，
 * 用户以为功能没做（KNOWN-014）。看板/迭代/报表本来就挂在具体项目下，所以这里取
 * 「我的项目」第一个（接口按最近活跃返回）作为默认落地项目；没有项目时退回项目列表并给出提示文案。
 */
const quickProjectId = computed(() => dashboard.value?.myProjects?.[0]?.id ?? null)
const quickProjectName = computed(() => dashboard.value?.myProjects?.[0]?.name ?? '')

const quickActions = computed(() => {
  const pid = quickProjectId.value
  const noProjectHint = '先创建或加入一个项目'
  return [
    { label: '项目管理', icon: Plus, route: '/projects', hint: '' },
    {
      label: '看板视图',
      icon: Grid,
      route: pid ? `/projects/${pid}/board` : '/projects',
      hint: pid ? `打开「${quickProjectName.value}」的看板` : noProjectHint,
    },
    {
      label: 'Sprint',
      icon: DataAnalysis,
      route: pid ? `/projects/${pid}/sprints` : '/projects',
      hint: pid ? `打开「${quickProjectName.value}」的迭代列表` : noProjectHint,
    },
    {
      label: '项目报告',
      icon: Document,
      route: pid ? `/projects/${pid}/reports` : '/projects',
      hint: pid ? `打开「${quickProjectName.value}」的报告列表` : noProjectHint,
    },
    { label: '团队管理', icon: UserFilled, route: '/teams', hint: '' },
    { label: '知识库', icon: Reading, route: '/knowledge', hint: '我的文档与项目知识库' },
  ]
})

const tasks = computed(() => workbench.value?.tasks || [])
const overdueCount = computed(() => workbench.value?.overdue?.length || 0)
const weeklySummary = computed(() => workbench.value?.weeklySummary || EMPTY_WEEKLY)
const rejectedItems = computed(() => workbench.value?.rejectedItems || [])
const pendingItems = computed(() =>
  [
    ...(workbench.value?.pendingChangeReviews || []),
    ...(workbench.value?.pendingTaskReviews || []),
  ].sort((left, right) => (right.submittedAt || '').localeCompare(left.submittedAt || '')),
)
const pendingCount = computed(() => pendingItems.value.length)
const pendingReviewCount = computed(() => workbench.value?.pendingTaskReviews?.length || 0)
const hasProjects = computed(() => (dashboard.value?.myProjects?.length || 0) > 0)

/**
 * 「接下来做什么」的三件事。
 *
 * 排序即优先级：被打回（卡着别人的确认）→ 待我验收/审批（别人等着我）→ 已逾期 → 进行中 → 待办。
 * 每一项都直接跳到对应工作项，不再让用户在四五个面板之间自己找。
 */
const nextUps = computed(() => {
  const items: Array<{
    key: string
    tag: string
    tagType: 'danger' | 'warning' | 'primary' | 'info' | 'success'
    title: string
    meta: string
    action: () => void
  }> = []

  const rejected = rejectedItems.value[0]
  if (rejected) {
    items.push({
      key: `reject-${rejected.kind}-${rejected.id}`,
      tag: '被打回',
      tagType: 'danger',
      title: `${rejected.issueKey || ''} ${rejected.issueTitle || ''}`.trim(),
      meta: `${rejected.kind === 'CHANGE' ? '变更' : '验收'}被打回：${rejected.reason || '未填原因'}`,
      action: () => openRejected(rejected),
    })
  }

  const pending = pendingItems.value[0]
  if (pending) {
    items.push({
      key: `pending-${pending.kind}-${pending.id}`,
      tag: '待我处理',
      tagType: 'warning',
      title: `${pending.issueKey || ''} ${pending.issueTitle || ''}`.trim(),
      meta: pending.kind === 'CHANGE' ? '有变更等你审批' : '有验收等你确认',
      action: () => inspectPending(pending),
    })
  }

  // 同一张卡既可能已逾期又正在处理，优先保留能直达审批或验收的入口。
  const reserved = new Set([rejected?.issueId, pending?.issueId])
  const overdue = workbench.value?.overdue?.find(task => !reserved.has(task.id))
  if (overdue) reserved.add(overdue.id)
  if (overdue) {
    items.push({
      key: `overdue-${overdue.id}`,
      tag: '已逾期',
      tagType: 'danger',
      title: `${overdue.issueKey || ''} ${overdue.title || ''}`.trim(),
      meta: overdue.dueDate ? `截止 ${overdue.dueDate}` : '已经过了计划截止时间',
      action: () => openTask(overdue),
    })
  }

  const doing = tasks.value.find((task) => task.status === 'IN_PROGRESS' && !reserved.has(task.id))
  if (doing) {
    items.push({
      key: `doing-${doing.id}`,
      tag: '进行中',
      tagType: 'primary',
      title: `${doing.issueKey || ''} ${doing.title || ''}`.trim(),
      meta: '继续工作，自动计时',
      action: () => openTask(doing),
    })
  }

  const todo = tasks.value.find((task) => task.status === 'TODO' && !reserved.has(task.id))
  if (todo && items.length < 3) {
    items.push({
      key: `todo-${todo.id}`,
      tag: '待开始',
      tagType: 'info',
      title: `${todo.issueKey || ''} ${todo.title || ''}`.trim(),
      meta: '还没开始，从这一项入手',
      action: () => openTask(todo),
    })
  }

  return items.slice(0, 3)
})

const nextUpHint = computed(() => {
  if (workbenchLoading.value) return '正在整理你今天该做的事…'
  if (!hasProjects.value) return '第一次用：三步就能跑起来'
  return nextUps.value.length ? '优先处理被打回、待审批和逾期的工作' : '当前没有卡在你这儿的事'
})
const taskTabs = computed(() => [
  { label: '全部', value: 'all' as const, count: tasks.value.length },
  { label: '今日到期', value: 'today' as const, count: workbench.value?.dueToday?.length || 0 },
  { label: '已逾期', value: 'overdue' as const, count: overdueCount.value },
])
const visibleTasks = computed(() => {
  if (taskTab.value === 'today') return workbench.value?.dueToday || []
  if (taskTab.value === 'overdue') return workbench.value?.overdue || []
  return tasks.value
})
const emptyTaskText = computed(() => {
  if (taskTab.value === 'today') return '今天没有到期任务'
  if (taskTab.value === 'overdue') return '没有逾期任务'
  return '当前没有分配给你的待办任务'
})

function typeIcon(type: string) {
  return TYPE_ICONS[type as IssueType] || '?'
}

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '夜深了'
  if (hour < 12) return '早上好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

const ACTION_MAP: Record<string, string> = {
  CREATE: '创建',
  UPDATE: '更新',
  MOVE: '移动',
  DELETE: '删除',
  COMMENT: '评论',
  ASSIGN: '指派',
}

function actionLabel(action: string) {
  return ACTION_MAP[action] || action
}

function priorityType(priority: WorkbenchTask['priority']) {
  if (priority === 'HIGHEST') return 'danger'
  if (priority === 'HIGH') return 'warning'
  if (priority === 'LOW' || priority === 'LOWEST') return 'info'
  return 'primary'
}

function formatTime(value?: string) {
  if (!value) return ''
  return value.replace('T', ' ').slice(0, 16)
}

/**
 * 只认最新一次请求的响应（v2.22.19）。
 *
 * 为什么需要：这一页有几个入口会各自发起 `/workbench/my`（进页面时 `Promise.all` 里那个、
 * 通过/打回验收之后的刷新、还有不 await 的兜底刷新）。两次请求重叠时，**先发的那个可能后到**，
 * 于是"已经通过、列表里没有这一行"的新数据会被"还没通过"的旧数据覆盖回去——
 * 用户看到的是"我明明点了通过，它又回来了"。
 *
 * 两个计数器各自单调递增：响应回来时如果发现已经有更新的请求发出去，就丢掉这份数据。
 * 这不是"猜一个延时"，是让顺序由请求本身决定。
 */
let dashboardReqId = 0
let workbenchReqId = 0

const dashboardFailed = ref(false)
const workbenchFailed = ref(false)
function retryDashboard() {
  if (dashboardFailed.value) fetchDashboard()
  if (workbenchFailed.value) fetchWorkbench()
}
async function fetchDashboard() {
  dashboardFailed.value = false
  const reqId = ++dashboardReqId
  loading.value = true
  try {
    const response = await request.get('/dashboard')
    if (reqId !== dashboardReqId) return // 有更新的请求在路上，这份是旧的
    dashboard.value = response.data
  } catch {
    if (reqId === dashboardReqId) dashboardFailed.value = true
  } finally {
    if (reqId === dashboardReqId) loading.value = false
  }
}

async function fetchWorkbench() {
  workbenchFailed.value = false
  const reqId = ++workbenchReqId
  workbenchLoading.value = true
  try {
    const response = await getMyWorkbench()
    if (reqId !== workbenchReqId) return // 同上：迟到的旧响应不许覆盖新数据
    workbench.value = response.data
  } catch {
    if (reqId === workbenchReqId) workbenchFailed.value = true
  } finally {
    if (reqId === workbenchReqId) workbenchLoading.value = false
  }
}

function openIssue(projectId: number, issueId: number) {
  router.push(`/projects/${projectId}/board?issue=${issueId}`)
}

function openTask(task: WorkbenchTask) {
  openIssue(task.projectId, task.id)
}

function openReview(item: PendingWorkbenchReview | RejectedWorkbenchItem) {
  router.push({path: `/projects/${item.projectId}/board`, query: {
    issue: item.issueId, tab: item.kind === 'CHANGE' ? 'governance' : 'reviews',
  }})
}

const selectedPending = ref<PendingWorkbenchReview | null>(null)
const actingKey = ref('')
const pendingKey = (item: PendingWorkbenchReview) => `${item.kind}-${item.id}`

function inspectPending(item: PendingWorkbenchReview) {
  if (!actingKey.value) selectedPending.value = item
}

async function refreshPending() {
  selectedPending.value = null
  await fetchWorkbench()
}

async function decide(item: PendingWorkbenchReview, approve: boolean) {
  if (actingKey.value) return
  const change = item.kind === 'CHANGE'
  const subject = change ? '变更申请' : '验收'
  const action = approve ? '通过' : change ? '驳回' : '打回'
  const note = change ? '审批说明' : '验收说明'
  actingKey.value = pendingKey(item)
  try {
    const result = await ElMessageBox.prompt(
      approve ? (change ? '确认通过并应用变更？可填写审批说明。' : '可填写验收说明（留空也行）') : `请填写${action}原因，提交人会收到通知`,
      `${action} ${item.issueKey} 的${subject}`, {
        confirmButtonText: action,
        cancelButtonText: '取消',
        inputPlaceholder: approve ? `${note}（可选）` : `${action}原因`,
        inputValidator: value => approve || Boolean(value?.trim()) || `${action}原因不能为空`,
      })
    const send = change
      ? (approve ? approveIssueChangeRequest : rejectIssueChangeRequest)
      : (approve ? approveIssueReview : rejectIssueReview)
    await send(item.id, result.value?.trim() || '')
    ElMessage.success(`已${action} ${item.issueKey} 的${subject}`)
    await refreshPending()
  } catch (error: any) {
    if (error === 'cancel' || error === 'close') return
    if ([403,409].includes(error?.response?.status) || [403,409].includes(error?.response?.data?.code)) {
      await refreshPending()
    }
    if (!error?.mimoHandled) ElMessage.error(error?.message || '操作失败')
  } finally {
    actingKey.value = ''
  }
}

function openRejected(item: RejectedWorkbenchItem) {
  openReview(item)
}

function openSprint(projectId: number, sprintId: number) {
  router.push(`/projects/${projectId}/sprints/${sprintId}/burndown`)
}

onMounted(() => {
  fetchDashboard()
  fetchWorkbench()
  // 决定空库那条入口显示"生成"还是"清除"
  if (permissionStore.isSuperAdmin) refreshDemoStatus()
})
</script>

<style scoped lang="scss">
/* ===== 全局：零阴影，中性灰调，Linear/Notion 风格 ===== */
.dashboard {
  max-width: 1180px;
  margin: 0 auto;
}

/* --- Hero --- */
.dash-hero {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 4px 0 22px;
  flex-wrap: wrap;
  gap: 16px;

  h1 {
    font-size: 26px;
    font-weight: 700;
    letter-spacing: -0.5px;
    margin: 0 0 6px;
    color: var(--text-primary);
  }

  p {
    margin: 0;
    font-size: 14px;
    line-height: 1.55;
    color: var(--text-secondary);
    strong { font-weight: 650; color: var(--text-primary); }
    .text-danger { color: var(--color-danger); }
  }

  &__actions {
    display: flex;
    gap: 10px;
    flex-wrap: wrap;

    .el-button {
      border-radius: 8px;
      font-weight: 600;
      font-size: 13.5px;
      transition: opacity 0.2s;
      &:hover { opacity: 0.85; }
    }
  }
}

/* --- 统计行 --- */
.dash-stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 24px;
}

.dash-panel[id] { scroll-margin-top:16px; }
.dash-stat {
  text-align:left;
  font:inherit;
  color:inherit;
  cursor:pointer;
  &__arrow { grid-area:1/3/3; color:var(--text-secondary); font-size:17px; }
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: 7px;
  padding: 16px 18px;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  box-shadow: 0 2px 4px rgb(15 23 42 / 3%);

  &__label {
    grid-area: 1 / 1;
    font-size: 13px;
    font-weight: 550;
    color: var(--text-secondary);
  }

  &__value {
    grid-area: 2 / 1;
    font-size: 28px;
    font-weight: 700;
    line-height: 1.1;
    font-variant-numeric: tabular-nums;
  }

  &__icon {
    grid-area: 1 / 2 / 3;
    width: 38px;
    height: 38px;
    border-radius: 11px;
    font-size: 20px;
    color: var(--tone);
    background: color-mix(in srgb, var(--tone) 11%, transparent);
  }
}

/* --- 接下来做什么 --- */
.dash-next {
  margin-bottom: 16px;
  padding: 16px 18px;
  border: 1px solid var(--border-color);
  border-radius: 10px;
  background: var(--bg-card);
}

.dash-next__hd {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.dash-next__title {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  &::before {
    content: "";
    width: 4px;
    height: 14px;
    background: var(--color-primary);
    border-radius: 2px;
  }
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.dash-next__hint {
  font-size: 12px;
  color: var(--text-secondary);
}

.dash-next__steps {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;

  li {
    display: flex;
    align-items: center;
    gap: 12px;
  }
}

.dash-next__no {
  flex-shrink: 0;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: var(--text-secondary);
  border: 1px solid var(--border-color);
}

.dash-next__no--alt {
  border-style: dashed;
  font-size: 12px;
}

/* 「生成示例数据」这一条：视觉上和前三步区分开，是"另走一条路" */
.dash-next__demo {
  margin-top: 2px;
  padding-top: 10px;
  border-top: 1px dashed var(--border-color);
}

.dash-next__step-text {
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  flex-direction: column;

  b {
    font-size: 13px;
    font-weight: 600;
    color: var(--text-primary);
  }

  span {
    font-size: 12px;
    color: var(--text-secondary);
  }
}

.dash-next__muted {
  font-size: 12px;
  color: var(--text-secondary);
}

.dash-next__list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.dash-next__loading {
  padding: 4px 0;
}

.dash-next__item {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 10px 12px;
  border: 1px solid transparent;
  border-radius: 8px;
  background: var(--bg-subtle);
  text-align: left;
  cursor: pointer;
  font: inherit;
  transition: background 0.15s ease, border-color 0.15s ease;

  &:hover {
    background: var(--bg-hover, rgba(0, 0, 0, 0.03));
    border-color: var(--border-color);
  }
}

.dash-next__item-title {
  flex: 1 1 auto;
  min-width: 0;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dash-next__item-meta {
  flex-shrink: 0;
  max-width: 42%;
  font-size: 12px;
  color: var(--text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dash-next__item-go {
  flex-shrink: 0;
  font-size: 12px;
  color: var(--color-accent, var(--el-color-primary));
}

.dash-next__empty {
  font-size: 13px;
  color: var(--text-secondary);
}

/* --- 快捷操作 --- 纯文字，无背景色块 */
.dash-shortcuts {
  display: flex;
  gap: var(--space-2);
  margin-bottom: 24px;
  padding: 8px 10px;
  border: 1px solid var(--border-color);
  border-radius: 10px;
  background: var(--bg-card);
  overflow-x: auto;

  &::-webkit-scrollbar { height: 0; }
}

.dash-sc {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 16px;
  border-radius: 8px;
  border: none;
  background: transparent;
  cursor: pointer;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
  white-space: nowrap;
  transition: all 0.15s ease;

  .el-icon { font-size: 15px; }

  &:hover {
    background: var(--bg-hover);
    color: var(--text-primary);
  }

  &:active { transform: scale(0.97); }
}

/* --- Banner --- */
.dash-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 18px;
  margin-bottom: 24px;
  border: 1px solid var(--border-color);
  border-radius: 10px;
  background: var(--bg-subtle);
  font-size: 13.5px;
  color: var(--text-secondary);

  strong { color: var(--text-primary); font-weight: 650; }
  .el-button { margin-left: auto; flex-shrink: 0; }
}

/* --- 面板网格 --- */
/* Hero 上的管理员入口：金色描边，和普通按钮区分开 */
.dash-hero__admin-entry {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 9px 16px;
  font-size: 13.5px;
  font-weight: 700;
  border-radius: 10px;
  border: 1px solid rgba(180, 83, 9, 0.4);
  background: var(--bg-warning-soft);
  color: var(--color-warning);
  cursor: pointer;
  transition: transform 0.16s ease, box-shadow 0.16s ease, border-color 0.16s ease;

  &:hover {
    transform: translateY(-1px);
    border-color: #b45309;
    box-shadow: 0 6px 16px rgba(180, 83, 9, 0.18);
  }

  &:focus-visible {
    outline: 2px solid var(--color-warning);
    outline-offset: 2px;
  }
}

.dash-hero__badge {
  margin-right: 8px;
  vertical-align: 1px;
}

.dash-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
  margin-bottom: 20px;
}

/* 全员任务流要按人分列，窄栏放不下，切到全员视角时这张面板占满整行 */
.dash-panel--wide {
  grid-column: 1 / -1;
}

.dash-panel__hd-title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

/* 管理员的「我的 / 全员」切换：滑动的指示块，比两个 radio 更像"视角切换" */
.admin-scope {
  position: relative;
  display: inline-flex;
  align-items: center;
  padding: 2px;
  border-radius: 999px;
  background: var(--bg-subtle-strong);
  border: 1px solid var(--border-light);
}

/* 分段控件（我的/全员）：原来整组 26px、单个选项 22px，比旁边的 tab 还矮一截，
   一排控件高低不齐是"廉价感"的典型来源。这里抬到 32px 组 / 28px 选项。 */
.admin-scope__option {
  position: relative;
  z-index: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: var(--control-h-sm);
  padding: 0 15px;
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-secondary);
  background: transparent;
  border: none;
  border-radius: 999px;
  cursor: pointer;
  transition: color 0.22s ease;

  /* 键盘焦点可见：分段控件只有"文字变亮"不够，要给环 */
  &:focus-visible {
    outline: 2px solid var(--color-primary);
    outline-offset: 2px;
  }

  &.is-active {
    color: #fff;
  }
}

.admin-scope__indicator {
  position: absolute;
  top: 2px;
  left: 2px;
  width: calc(50% - 2px);
  height: calc(100% - 4px);
  border-radius: 999px;
  background: var(--color-primary-solid);
  transition: transform 0.28s cubic-bezier(0.22, 0.8, 0.3, 1);

  &.is-right {
    transform: translateX(100%);
  }
}

.admin-scope__hint {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 18px 4px;
  font-size: 12px;
  color: var(--text-muted);
  flex-wrap: wrap;
}

.admin-scope__hint-sep {
  color: var(--text-placeholder);
}

/* --- 面板 --- 零阴影，靠边框区分层级 */
.dash-panel {
  border: 1px solid var(--border-color);
  border-radius: 12px;
  background: var(--bg-card);
  overflow: hidden;
  transition: border-color 0.2s;

  &:hover { border-color: rgba(0, 0, 0, 0.12); }

  &--full { margin-bottom: 0; }
}

.dash-panel__hd {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 20px;
  border-bottom: 1px solid var(--border-color-light);
  font-size: 14px;
  font-weight: 700;
  letter-spacing: -0.15px;
  color: var(--text-primary);
}

.dash-panel__bd {
  padding: 8px 20px 18px;
}

.task-tabs {
  display: flex;
  gap: var(--space-2);
  padding: 10px 20px 0;
}

.task-tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: var(--control-h-sm);
  padding: 0 11px;
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-muted);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.15s, color 0.15s;

  span {
    min-width: 18px;
    padding: 1px 5px;
    border-radius: 999px;
    background: var(--bg-subtle);
    font-size: 12px;
    text-align: center;
  }

  &:hover {
    background: var(--bg-hover);
    color: var(--text-primary);
  }

  &--active {
    background: var(--bg-subtle);
    color: var(--text-primary);
  }
}

/* --- 行项 --- */
.dash-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 0;
  border-bottom: 1px solid var(--border-color-light);
  cursor: pointer;
  transition: background 0.15s;

  &:last-child { border-bottom: none; }
  &:hover { background: var(--bg-hover); border-radius: 6px; margin: 0 -4px; padding-left: 4px; padding-right: 4px; }

  &__icon,
  &__dot {
    width: 34px; height: 34px;
    border-radius: 9px;
    background: #475569;
    color: #fff;
    display: flex; align-items: center; justify-content: center;
    font-size: 13px;
    font-weight: 750;
    flex-shrink: 0;
  }

  &__type {
    width: 28px; height: 28px;
    border-radius: 7px;
    background: var(--bg-subtle);
    color: var(--text-muted);
    display: flex; align-items: center; justify-content: center;
    font-size: 12px;
    font-weight: 800;
    flex-shrink: 0;
  }

  &__info {
    flex: 1; min-width: 0;
    display: flex; flex-direction: column; gap: 2px;

    strong {
      font-size: 14px;
      font-weight: 650;
      color: var(--text-primary);
      letter-spacing: -0.15px;
    }

    span {
      font-size: 12px;
      color: var(--text-muted);
      em { font-style: normal; }
    }
  }

  &--task .el-tag { flex-shrink: 0; }
  &--task .el-tag + .el-tag { margin-left: 2px; }
}

.risk-reason,
.rejected-reason {
  color: #c45656 !important;
}

.pending-summary {
  max-width: 430px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pending-time,
.week-range {
  flex-shrink: 0;
  color: var(--text-muted);
  font-size: 12px;
}

.week-range {
  font-weight: 500;
}

/* 就地处理：通过 / 打回，以及变更审批的跳转提示 */
.dash-row__actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

#dash-pending { container-type: inline-size; }
#dash-pending .dash-row__actions .el-button { margin: 0; }
@container (max-width: 490px) {
  #dash-pending .dash-row { flex-wrap: wrap; gap: 8px; }
  #dash-pending .dash-row__actions { flex-basis: 100%; justify-content: flex-end; flex-wrap: wrap; }
}

.dash-row--acting {
  opacity: 0.6;
}

.dash-panel__footnote {
  margin: 8px 0 0;
  color: var(--text-muted);
  font-size: 12px;
  line-height: 1.6;
}

.dash-row__type--danger {
  color: #c45656;
  background: #fff0f0;
}

.weekly-panel {
  padding-top: 16px;
}

.weekly-metrics {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin-bottom: 14px;
}

.weekly-metric {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px;
  border-radius: 9px;
  background: var(--bg-subtle);

  span {
    color: var(--text-muted);
    font-size: 12px;
  }

  b {
    color: var(--text-primary);
    font-size: 20px;
    font-variant-numeric: tabular-nums;
  }
}

.sprint-efforts {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.sprint-effort {
  padding: 10px 12px;
  border: 1px solid var(--border-color-light);
  border-radius: 9px;
  cursor: pointer;
  transition: border-color 0.15s, background 0.15s;

  &:hover {
    border-color: var(--border-color);
    background: var(--bg-hover);
  }

  &__head,
  &__meta {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
  }

  &__head {
    strong {
      color: var(--text-primary);
      font-size: 13px;
    }

    span {
      color: var(--text-muted);
      font-size: 12px;
    }
  }

  &__meta {
    margin-top: 7px;
    color: var(--text-secondary);
    font-size: 12px;
  }
}

/* --- 动画 --- */
.task-list-enter-active,
.task-list-leave-active { transition: all 0.25s ease; }
.task-list-enter-from { opacity: 0; transform: translateX(12px); }
.task-list-leave-to { opacity: 0; transform: translateX(-12px); }

@media (max-width: 1050px) {
  .dash-stats { grid-template-columns: repeat(2, 1fr); }
  .dash-grid { grid-template-columns: 1fr; }
  .dash-hero { flex-direction: column; align-items: flex-start; gap: 16px; }
  .weekly-metrics { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .pending-time { display: none; }
}
@media (max-width: 650px) {
  .dash-next__hd { flex-wrap: wrap; }
  .dash-stat { padding: 12px; }
  .dash-stat__icon { display: none; }
  .dash-stats { gap: 10px; }
}
</style>
