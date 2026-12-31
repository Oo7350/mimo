<template>
  <div class="board" v-loading="!boardReady && !boardFailed">
    <el-alert v-if="boardFailed" type="error" :closable="false">
      <template #title>看板未能刷新 <el-button link type="primary" @click="fetchBoard">重试</el-button></template>
    </el-alert>
    <!-- 顶部工具栏 -->
    <div class="board__toolbar">
      <div class="board__toolbar-left">
        <el-button class="board__back" aria-label="返回项目概览" @click="$router.push(`/projects/${projectId}`)" text>
          <el-icon><ArrowLeft /></el-icon>
        </el-button>
        <div class="board__project-info">
          <h3 class="board__title">{{ projectName }}</h3>
          <span class="board__subtitle">{{ currentView === 'kanban' ? '拖动卡片改状态 · 长按可拖动' : currentView === 'buglist' ? '按严重程度和状态排查缺陷' : '按故事梳理需求' }}</span>
        </div>
        <div class="segmented-control board__view-switcher">
          <button
            v-for="v in views"
            :key="v.key"
            :class="['segmented-control__item', { 'is-active': currentView === v.key }]"
            @click="currentView = v.key as any"
          >
            <el-icon><component :is="v.icon" /></el-icon>
            {{ v.label }}
          </button>
        </div>
      </div>
      <div class="board__toolbar-right">
        <el-button id="create-task-btn" type="primary" @click="showCreateIssue = true">
          <el-icon><Plus /></el-icon>新建工作项
        </el-button>
        <el-button type="success" plain @click="showAiCreator = true">
          <el-icon><MagicStick /></el-icon>AI 创建
        </el-button>
      </div>
    </div>

    <!-- 筛选栏 -->
    <div v-if="currentView === 'kanban' || currentView === 'buglist'" class="board__filters">
      <el-input
        v-model="searchKeyword"
        placeholder="搜索标题、编号、指派人或标签"
        :prefix-icon="Search"
        clearable
        size="default"
        class="board__search"
      />
      <button class="board__preset-btn" :class="{ 'is-active': mine }" :aria-pressed="mine"
        :disabled="!userStore.username" @click="filterAssignee = mine ? '' : userStore.username">只看我的</button>
      <button class="board__preset-btn" :class="{ 'is-active': moreFilters || extraCount }"
        :aria-expanded="moreFilters" @click="moreFilters = !moreFilters">
        筛选{{ extraCount ? ' · ' + extraCount : '' }}<el-icon :style="{transform: moreFilters ? 'rotate(180deg)' : ''}"><ArrowDown /></el-icon>
      </button>
      <el-button v-if="hasFilters" link type="primary" @click="clearFilters">清空筛选</el-button>
      <div class="board__toolbar-actions">
        <el-button class="board__report-btn" @click="$router.push(`/projects/${projectId}/reports`)">
          <el-icon><Document /></el-icon>报告<span v-if="recentReportCount > 0" class="board__report-badge">{{ recentReportCount }}</span>
        </el-button>
        <el-dropdown trigger="click" @command="handleQuickReport">
          <el-button>
            快捷操作 <el-icon><ArrowDown /></el-icon>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="issue">新建工作项</el-dropdown-item>
              <el-dropdown-item command="daily" divided>生成今日日报</el-dropdown-item>
              <el-dropdown-item command="weekly">生成本周周报</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
      <div v-show="moreFilters" class="board__extra">
        <el-select v-model="filterAssignee" placeholder="指派人" clearable class="board__filter-select" filterable>
          <el-option v-for="a in assigneeOptions" :key="a" :label="a" :value="a" />
        </el-select>
        <el-select v-model="filterPriority" placeholder="优先级" clearable class="board__filter-select board__filter-select--sm">
          <el-option label="最高" value="HIGHEST" />
          <el-option label="高" value="HIGH" />
          <el-option label="中" value="MEDIUM" />
          <el-option label="低" value="LOW" />
          <el-option label="最低" value="LOWEST" />
        </el-select>
        <el-select v-if="showTasks" v-model="swimlaneMode" placeholder="泳道" class="board__filter-select board__filter-select--sm">
          <el-option label="无泳道" value="" />
          <el-option label="按指派人" value="assignee" />
          <el-option label="按史诗" value="epic" />
        </el-select>
        <!--
          管理员快捷入口（v2.19.8）：泳道本来就能按指派人分组，但没人知道那是"看全员任务流"的办法。
          这里给它一个显式开关，管理员点一下就是每人一条泳道。
        -->
        <el-tooltip
          v-if="canSeeTeamFlow && showTasks"
          content="管理员视角：每位成员一条泳道，谁的活在哪个状态一目了然"
          placement="bottom"
        >
          <button
            :class="['board__admin-flow', { 'is-active': swimlaneMode === 'assignee' }]"
            @click="toggleAdminFlow"
          >
            <el-icon><Files /></el-icon>
            全员泳道
          </button>
        </el-tooltip>
      </div>
    </div>

    <!-- Kanban View -->
    <div v-if="currentView === 'kanban'" class="board__kanban">
      <!-- Tab 切换区 -->
      <div class="board__kanban-tabs">
        <button :class="['board__tab', { 'is-active': kanbanTab === 'tasks' }]" @click="switchKanbanTab('tasks')">
          <el-icon><Grid /></el-icon> 工作项          <span class="board__tab-count">{{ taskTotal }}</span>
        </button>
        <button :class="['board__tab', { 'is-active': kanbanTab === 'bugs', 'board__tab--bug': kanbanTab === 'bugs' }]" @click="switchKanbanTab('bugs')">
          <el-icon><WarningFilled /></el-icon> 缺陷
          <span class="board__tab-count">{{ bugTotal }}</span>
        </button>
        <BatchActions :project-id="projectId" :columns="columns" :bugs="!showTasks" :flow="BUG_STATUS_FLOW"
          :items="(showTasks ? orderedColumns : bugColumns).flatMap(filteredIssues)" @refresh="fetchBoard" />
        <el-dropdown v-if="showTasks && orderedColumns.length > 1" trigger="click" @command="jumpColumn">
          <button type="button" class="board__tab">跳到列 <el-icon><ArrowDown /></el-icon></button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item v-for="col in orderedColumns" :key="col.id" :command="col.id">
                {{ col.name }} · {{ filteredIssues(col).length }}
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <button v-if="showTasks" type="button" class="board__tab add-stage" data-test="column-add" @click="openColumnCreate">
          <el-icon><Plus /></el-icon>新建列
        </button>
        <div v-if="showTasks" class="board__type-filters">
          <button
            v-for="t in typeFilters"
            :key="t.value"
            :class="['board__type-btn', { 'is-active': filterType === t.value }, t.class]"
            :aria-pressed="filterType === t.value"
            @click="filterType = filterType === t.value && t.value ? '' : t.value"
          >
            {{ t.label }}
          </button>
        </div>
      </div>

      <!-- 故事 & 任务 区域 -->
      <div v-show="kanbanTab === 'tasks'" ref="taskSection" class="board__section">
        <!--
          列顺序（v2.22.17）：整块列容器交给 vuedraggable，把手只认 `.board__column-header--draggable`。
          为什么把手放列头、而不是给列里每张卡留位置：卡片自己已经有一个 draggable（group=tasks），
          两者靠 handle 区分手势，互不抢。

          触屏（v2.22.22）：列头就是把手，而 `.board__columns` 是 overflow-x: auto —— 手指按在列头上
          一横划，SortableJS 会立刻接管手势（实测：10 次 touchmove 全程带着 `.sortable-chosen`），
          于是**既没滚动看板、也没换列**，一个手势白做。加 `delay` 让触摸先"按住" 120ms 才算拖，
          手指一上来就走 = 交给浏览器原生滚动；`delayOnTouchOnly` 保证鼠标拖拽（含 e2e）不受影响。
        -->
        <draggable
          v-model="orderedColumns"
          item-key="id"
          handle=".board__column-header--draggable"
          :animation="150"
          :delay="120"
          :delay-on-touch-only="true"
          ghost-class="board__column-ghost"
          drag-class="board__column-dragging"
          class="board__columns"
          :data-board-ready="boardReady ? '1' : '0'"
          data-test="columns-sortable"
          @end="onColumnDragEnd"
        >
          <template #item="{ element: col, index: idx }">
          <div
            :key="'task-' + col.id"
            :data-stage="col.id" tabindex="-1" :aria-label="col.name"
            :class="['board__column', { 'column-drop-target': dragOverColumnId === String(col.id) }]"
          >
            <div
              class="board__column-header board__column-header--draggable"
              :style="{ borderTopColor: columnColors[idx] || columnColors[0] }"
              :title="`按住这里拖动「${col.name}」可以调整列的顺序`"
            >
              <el-icon class="board__column-grip" :size="13"><Rank /></el-icon>
              <div class="board__column-title">
                <span class="board__column-dot" :style="{ background: columnColors[idx] || columnColors[0] }" />
                <span class="board__column-name">{{ col.name }}</span>
                <el-tooltip v-if="col.isTerminal" content="终态列：拖进来就算完成（可以有多个终态列）">
                  <span class="board__column-terminal">终态</span>
                </el-tooltip>
                <!-- 没接入工作流（v2.22.28，BUG-203）：以前列头什么都不说，用户只能拖一下被 400 才知道 -->
                <el-tooltip v-if="notInWorkflowTypes(col).length" placement="bottom">
                  <template #content>
                    <div style="max-width: 260px; line-height: 1.6">
                      {{ notInWorkflowTypes(col).length === 1
                        ? `${typeLabel(notInWorkflowTypes(col)[0])}卡进不了这一列、也出不去——这一列不在它的工作流里。`
                        : `${notInWorkflowTypes(col).map(typeLabel).join(' / ')}卡都进不了这一列、也出不去——这一列不在它们的工作流里。` }}
                      去「工作流设计器」给它加个节点和连线，或者把这一列删掉。
                    </div>
                  </template>
                  <span class="board__column-warn" data-test="column-not-in-workflow">
                    <el-icon :size="12"><WarningFilled /></el-icon>
                    未接入{{ notInWorkflowTypes(col).map(typeLabel).join('/') }}工作流
                  </span>
                </el-tooltip>
              </div>
              <div class="board__column-tools">
                <span class="board__column-count">{{ filteredIssues(col).length }}</span>
                <!-- 列顺序的两个按钮（v2.22.19）：拖动只有鼠标和触屏手势，键盘用户够不着。
                     这两个按钮走同一个排序接口，Tab 到、回车即换位。 -->
                <button
                  type="button"
                  class="board__column-move"
                  data-test="column-move-left"
                  :disabled="idx === 0"
                  :aria-label="`把「${col.name}」这一列往左移`"
                  title="把这一列往左移"
                  @click.stop="moveColumn(col, -1)"
                >
                  <el-icon :size="13"><ArrowLeft /></el-icon>
                </button>
                <button
                  type="button"
                  class="board__column-move"
                  data-test="column-move-right"
                  :disabled="idx === orderedColumns.length - 1"
                  :aria-label="`把「${col.name}」这一列往右移`"
                  title="把这一列往右移"
                  @click.stop="moveColumn(col, 1)"
                >
                  <el-icon :size="13"><ArrowRight /></el-icon>
                </button>
                <!-- 列设置（v2.22.16）：以前只能去工作流设计器里勾终态，看板上只有只读小标 -->
                <el-tooltip content="列设置：改名 / 标记为终态列">
                  <button
                    type="button"
                    class="board__column-settings"
                    data-test="column-settings"
                    :aria-label="`设置「${col.name}」这一列`"
                    @click.stop="openColumnSettings(col)"
                  >
                    <el-icon :size="14"><Setting /></el-icon>
                  </button>
                </el-tooltip>
              </div>
            </div>

            <!--
              触屏（v2.22.24）：卡片本身也是把手，而看板/页面是能上下滚的 —— 手指在卡片上
              一划，SortableJS 立刻接管（实测：轻扫 180px 后第 1 张卡被静默挪到了最后一张），
              用户只是想往下翻卡。加 `delay` 让触摸先"按住" 120ms 才算拖，
              一上来就划 = 交给浏览器原生滚动；`delay-on-touch-only` 保证鼠标拖拽（含 e2e）不变。
            -->
            <draggable
              :list="col.issues"
              group="tasks"
              itemKey="id"
              :delay="120"
              :delay-on-touch-only="true"
              ghost-class="issue-card-ghost"
              drag-class="issue-card-dragging"
              :pull="true"
              :put="(to: any, from: any) => !from?.el?.classList?.contains('bug-column-body')"
              @change="(evt: any) => handleDragChange(evt, col.id)"
              :data-drop-id="col.id"
              :move="previewDrop"
              :animation="130"
              filter=".issue-card__actions"
              :prevent-on-filter="false"
              @end="() => dragOverColumnId = null"
              class="board__column-body"
            >
              <template #item="{ element }">
                <div :class="['board__drag-item', { 'is-hidden': !issueMatchesFilter(element) }]">
                  <div v-if="lanes.has(element.id)" class="board__lane">
                    {{ laneLabel(element) }} · {{ lanes.get(element.id) }}
                  </div>
                  <IssueCard
                    :issue="element"
                    :project-id="projectId"
                    @click="openIssue(element)"
                    @edit="openIssue(element)"
                    @complete="quickComplete"
                  />
                </div>
              </template>
            </draggable>

            <!-- 空列占位（v2.22.29，BUG-204）：
                 它**不能**放进 draggable 内部——Sortable 判断"空列表"用的是 `lastChild(list)`，
                 只要列表里有任何子节点（哪怕只是一句"暂无任务"），空列表的投放判定就整条失效，
                 拖过来的卡会静默弹回。所以占位留在列表外，用 CSS 绝对定位压在列表上方
                 （`pointer-events: none`），既看得见"这列是空的"，又不挡投放。 -->
            <div v-if="filteredIssues(col).length === 0" class="board__column-empty">
              <el-icon :size="28"><Box /></el-icon>
              <span>{{ col.issues.length ? '没有匹配的工作项' : '暂无任务' }}</span>
            </div>
          </div>
          </template>

        </draggable>
      </div>

      <!-- 缺陷区域（独立状态列，独占全宽） -->
      <div v-show="kanbanTab === 'bugs'" class="board__section board__section--bug-full">
        <div class="board__columns board__columns--bugs">
          <div
            v-for="bcol in bugColumns"
            :key="bcol.id"
            class="board__column board__column--bug bug-column"
            :class="{ 'column-drop-target': dragOverColumnId === String(bcol.id) }"
          >
            <div class="board__column-header" :style="{ borderTopColor: bcol.color }">
              <span class="board__column-name">{{ bcol.label }}</span>
              <span class="board__column-count">{{ filteredIssues(bcol).length }}</span>
            </div>

            <!-- 缺陷泳道的卡片同理（v2.22.24）：触摸要按住 120ms 才进拖拽，轻扫交给滚动。
                 `:put` 的签名（v2.22.29 量过两种写法）：Sortable 的 `group.put` 是
                 `(to, from, dragEl, evt)`，`from` 是来源列表的 Sortable 实例，列表元素在 `from.el` 上。
                 旧写法 `(evt) => evt?.fromEl?.classList…` 也能用（vuedraggable 传进来的第一个参数
                 就是事件对象，`evt.fromEl` 是当时的来源元素）——**两种写法都用真拖验证过能拖**，
                 这里换成显式签名，只为不依赖"第一个参数恰好是事件"这件事。
                 真缺陷在别处：空泳道的列表只有 45px 高、占位又在列表外面，
                 落在"暂无"那片会静默弹回（BUG-204，见下方 `.board__column-empty` 的注释）。 -->
            <draggable
              :list="bcol.issues"
              group="bugs"
              itemKey="id"
              :delay="120"
              :delay-on-touch-only="true"
              ghost-class="issue-card-ghost"
              drag-class="issue-card-dragging"
              :pull="true"
              :put="(to: any, from: any) => from?.el?.classList?.contains('bug-column-body')"
              @change="(evt: any) => handleBugDragChange(evt, bcol.key)"
              :data-drop-id="bcol.id"
              :move="previewDrop"
              :animation="130"
              filter=".issue-card__actions"
              :prevent-on-filter="false"
              @end="() => dragOverColumnId = null"
              class="board__column-body bug-column-body"
            >
              <template #item="{ element }">
                <div :class="['board__drag-item', { 'is-hidden': !issueMatchesFilter(element) }]">
                  <IssueCard
                    :issue="element"
                    :project-id="projectId"
                    @click="openIssue(element)"
                    @edit="openIssue(element)"
                    @complete="quickComplete"
                  />
                </div>
              </template>
            </draggable>

            <!-- 同任务列：占位在列表外、用绝对定位压在列表上（见上面的注释） -->
            <div v-if="filteredIssues(bcol).length === 0" class="board__column-empty">
              <el-icon :size="20"><Box /></el-icon>
              <span>{{ bcol.issues.length ? '没有匹配的缺陷' : '暂无缺陷' }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 项目概览统计栏（看板底部，关联提醒） -->
    <div v-if="currentView === 'kanban'" class="board__overview">
      <div class="board__overview-stat" @click="$router.push(`/projects/${projectId}/reports`)">
        <span class="board__overview-num">{{ boardStats.total }}</span>
        <span class="board__overview-label">总任务</span>
      </div>
      <div class="board__overview-divider" />
      <div class="board__overview-stat">
        <span class="board__overview-num board__overview-num--todo">{{ boardStats.todo }}</span>
        <span class="board__overview-label">待办</span>
      </div>
      <div class="board__overview-stat">
        <span class="board__overview-num board__overview-num--progress">{{ boardStats.inProgress }}</span>
        <span class="board__overview-label">进行中</span>
      </div>
      <div class="board__overview-stat">
        <span class="board__overview-num board__overview-num--done">{{ boardStats.done }}</span>
        <span class="board__overview-label">已完成</span>
      </div>
      <div class="board__overview-divider" />
      <div class="board__overview-stat">
        <span class="board__overview-num board__overview-num--bug">{{ boardStats.bugs }}</span>
        <span class="board__overview-label">缺陷</span>
      </div>
      <el-button size="small" text type="primary" class="board__overview-link" @click="$router.push(`/projects/${projectId}/reports`)">
        查看报告与数据看板 →
      </el-button>
    </div>

    <!-- Bug Table View -->
    <div v-else-if="currentView === 'buglist'" class="board__alt-view">
      <BugTableView
        :bugs="allBugs.filter(issueMatchesFilter)"
        @select="openIssue"
        @create-bug="showCreateIssue = true"
      />
    </div>

    <!-- Story Map View -->
    <div v-else-if="currentView === 'storymap'" class="board__alt-view">
      <StoryMap />
    </div>

    <AiIssueCreator
      v-model:visible="showAiCreator"
      :project-id="projectId"
      :team-id="teamId"
      @created="onCreated"
    />

    <IssueDetailDialog
      v-model:visible="showCreateIssue"
      :initial-type="createType"
      :project-id="projectId"
      :team-id="teamId"
      :columns="columns"
      @created="onCreated"
    />

    <IssueDetailDialog
      ref="editDialog"
      v-model:visible="showEditIssue"
      :project-id="projectId"
      :team-id="teamId"
      :columns="columns"
      :issue-id="editingIssueId"
      :initial-tab="initialTab"
      mode="edit"
      @updated="fetchBoard"
    />

    <!--
      列设置（v2.22.16）。
      为什么放在看板上：终态这件事的直接使用者就是看板（拖进去算不算完成），
      以前只有工作流设计器能改，用户在看板上看到「终态」小标却改不了它。
      文案上明说「改名不会改变这个标记」—— v2.22.13 之前是按列名猜终态的，
      改名会把整列的口径一起改掉（BUG-171），这件事必须写在用户看得见的地方。
    -->
    <el-dialog
      v-model="showColumnSettings"
      :title="columnForm.mode === 'create' ? '新建列' : '列设置'"
      width="440px"
      append-to-body
      class="column-settings-dialog"
    >
      <div class="column-settings">
        <div class="column-settings__field">
          <label class="column-settings__label" for="column-settings-name">列名</label>
          <el-input
            id="column-settings-name"
            v-model="columnForm.name"
            maxlength="20"
            show-word-limit
            placeholder="例如：进行中 / 待验收 / 已完成"
            data-test="column-name-input"
          />
        </div>

        <div class="column-settings__switch">
          <div class="column-settings__switch-text">
            <div class="column-settings__switch-title">终态列</div>
            <div class="column-settings__switch-hint">
              拖进这一列就算完成（可以有多个终态列）。<strong>改名不会改变这个标记。</strong>
            </div>
          </div>
          <el-switch v-model="columnForm.isTerminal" data-test="column-terminal-switch" />
        </div>

        <div class="column-settings__note">
          <template v-if="columnForm.mode === 'create'">
            新列排在最右边；建好后可以随时改名或改终态。
          </template>
          <template v-else>
            这一列现在有 {{ columnIssueCount }} 张卡片；改成终态后，拖进来的卡片立刻按「完成」统计
            （燃尽图、完成率、验收门禁都跟着变）。
          </template>
        </div>

        <!-- 删除只在"编辑"里出现，且列里还有卡时点不动（后端也会拒，这里先说明白） -->
        <div v-if="columnForm.mode === 'edit'" class="column-settings__danger">
          <el-tooltip
            :disabled="columnIssueCount === 0"
            :content="`这一列还有 ${columnIssueCount} 张卡片，先把它们挪走才能删`"
          >
            <span>
              <el-button
                text
                type="danger"
                :disabled="columnIssueCount > 0"
                data-test="column-delete"
                @click="deleteCurrentColumn"
              >
                删除这一列
              </el-button>
            </span>
          </el-tooltip>
        </div>
      </div>
      <template #footer>
        <el-button @click="showColumnSettings = false">取消</el-button>
        <el-button type="primary" :loading="savingColumn" data-test="column-save" @click="saveColumnSettings">
          保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { abortTourOnNavigate } from '@/composables/useTour'
import { wasReported } from '@/api/request'

import { ref, computed, onMounted, onUnmounted, watch } from "vue"
import { useRoute, useRouter } from "vue-router"
import { useUserStore } from "@/store/user"

import { getBoard, moveIssue, updateColumn, createColumn, deleteColumn, sortColumns } from "@/api/board"
import { getProjectById } from "@/api/project"
import { getAvailableTransitions } from "@/api/workflow"
import { chooseCompletionColumn } from "@/utils/completion"
import { updateIssue } from "@/api/issue"
import { avatarGradient } from "@/utils/color"
import draggable from "vuedraggable"
import { ElMessage, ElMessageBox } from "element-plus"
import IssueDetailDialog from "@/components/issue/IssueDetailDialog.vue"
import AiIssueCreator from "@/components/issue/AiIssueCreator.vue"
import BatchActions from "@/components/issue/BatchActions.vue"
import IssueCard from "@/components/issue/IssueCard.vue"
import BugTableView from "@/components/issue/bug/BugTableView.vue"
import StoryMap from "@/components/issue/story/StoryMap.vue"
import { Search, Grid, List, Connection, Box, Document, WarningFilled, MagicStick, Files, Setting, Plus, Rank, ArrowDown, ArrowLeft, ArrowRight } from "@element-plus/icons-vue"
import { useWebSocket } from "@/composables/useWebSocket"
import { getReports, generateReport } from "@/api/report"

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/**
 * 管理员快捷入口（v2.19.8）：能不能显示「全员泳道」。
 * 只读后端给的 `adminScope`（`userStore.isManager`），和工作台、顶栏同一口径。
 */
const canSeeTeamFlow = computed(() => userStore.isManager)

function toggleAdminFlow() {
  swimlaneMode.value = swimlaneMode.value === 'assignee' ? '' : 'assignee'
}
const projectId = Number(route.params.id)
const projectName = ref("")
const teamId = ref<number>(0)
const columns = ref<any[]>([])
const showCreateIssue = ref(false)
watch(showCreateIssue, (open) => {
  if (open || route.query.create !== '1') return
  const query = { ...route.query }
  delete query.create
  void router.replace({ query, hash: route.hash })
})
const showAiCreator = ref(false)
const showEditIssue = ref(false)
const initialTab = ref<'basic' | 'reviews' | 'governance' | 'comments'>('basic')
watch([showCreateIssue, showEditIssue], ([creating, editing]) => {
  if (creating || editing) abortTourOnNavigate()
})
watch(showEditIssue, open => {
  if (open || !route.query.issue) return
  const query = { ...route.query }
  delete query.issue
  delete query.tab
  void router.replace({ query, hash: route.hash })
})
const editingIssueId = ref<number>(0)
const dragOverColumnId = ref<string | null>(null)
function previewDrop(event: { to: HTMLElement }) {
  dragOverColumnId.value = event.to.dataset.dropId || null
  return true
}
const searchKeyword = ref("")
const filterAssignee = ref("")
const filterPriority = ref("")
const filterType = ref("")
const swimlaneMode = ref<'assignee' | 'epic' | ''>('')
const moreFilters = ref(false)
const currentView = ref<'kanban' | 'buglist' | 'storymap'>('kanban')
const recentReportCount = ref(0)

/**
 * 第一帧看板数据是否已经落地（v2.22.27）。
 *
 * <p>给新手引导用的门槛：`useTour` 的看板主题有一步讲卡片上的计时胶囊、一步讲卡片快捷操作，
 * 锚点都在 `.issue-card-wrapper` 上。数据没到就起引导，这两步会被静默跳过——用户满屏是卡，
 * 引导却只讲 4 步（BUG-185）。以前只能靠"列里有卡片或空态占位"来猜数据到没到，
 * 但那是**猜**：列渲染出来的那一瞬间也可能是空的。现在改成明说：拉完（成功或失败）才置 1。
 */
const boardReady = ref(false)

const columnColors = ['#6366f1', '#f59e0b', '#10b981']

// 缺陷独立状态列表定义（暗色列表，不依赖 DB board_columns）
const BUG_STATUS_FLOW = [
  { key: 'NEW', label: '新建', color: '#94a3b8' },
  { key: 'CONFIRMED', label: '已确认', color: '#3b82f6' },
  { key: 'IN_PROGRESS', label: '处理中', color: '#f59e0b' },
  { key: 'RESOLVED', label: '已解决', color: '#8b5cf6' },
  { key: 'VERIFIED', label: '已验证', color: '#06b6d4' },
  { key: 'CLOSED', label: '已关闭', color: '#10b981' },
]

// 从原始列中提取排除卡片，按 bugStatus 分组到暗色列表
const bugColumns = computed(() => {
  // 收集所有 BUG 类型 issue
  const allBugs: any[] = []
  columns.value.forEach((col: any) => {
    ;(col.issues || []).forEach((i: any) => {
      if (i.type === 'BUG') allBugs.push(i)
    })
  })
  return BUG_STATUS_FLOW.map(def => ({
    ...def,
    id: `bug-${def.key}`,
    issues: allBugs.filter((i: any) => (i.bugStatus || 'NEW') === def.key),
  }))
})

// 故事/任务列（过滤掉 BUG 类型）
const taskColumns = computed(() =>
  columns.value.map((col: any) => ({
    ...col,
    issues: (col.issues || []).filter((i: any) => i.type !== 'BUG'),
  }))
)

// ---- 列顺序（v2.22.17）----
// 拖动改的是这一份本地副本；落库成功后 fetchBoard 会把它重新覆盖成库里的顺序。
// 为什么不直接让 draggable 操作 columns：taskColumns 是 computed（还要过滤掉 BUG），
// 而 computed 是只读的，vuedraggable 需要能就地挪元素。
const taskSection = ref<HTMLElement>()
function jumpColumn(id: number) {
  const column = taskSection.value?.querySelector<HTMLElement>(`[data-stage="${id}"]`)
  column?.scrollIntoView({ block: 'nearest', inline: 'center' })
  column?.focus({ preventScroll: true })
}
const orderedColumns = ref<any[]>([])
watch(taskColumns, (v: any[]) => { orderedColumns.value = v }, { immediate: true })

/**
 * 拖完一列：先把新顺序发给后端，再以库里的顺序重画。
 *
 * <p>顺序没变就什么都不做（SortableJS 的 `@end` 在"拖了但落回原位"时也会触发）。
 * 落库失败就明确说一句并回滚重画——不然界面会停在"看起来改好了、其实没存"的状态，
 * 那正是这个项目一直在修的"界面撒谎"。</p>
 */
async function onColumnDragEnd() {
  await saveColumnOrder(orderedColumns.value.map((c: any) => c.id))
}

/** 把某一列按新的 id 顺序落库；顺序没变就什么都不做。拖动与左右移按钮共用这一条路。 */
async function saveColumnOrder(ids: number[]) {
  const current = taskColumns.value.map((c: any) => c.id)
  if (ids.length === current.length && ids.every((id, i) => id === current[i])) return
  try {
    await sortColumns(ids)
    await fetchBoard()
    ElMessage.success('列顺序已保存')
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || '列顺序没保存成功，已恢复原来的顺序')
    await fetchBoard()
  }
}

/**
 * 用按钮把一列往左/往右挪一位（v2.22.19）。
 *
 * <p>为什么要有这条：列顺序原来只能拖着改，键盘用户和"没有触屏手势"的场景完全够不着。
 * 挪到边界时按钮本身就是 disabled，不会发出"看着能点、点了没反应"的操作。</p>
 */
async function moveColumn(col: any, delta: number) {
  const ids = orderedColumns.value.map((c: any) => c.id)
  const from = ids.indexOf(col.id)
  const to = from + delta
  if (from < 0 || to < 0 || to >= ids.length) return
  const next = ids.slice()
  next.splice(from, 1)
  next.splice(to, 0, col.id)
  await saveColumnOrder(next)
}

// 看板 Tab 切换
const kanbanTab = ref<'tasks' | 'bugs'>('tasks')
const taskTotal = computed(() => orderedColumns.value.reduce((s, c) => s + filteredIssues(c).length, 0))
const bugTotal = computed(() => bugColumns.value.reduce((s, c) => s + filteredIssues(c).length, 0))

function switchKanbanTab(tab: 'tasks' | 'bugs') {
  kanbanTab.value = tab
  filterType.value = ''
}

const views = [
  { key: 'kanban', label: '看板', icon: Grid },
  { key: 'buglist', label: '缺陷列表', icon: List },
  { key: 'storymap', label: '故事地图', icon: Connection },
]

const typeFilters = [
  { value: '', label: '全部', class: '' },
  { value: 'STORY', label: '故事', class: 'board__type-btn--story' },
  { value: 'TASK', label: '任务', class: 'board__type-btn--task' },
]

/**
 * 列没接入的工作项类型（v2.22.28，BUG-203）。
 *
 * <p>后端在列上给 `notInWorkflows`（例如 `["TASK"]`），空数组 = 全都接上了。
 * 以前列头什么都不说：这一列看起来和别的列一样，拖张任务卡进去才被 400 打回来。
 * 缺口只有两种来源——v2.22.26 之前建的老列、以及有人在工作流设计器里把节点删了。</p>
 */
function notInWorkflowTypes(col: any): string[] {
  return Array.isArray(col?.notInWorkflows) ? col.notInWorkflows : []
}

/** 类型枚举 → 中文。界面上不露 STORY/TASK/BUG（同一个词在别处也是这么写的） */
function typeLabel(type: string): string {
  return typeFilters.find((t) => t.value === type)?.label || type
}

const { subscribe: wsSubscribe, connected } = useWebSocket()
const editDialog = ref<InstanceType<typeof IssueDetailDialog> | null>(null)
let refreshTimer: ReturnType<typeof setTimeout> | undefined
watch(connected, online => {
  if (!online) return
  if (boardReady.value) {
    void fetchBoard()
    if (showEditIssue.value) editDialog.value?.syncRemote('RECONNECTED')
  }
})
onUnmounted(() => clearTimeout(refreshTimer))

const assigneeOptions = computed(() => {
  const names = new Set<string>()
  columns.value.forEach((c: any) => c.issues?.forEach((i: any) => {
    if (i.assigneeName) names.add(i.assigneeName)
  }))
  return Array.from(names).sort()
})

const allBugs = computed(() => {
  const bugs: any[] = []
  columns.value.forEach((c: any) => c.issues?.forEach((i: any) => {
    if (i.type === 'BUG') bugs.push(i)
  }))
  return bugs
})

// 看板底部统计（关联报告数据）
const boardStats = computed(() => {
  let total = 0, todo = 0, inProgress = 0, done = 0, bugs = 0
  columns.value.forEach((c: any) => {
    (c.issues || []).forEach((i: any) => {
      total++
      if (i.type === 'BUG') { bugs++ }
      else if (i.status === 'TODO') { todo++ }
      else if (i.status === 'DONE') { done++ }
      else { inProgress++ }
    })
  })
  return { total, todo, inProgress, done, bugs }
})

const issueMatchesFilter = (issue: any) => {
  if (filterAssignee.value && issue.assigneeName !== filterAssignee.value) return false
  if (filterPriority.value && issue.priority !== filterPriority.value) return false
  if (issue.type !== 'BUG' && filterType.value && issue.type !== filterType.value) return false
  if (searchKeyword.value.trim()) {
    const kw = searchKeyword.value.trim().toLowerCase()
    return (
      issue.title?.toLowerCase().includes(kw) ||
      issue.issueKey?.toLowerCase().includes(kw) ||
      issue.assigneeName?.toLowerCase().includes(kw) ||
      (issue.labels || []).some((l: any) => (typeof l === 'string' ? l : l.label)?.toLowerCase().includes(kw))
    )
  }
  return true
}

const filteredIssues = (col: any) =>
  col.issues?.filter((i: any) => issueMatchesFilter(i)) || []

function laneKey(issue: any): string {
  if (swimlaneMode.value === 'assignee') return issue.assigneeName || '未指派'
  if (swimlaneMode.value === 'epic') {
    if (issue.type === 'STORY') return issue.epic || '未分类史诗'
    return '→ 其他类型'
  }
  return ''
}

function laneLabel(issue: any) { return laneKey(issue) }

// 每列一次遍历，筛选隐藏的卡片不占用组标题。
const lanes = computed(() => {
  const headers = new Map<number, number>()
  if (!swimlaneMode.value) return headers
  for (const col of orderedColumns.value) {
    let previous: string | undefined
    let header = 0
    for (const issue of filteredIssues(col)) {
      const key = laneKey(issue)
      if (key !== previous) header = issue.id
      previous = key
      headers.set(header, (headers.get(header) || 0) + 1)
    }
  }
  return headers
})

function sortColumnsByLane() {
  columns.value.forEach((col: any) => {
    col.issues?.sort((a: any, b: any) => laneKey(a).localeCompare(laneKey(b), 'zh'))
  })
}

const showTasks = computed(() => currentView.value === 'kanban' && kanbanTab.value === 'tasks')
const mine = computed(() => !!filterAssignee.value && filterAssignee.value === userStore.username)
const extraCount = computed(() => [filterPriority.value, !mine.value && filterAssignee.value,
  showTasks.value && swimlaneMode.value].filter(Boolean).length)
const hasFilters = computed(() => !!(searchKeyword.value || filterAssignee.value || filterPriority.value ||
  (showTasks.value && filterType.value)))
const createType = computed(() => currentView.value === 'buglist' || (currentView.value === 'kanban' && !showTasks.value)
  ? 'BUG' : showTasks.value && filterType.value === 'STORY' ? 'STORY' : 'TASK')

function clearFilters() {
  searchKeyword.value = ''
  filterAssignee.value = ''
  filterPriority.value = ''
  filterType.value = ''
}

watch(swimlaneMode, (mode) => {
  if (mode) sortColumnsByLane()
  else fetchBoard()
})

function onCreated() { fetchBoard() }

// ---- 列设置（v2.22.16）----
const showColumnSettings = ref(false)
const savingColumn = ref(false)
const columnForm = ref<{
  mode: "create" | "edit"
  id: number
  name: string
  isTerminal: boolean
  originalName: string
  originalTerminal: boolean
}>({
  mode: "edit",
  id: 0,
  name: "",
  isTerminal: false,
  originalName: "",
  originalTerminal: false,
})

/** 这一列里现在有几张卡（弹窗里要说清"改了会影响谁"） */
const columnIssueCount = computed(() => {
  const col = columns.value.find((c: any) => c.id === columnForm.value.id)
  return (col?.issues || []).length
})

function openColumnSettings(col: any) {
  columnForm.value = {
    mode: "edit",
    id: col.id,
    name: col.name || "",
    // 后端字段是 0/1，界面上要的是布尔；缺省按 false（V28 之后库里都是 0/1）
    isTerminal: !!col.isTerminal,
    originalName: col.name || "",
    originalTerminal: !!col.isTerminal,
  }
  showColumnSettings.value = true
}

/** 新建列：默认普通列（不按列名猜终态——那是旧口径，见后端 toTerminalFlag 的注释） */
function openColumnCreate() {
  columnForm.value = {
    mode: "create",
    id: 0,
    name: "",
    isTerminal: false,
    originalName: "",
    originalTerminal: false,
  }
  showColumnSettings.value = true
}

async function deleteCurrentColumn() {
  const form = columnForm.value
  try {
    await ElMessageBox.confirm(
      `删除「${form.name}」这一列？这一列里的卡片必须先挪走（现在 ${columnIssueCount.value} 张）。`,
      "删除列",
      { type: "warning", confirmButtonText: "删除", cancelButtonText: "取消" }
    )
  } catch {
    return // 用户点了取消
  }
  try {
    await deleteColumn(form.id)
    showColumnSettings.value = false
    await fetchBoard()
    ElMessage.success(`「${form.name}」已删除`)
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || "删不掉这一列，请先把卡片挪走")
  }
}

async function saveColumnSettings() {
  const form = columnForm.value
  const name = form.name.trim()
  if (!name) {
    ElMessage.warning("列名不能为空")
    return
  }

  if (form.mode === "create") {
    savingColumn.value = true
    try {
      await createColumn({
        projectId,
        name,
        isTerminal: form.isTerminal,
        sortOrder: columns.value.length,
      })
      showColumnSettings.value = false
      await fetchBoard()
      ElMessage.success(
        form.isTerminal ? `已新建终态列「${name}」：拖进来就算完成` : `已新建列「${name}」`
      )
    } catch (e: any) {
      if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || "新建列没成功，请重试")
    } finally {
      savingColumn.value = false
    }
    return
  }

  // 什么都没改就别打扰后端（也顺手把"点了保存没反应"变成一句人话）
  if (name === form.originalName && form.isTerminal === form.originalTerminal) {
    showColumnSettings.value = false
    ElMessage.info("列设置没有变化")
    return
  }
  savingColumn.value = true
  try {
    await updateColumn({ id: form.id, name, isTerminal: form.isTerminal })
    showColumnSettings.value = false
    await fetchBoard()
    ElMessage.success(
      form.isTerminal === form.originalTerminal
        ? "列名已更新"
        : form.isTerminal
          ? `「${name}」已设为终态列：拖进来就算完成`
          : `「${name}」已取消终态：拖进来不再算完成`
    )
  } catch (e: any) {
    if (!wasReported(e)) ElMessage.error(e?.response?.data?.message || e?.message || "列设置没保存成功，请重试")
  } finally {
    savingColumn.value = false
  }
}

const boardFailed = ref(false)
let boardRequest = 0
async function fetchBoard() {
  const id = ++boardRequest
  boardFailed.value = false
  try {
    const [boardRes, projRes, reportRes] = await Promise.all([
      getBoard(projectId),
      getProjectById(projectId),
      getReports({ projectId }).catch(() => ({ data: [] })),
    ])
    if (id !== boardRequest) return
    columns.value = boardRes.data?.columns || []
    if (swimlaneMode.value) sortColumnsByLane()
    projectName.value = projRes.data?.name || ""
    teamId.value = projRes.data?.teamId || 0
    recentReportCount.value = (reportRes.data || []).filter((r: any) => {
      const d = r.reportDate || ''
      // 近 7 天的报告
      return d >= new Date(Date.now() - 7 * 86400000).toISOString().slice(0, 10)
    }).length
    boardReady.value = true
  } catch (error) {
    if (id === boardRequest) boardFailed.value = true
    if (!wasReported(error)) throw error
  }
}

// 快捷操作：新建工作项 / 生成报告
function handleQuickReport(cmd: string) {
  if (cmd === 'issue') {
    showCreateIssue.value = true
  } else {
    const type = cmd === 'daily' ? 'DAILY' : 'WEEKLY'
    generateReport({ projectId, type })
      .then(() => ElMessage.success(`${type === 'DAILY' ? '日报' : '周报'}已生成`))
      .catch(() => {})
  }
}

function columnToStatus(column: any): string {
  if (column.isTerminal) return 'DONE'
  return /进行|progress/i.test(column.name) ? 'IN_PROGRESS' : 'TODO'
}

/**
 * 被工作流挡住时，查一下这张卡现在还能去哪。
 * ok=true → text 是"还能去的列名"；ok=false → text 是"为什么走不了"（比如这一步归谁负责）
 */
async function whereCanIGo(issue: any): Promise<{ ok: boolean; text: string }> {
  try {
    // 带上 issueId：后端才能算出"验收标准还有几项没勾完"这类前提（v2.22.0）
    const res = await getAvailableTransitions(projectId, issue.type || "TASK", issue.columnId, issue.id)
    const list = res?.data || []
    if (list.length === 0) return { ok: false, text: "没有可去的地方，需要项目管理员调整工作流" }
    // v2.19.6：后端会告诉我们"这一步由谁负责"，被责任人挡住时说清是谁，别让用户反复试
    const allowed = list.filter((t: any) => t.allowed !== false).map((t: any) => t.toColumnName)
    if (allowed.length === 0) {
      const reason = list.find((t: any) => t.reason)?.reason
      return { ok: false, text: reason ? `${reason}，你推不动这一步` : "这些路你现在都走不了" }
    }
    return { ok: true, text: allowed.filter(Boolean).join("、") }
  } catch {
    return { ok: false, text: "" }
  }
}

async function handleDragChange(evt: any, targetColId: number) {  // 跨列拖拽：卡片从其他列进入当前列
  if (evt.added) {
    const issue = evt.added.element
    if (!issue?.id) return
    const targetCol = columns.value.find((c: any) => c.id === targetColId)
    if (!targetCol) return
    const sourceColumnId = issue.columnId
    issue.columnId = targetColId
    issue.status = columnToStatus(targetCol)
    try {
      await moveIssue(
        { issueId: issue.id, targetColumnId: targetColId, sortOrder: evt.added.newIndex ?? 0 },
        async message => {
          if (!/工作流|负责|条件/.test(message)) return message
          const hint = await whereCanIGo({ ...issue, columnId: sourceColumnId })
          if (!hint.text || hint.text === message) return message
          return hint.ok ? message + '。当前可以从这里去：' + hint.text : message + '。' + hint.text
        },
      )
      // 拖动的是过滤后的副本。即使 WebSocket 未连接，切换泳道也要保留新列。
      const source = columns.value.find(c => c.id === sourceColumnId)
      const index = source?.issues?.findIndex((item: any) => item.id === issue.id) ?? -1
      if (columns.value.includes(targetCol) && index >= 0 && !targetCol.issues.some((item: any) => item.id === issue.id)) {
        source.issues.splice(index, 1)
        targetCol.issues.splice(evt.added.newIndex ?? 0, 0, issue)
        if (swimlaneMode.value) sortColumnsByLane()
      }
    } catch (e: any) {
      if (!wasReported(e)) ElMessage.error(e?.message || '移动失败')
      await fetchBoard()
    }
  }

  // 同列内排序：卡片在当前列中改变位置
  else if (evt.moved) {
    const issue = evt.moved.element
    if (!issue?.id) return
    try {
      await moveIssue({ issueId: issue.id, targetColumnId: targetColId, sortOrder: evt.moved.newIndex ?? 0 })
    } catch (e: any) {
      if (!wasReported(e)) ElMessage.error("排序失败，正在恢复...")
      await fetchBoard()
    }
  }
}

function bugStatusToColumn(column: any): string {
  return column.isTerminal ? 'CLOSED' : columnToStatus(column) === 'IN_PROGRESS' ? 'IN_PROGRESS' : 'NEW'
}

// 缺陷在独立状态列间拖拽（更新 bugStatus）
async function handleBugDragChange(evt: any, targetBugStatus: string) {
  if (!evt.added) return
  const issue = evt.added.element
  if (!issue?.id || issue.type !== 'BUG') return
  if (targetBugStatus === 'CLOSED') {
    await quickComplete(issue, true)
    return
  }
  issue.bugStatus = targetBugStatus
  issue.status = 'IN_PROGRESS'
  try {
    await updateIssue({
      id: issue.id,
      bugStatus: targetBugStatus,
      status: 'IN_PROGRESS',
    })
  } catch (e: any) {
    const msg = e?.response?.data?.message || e?.message || "状态更新失败"
    if (!wasReported(e)) ElMessage.error(msg)
    await fetchBoard()
  }
}

async function quickComplete(issue: any, restoreOnCancel = false) {
  try {
    const columnId = await chooseCompletionColumn(issue.id)
    if (columnId == null) {
      if (restoreOnCancel) await fetchBoard()
      return
    }
    await updateIssue({ id: issue.id, status: 'DONE', columnId })
    ElMessage.success(`${issue.issueKey} 已标记完成`)
    await fetchBoard()
  } catch (error) {
    if (!wasReported(error)) ElMessage.error('完成失败，请重试')
    if (restoreOnCancel) await fetchBoard()
  }
}

// A card update does not invalidate project metadata or the reports list.
let lastSync = 0
let syncPending = false
async function refreshIssues() {
  syncPending = true
  const request = ++lastSync
  const initial = boardRequest
  try {
    const response = await getBoard(projectId)
    if (request !== lastSync || initial !== boardRequest) return
    columns.value = response.data?.columns || []
    if (swimlaneMode.value) sortColumnsByLane()
  } catch (error) {
    if (request === lastSync && initial === boardRequest) boardFailed.value = true
    if (!wasReported(error)) throw error
  } finally {
    if (request === lastSync) syncPending = false
  }
}

function handleBoardSync(event: any) {
  if (!event?.type || event.projectId !== projectId) return
  if (event.type === 'ISSUE_CREATED' || event.type === 'ISSUE_MOVED' || event.type === 'ISSUE_DELETED') {
    // If a previous snapshot is still in flight, prevent it from undoing this event.
    if (syncPending) {
      lastSync++
      clearTimeout(refreshTimer)
      refreshTimer = setTimeout(() => void refreshIssues(), 150)
    }
  }
  if (showEditIssue.value && event.issueId === editingIssueId.value) editDialog.value?.syncRemote(event.type)
  switch (event.type) {
    case "ISSUE_UPDATED":
      clearTimeout(refreshTimer)
      refreshTimer = setTimeout(() => void refreshIssues(), 150)
      break
    case "ISSUE_MOVED": {
      let movedIssue: any = null
      for (const col of columns.value) {
        const idx = col.issues?.findIndex((i: any) => i.id === event.issueId)
        if (idx !== undefined && idx >= 0) {
          movedIssue = col.issues.splice(idx, 1)[0]
          break
        }
      }
      if (movedIssue) {
        const targetCol = columns.value.find((c: any) => c.id === event.targetColumnId)
        if (targetCol) {
          movedIssue.columnId = event.targetColumnId
          // BUG 类型同步 bugStatus，其他类型同步 status
          if (movedIssue.type === 'BUG') {
            movedIssue.bugStatus = bugStatusToColumn(targetCol)
            movedIssue.status = columnToStatus(targetCol)
          } else {
            movedIssue.status = columnToStatus(targetCol)
          }
          targetCol.issues?.push(movedIssue)
          if (swimlaneMode.value) sortColumnsByLane()
        }
      }
      break
    }
    case "ISSUE_CREATED": {
      if (event.issue) {
        const col = columns.value.find((c: any) => c.id === event.issue.columnId)
        if (col && !col.issues?.some((i: any) => i.id === event.issueId)) col.issues?.push(event.issue)
      }
      break
    }
    case "ISSUE_DELETED": {
      for (const col of columns.value) {
        const idx = col.issues?.findIndex((i: any) => i.id === event.issueId)
        if (idx !== undefined && idx >= 0) {
          col.issues.splice(idx, 1)
          break
        }
      }
      break
    }
  }
}

function openIssue(issue: any) {
  initialTab.value = 'basic'
  editingIssueId.value = issue.id
  showEditIssue.value = true
}

watch(() => route.query.create, flag => {
  if (boardReady.value && flag === '1') showCreateIssue.value = true
})
function checkDeeplink() {
  if (route.query.create === '1') {
    showCreateIssue.value = true
  }
  const q = route.query.issue
  if (q) {
    const tab = route.query.tab
    initialTab.value = tab === 'governance' || tab === 'reviews' || tab === 'comments' ? tab : 'basic'
    editingIssueId.value = Number(q)
    showEditIssue.value = true
  }
}

onMounted(async () => {
  wsSubscribe(`/topic/board/${projectId}`, handleBoardSync)
  await fetchBoard()
  checkDeeplink()
})
</script>

<style scoped lang="scss">
.board {
  &__toolbar {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 18px;
    gap: 16px;
    flex-wrap: wrap;
  }

  &__toolbar-left {
    display: flex; align-items: center; gap: 12px; flex-wrap: wrap;
  }

  &__toolbar-right { display: flex; align-items: center; gap: 10px; }

  &__report-btn { position: relative;

    .board__report-badge {
      position: absolute; top: -2px; right: -6px;
      min-width: 16px; height: 16px; padding: 0 4px;
      border-radius: 8px;
      background: var(--color-danger, #ef4444);
      color: #fff; font-size: 12px; font-weight: 700;
      line-height: 16px; text-align: center;
    }
  }

  &__back {
    width: 34px; height: 34px;
    border-radius: 9px;
    display: flex; align-items: center; justify-content: center;
    color: var(--text-secondary); transition: all 0.15s;

    &:hover { background: var(--bg-hover); color: var(--text-primary); }
  }

  &__project-info { margin-right: 8px; }
  &__title { font-size: 20px; font-weight: 750; color: var(--text-primary); letter-spacing: -0.4px; line-height: 1.2; }
  &__subtitle { font-size: 12px; color: var(--text-secondary); margin-top: 1px; }
  &__view-switcher { margin-left: 6px; }
  &__toolbar-left, &__project-info { min-width: 0; overflow-wrap: anywhere; }
  &__view-switcher .segmented-control__item { padding-inline: 10px; }
  @media (max-width: 680px) {
    &__view-switcher { margin: 0; width: 100%; flex-wrap: wrap; }
    &__view-switcher .segmented-control__item { flex: 1; justify-content: center; padding-inline: 4px; }
    &__toolbar-left, &__toolbar-right { width: 100%; }
    &__toolbar-right .el-button { flex: 1; margin: 0; }
    &__toolbar-left &__project-info { flex: 1; }
    &__toolbar-left &__title { font-size: 17px; }
    &__toolbar-left &__subtitle { font-size: 12px; }
    & &__overview { flex-wrap: wrap; padding: 12px; gap: 12px; justify-content: space-between; }
    &__overview-divider { display: none; }
    & &__overview-link { margin: 0 auto; }
    & &__kanban-tabs &__type-filters { margin-left: 0; }
  }

  // 筛选栏
  &__filters {
    display: flex; align-items: center; gap: 10px;
    flex-wrap: wrap;
    padding: 12px 18px;
    background: var(--bg-card);
    border: 1px solid var(--border-color);
    border-radius: 11px;
    margin-bottom: 18px;
  }

  &__search { width: 220px; }
  &__filter-select { width: 120px; &--sm { width: 100px; } }
  &__type-filters { display: flex; gap: 6px; }

  &__preset-btn {
    padding: 5px 12px; border-radius: 7px; font-size: 12px; font-weight: 600;
    border: 1px solid var(--border-color);
    background: var(--bg-page); color: var(--text-secondary);
    cursor: pointer; transition: all 0.15s;

    &:hover { border-color: var(--text-muted); color: var(--text-primary); }
    &.is-active {
      background: var(--bg-subtle); border-color: var(--text-muted);
      color: var(--text-primary); font-weight: 700;
    }
  }

  /* 管理员专属：「全员泳道」开关。用金色描边与普通筛选项区分开 */
  &__admin-flow {
    display: inline-flex; align-items: center; gap: 5px;
    padding: 5px 12px; border-radius: 7px; font-size: 12px; font-weight: 700;
    border: 1px solid rgba(180, 83, 9, 0.35);
    background: var(--bg-warning-soft); color: var(--color-warning);
    cursor: pointer; transition: all 0.16s;

    &:hover { border-color: #b45309; transform: translateY(-1px); }

    &:focus-visible {
      outline: 2px solid var(--color-warning);
      outline-offset: 2px;
    }

    &.is-active {
      background: linear-gradient(135deg, #fde68a, #fbbf24 60%, #f59e0b);
      border-color: rgba(180, 83, 9, 0.5);
      color: #7c2d12;
    }
  }

  &__swimlane-header {
    display: flex; align-items: center; gap: 8px;
    padding: 8px 6px 6px; margin-top: 4px;
    font-size: 12px; font-weight: 700;
    color: var(--text-regular);
    border-bottom: 1.5px dashed var(--border-color);
    margin-bottom: 6px;
  }

  &__swimlane-avatar {
    width: 22px; height: 22px; border-radius: 6px;
    display: flex; align-items: center; justify-content: center;
    color: #fff; font-size: 12px; font-weight: 700; flex-shrink: 0;
    background: #f7b955; color: #fff;
  }

  &__swimlane-count {
    margin-left: auto; font-size: 12px; font-weight: 600;
    color: var(--text-secondary);
    background: var(--bg-card); padding: 2px 7px;
    border-radius: 7px; border: 1px solid var(--border-color);
  }

  // 看板列
  &__columns {
    display: flex; gap: 12px; overflow-x: auto;
    min-height: calc(70vh - 80px); padding-bottom: 16px;
    align-items: flex-start;
  }

  &__column {
    flex: 1 0 max(236px, calc((100% - 36px) / 4));
    max-width: 400px;
    background: var(--bg-column);
    border: 1px solid var(--border-color);
    border-radius: 11px;
    display: flex; flex-direction: column;
    max-height: calc(100vh - 210px);
    transition: border-color 0.15s;
    overflow: hidden;
    /* 空列占位是绝对定位压上来的（见 &__column-empty），需要一个定位参照 */
    position: relative;

    &:hover { border-color: rgba(0,0,0,0.12); }
  }

  &__column-header {
    display: flex; justify-content: space-between; align-items: center;
    padding: 14px 16px 10px;
    border-top: 2px solid;
    border-radius: 11px 11px 0 0;
  }

  &__column-title { min-width: 0; display: flex; align-items: center; gap: 8px; }
  &__column-dot { width: 8px; height: 8px; border-radius: 50%; flex-shrink: 0; }
  &__column-name { overflow-wrap: anywhere; font-weight: 700; font-size: 13.5px; color: var(--text-primary); letter-spacing: -0.15px; }
  /* 终态列的小标：告诉用户"拖进来就算完成"，多终态时也能一眼分开（12px 是版面探针的下限） */
  &__column-terminal {
    font-size: 12px; font-weight: 700; line-height: 1; padding: 3px 6px;
    color: #086047; background: rgba(5, 150, 105, 0.1);
    border: 1px solid rgba(5, 150, 105, 0.28); border-radius: 6px;
  }
  /* 没接入工作流的小标（v2.22.28，BUG-203）：不是错误红，是"这里有个坑，点开看怎么补"的琥珀色 */
  &__column-warn {
    display: inline-flex; align-items: center; gap: 3px;
    font-size: 12px; font-weight: 700; line-height: 1; padding: 3px 6px;
    color: #b45309; background: rgba(245, 158, 11, 0.12);
    border: 1px solid rgba(245, 158, 11, 0.32); border-radius: 6px;
    cursor: help;
  }
  /* 列头即把手：拖动改列顺序（v2.22.17）。cursor 也是"这儿能抓"的唯一提示 */
  &__column-header--draggable {
    justify-content: flex-start;
    gap: 8px;
    cursor: grab;
    &:active { cursor: grabbing; }
    .board__column-tools { margin-left: auto; }
  }
  &__column-grip { color: var(--text-muted); flex-shrink: 0; }
  /* 拖动中的列（ghost 是留下的占位） */
  &__column-ghost {
    opacity: 0.4;
    border-style: dashed !important;
    background: var(--bg-hover) !important;
  }
  &__column-dragging { cursor: grabbing; }

  /* 列头右侧工具区：8px 是控件探针的相邻点击目标下限（<8px 算误点风险），别压到 6 */
  &__column-tools { display: flex; align-items: center; gap: 8px; }
  &__column-count {
    font-size: 12px; font-weight: 700; color: var(--text-secondary);
    background: var(--bg-card); padding: 2px 8px;
    font-variant-numeric: tabular-nums;
    border-radius: 8px; border: 1px solid var(--border-color);
  }
  /* 列顺序按钮：28px 是控件探针的点击目标下限，别为了好看压到 22
     （v2.22.19 第一版写的 22px 就是被 `e2e/probe-ui.mjs --gate` 的"过矮"拦下来的） */
  &__column-move {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 28px;
    height: 28px;
    padding: 0;
    border: none;
    border-radius: 6px;
    background: transparent;
    color: var(--text-secondary);
    cursor: pointer;
    transition: background-color 0.15s ease, color 0.15s ease;

    &:hover:not(:disabled) {
      color: var(--color-primary);
      background: var(--bg-hover);
    }

    &:disabled {
      opacity: 0.35;
      cursor: not-allowed;
    }
  }

  &__column-settings {
    width: 28px; height: 28px;
    display: inline-flex; align-items: center; justify-content: center;
    border: 1px solid transparent; border-radius: 7px;
    background: transparent; color: var(--text-secondary);
    cursor: pointer; transition: all 0.15s;
    &:hover { background: var(--bg-hover); color: var(--text-primary); border-color: var(--border-color); }
    &:focus-visible { outline: 2px solid var(--color-primary); outline-offset: 1px; }
  }

  &__column-body { flex: 1; overflow-y: auto; padding: 0 12px 12px; min-height: 120px; }

  &__column-empty {
    /* 绝对定位压在列表上方（v2.22.29，BUG-204）：
       - 留在列表外，才不会破坏 Sortable 的"空列表可投放"判定（它只看 lastChild）；
       - `pointer-events: none`，用户拖卡过来时指针穿过去落在列表上，整条泳道/整列都能放。 */
    position: absolute; left: 12px; right: 12px; bottom: 12px;
    pointer-events: none;
    display: flex; flex-direction: column; align-items: center; gap: 8px;
    padding: 30px 16px; color: var(--text-secondary); font-size: 12.5px;
    .el-icon { opacity: 0.4; }
  }

  &__alt-view {
    background: var(--bg-card);
    border: 1px solid var(--border-color);
    border-radius: 11px; padding: 18px;
  }

  &__column.column-drop-target {
    outline: 2px solid var(--color-primary);
    outline-offset: -2px;
    background: var(--color-primary-lighter);
  }
  &__lane { padding: 6px 2px 8px; color: var(--text-secondary); font-weight: 600; font-size: 12px; }
  &__extra { display:flex; flex-wrap:wrap; gap:10px; flex:1 0 100%; border-top:1px solid var(--border-color); padding-top:12px; }
  &__kanban-tabs { flex-wrap:wrap; }
  &__kanban-tabs &__type-filters { margin-left:auto; }
  &__filters &__search { flex:1 1 230px; min-width:0; }

  // Tab 切换
  &__kanban-tabs { display: flex; gap: 5px; margin-bottom: 18px; padding: 0 2px; }

  &__tab {
    display: flex; align-items: center; gap: 6px;
    padding: 8px 20px;
    border: 1px solid var(--border-color);
    border-radius: 9px;
    background: transparent;
    font-size: 13px; font-weight: 600;
    color: var(--text-secondary);
    cursor: pointer; transition: all 0.15s;

    &:hover { background: var(--bg-hover); color: var(--text-primary); }
    &.is-active { background: var(--color-primary-solid); color: #fff; border-color: var(--color-primary-solid); font-weight: 700; }
    &--bug.is-active { background: var(--color-danger); border-color: var(--color-danger); }
  }

  &__tab-count { font-size: 12px; opacity: 0.75; font-weight: 650; }

  // 缺陷全宽
  &__section--bug-full .board__columns--bugs {
    gap: 12px;
    .board__column {
      flex: 0 0 calc((100% - 60px) / 6); min-width: 226px;
      max-height: calc(100vh - 260px);
      .board__column-header { padding: 10px 12px 8px; border-top-width: 2px; }
      .board__column-name { font-size: 12.5px; }
      /* 别把投放区压扁（v2.22.29，BUG-204）：45px 高的列表，用户把卡拖到泳道中下部
         就落在列表外面，卡片静默弹回。120px 让整条泳道的可视区域基本都在投放区内。 */
      .board__column-body { padding: 0 8px 8px; min-height: 120px; }
      .board__column-empty { padding: 18px 8px; font-size: 12px; }
    }
  }

  &__drag-item.is-hidden { visibility: hidden; height: 0; overflow: hidden; padding: 0 !important; margin: 0 !important; pointer-events: none; }

  // 底部概览
  &__overview {
    display: flex; align-items: center; gap: 20px;
    margin-top: 18px; padding: 14px 22px;
    background: var(--bg-card);
    border: 1px solid var(--border-color);
    border-radius: 11px;
  }

  &__overview-stat {
    display: flex; flex-direction: column; align-items: center; gap: 2px; cursor: default;
    &:first-of-type:hover .board__overview-num { color: var(--text-primary); }
  }

  &__overview-num {
    font-size: 24px; font-weight: 800; color: var(--text-primary);
    line-height: 1; letter-spacing: -0.8px; transition: color 0.15s;
    &--todo { color: var(--text-muted); }
    &--progress { color: #d97706; }
    &--done { color: #059669; }
    &--bug { color: #dc2626; }
  }

  &__overview-label { font-size: 12px; color: var(--text-muted); font-weight: 550; }
  &__overview-divider { width: 1px; height: 28px; background: var(--border-color); flex-shrink: 0; }
  &__overview-link { margin-left: auto; font-weight: 700; font-size: 12.5px; }
}

// 拖拽
:global(.issue-card-ghost) {
  opacity: 0.35;
  background: var(--bg-hover) !important;
  border: 2px dashed var(--border-color) !important;
  border-radius: var(--border-radius-md) !important;
}
:global(.issue-card-dragging) { opacity: 0.35 !important; transform: scale(0.98); }

/* ══════════════════════════════════════════════════════════════════
   筛选条与 tab（v2.22.5 补上，之前**一条样式都没有**）

   问题很具体：`.board__presets` / `.board__preset-btn` / `.board__type-filters` /
   `.board__type-btn` / `.board__kanban-tabs` / `.board__tab` / `.board__toolbar-actions`
   这些类在模板里只用 `:class` 拼出来，全仓库没有一条 CSS 命中它们，
   于是这几个按钮一直是**浏览器原生按钮**：灰色 3D 斜面、UA 默认 13.33px 字、
   上下内边距 1px（整排高度不到 24px）、彼此间距靠 HTML 换行产生的空白（4~6px 不等）。
   这就是"按钮丑"和"按钮间隙过小"最直接的来源。

   现在统一成"chip"：28px 高、8px 间距、1px 描边、选中态用品牌色淡底；
   tab 用胶囊形，和 chip 区分开层级。所有数值走 token，别再各自手写。
   ══════════════════════════════════════════════════════════════════ */
.board__filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2);
  margin-bottom: var(--space-4);
}

.board__search { width: 260px; }
.board__filter-select { width: 132px; }
.board__filter-select--sm { width: 110px; }

.board__type-filters,
.board__kanban-tabs,
.board__toolbar-actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.board__toolbar-actions {
  margin-left: auto;
  gap: var(--space-2);
}

/* 共用的 chip 外形：preset / type / tab / 全员泳道 都套这一套 */
.board__preset-btn,
.board__type-btn,
.board__kanban-tabs :deep(.board__tab),
.board__admin-flow {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: var(--control-h-sm);
  padding: 0 12px;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-sm);
  background: var(--bg-card);
  color: var(--text-regular);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  line-height: 1;
  white-space: nowrap;
  cursor: pointer;
  transition: background-color 0.15s, border-color 0.15s, color 0.15s;

  &:hover {
    background: var(--bg-hover);
    border-color: var(--border-color);
    color: var(--text-primary);
  }

  &:active { transform: translateY(1px); }

  &:focus-visible {
    outline: none;
    box-shadow: var(--focus-ring);
  }
}

/* tab 用胶囊形 + 更宽的内边距，和筛选 chip 区分层级 */
.board__kanban-tabs :deep(.board__tab) {
  height: var(--control-h);
  padding: 0 14px;
  border-radius: var(--radius-pill);
  font-size: 13px;
}

/* 选中态：淡品牌底 + 品牌描边。不再用"只改字重"表示选中（对比度太低看不出来） */
.board__preset-btn.is-active,
.board__tab.is-active,
.board__admin-flow.is-active {
  background: var(--bg-subtle);
  border-color: var(--color-primary-light);
  color: var(--color-primary);
}

.board__type-btn.is-active {
  background: var(--color-primary-solid);
  border-color: var(--color-primary-solid);
  color: #fff;
}

/* 类型色只作标记，保持按钮文字对比度一致。 */
.board__type-btn--story { --type-dot: var(--type-story); }
.board__type-btn--task { --type-dot: var(--type-task); }
.board__type-btn--bug { --type-dot: var(--type-bug); }
.board__type-btn[class*="board__type-btn--"]::before {
  content: "";
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--type-dot);
}
.board__type-btn.is-active::before {
  background: currentColor;
}

/* tab 上的计数：等宽数字，避免数字变化时按钮宽度跳动 */
.board__tab-count {
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  opacity: 0.75;
}

/* 列设置弹窗（v2.22.16）：挂在 body 上，所以不能用上面的嵌套类名，单独写 */
.column-settings-dialog .column-settings {
  display: flex; flex-direction: column; gap: 16px;
}

.column-settings-dialog .column-settings__field {
  display: flex; flex-direction: column; gap: 6px;
}

.column-settings-dialog .column-settings__label {
  font-size: 13px; font-weight: 600; color: var(--text-regular);
}

.column-settings-dialog .column-settings__switch {
  display: flex; align-items: flex-start; justify-content: space-between; gap: 14px;
  padding: 12px 14px;
  background: var(--bg-subtle);
  border: 1px solid var(--border-light);
  border-radius: 10px;
}

.column-settings-dialog .column-settings__switch-text {
  flex: 1; min-width: 0;
}

.column-settings-dialog .column-settings__switch-title {
  font-size: 13px; font-weight: 650; color: var(--text-primary);
}

.column-settings-dialog .column-settings__switch-hint {
  margin-top: 4px;
  font-size: 12px; line-height: 1.6; color: var(--text-secondary);
}

.column-settings-dialog .column-settings__danger {
  display: flex; justify-content: flex-start;
  padding-top: 4px;
  border-top: 1px dashed var(--border-light);
}

.column-settings-dialog .column-settings__note {
  font-size: 12px; line-height: 1.7; color: var(--text-muted);
}

.board__kanban { container-type:inline-size }
.board__column:focus { outline:2px solid var(--el-color-primary); outline-offset:-2px }
.board .add-stage { border-style:dashed; color:var(--el-color-primary) }
.board__columns { scrollbar-width:thin; scrollbar-color:var(--el-color-primary-light-5) transparent }
@container (min-width: 732px) and (max-width: 979px) {
  .board__columns:not(.board__columns--bugs) .board__column { flex-basis:calc((100% - 24px) / 3) }
  .board__column-body { padding-inline:8px }
}
@container (min-width: 484px) and (max-width: 731px) {
  .board__columns:not(.board__columns--bugs) .board__column { flex-basis:calc((100% - 12px) / 2) }
}
@container (max-width: 483px) {
  .board__kanban-tabs { flex-wrap:wrap }
  .board__type-filters { margin-left:0 }
  .board__columns:not(.board__columns--bugs) .board__column { flex-basis:max(236px, 90%) }
}
</style>
