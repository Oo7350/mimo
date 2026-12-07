<template>
  <div
    class="issue-card-wrapper"
    @click="$emit('click', issue)"
    @mouseenter="hovering = true"
    @mouseleave="hovering = false"
  >
    <StoryCard v-if="issue.type === 'STORY'" :issue="issue" />
    <BugCard v-else-if="issue.type === 'BUG'" :issue="issue" />
    <TaskCard v-else :issue="issue" />

    <!-- 进行中计时：只要任务停在「进行中」列就一直走 -->
    <el-tooltip :content="timerTooltip" placement="left" :show-after="300">
      <div v-if="isRunning || elapsedSeconds > 0" :class="['issue-card__timer', { 'is-running': isRunning }]">
        <el-icon :size="11"><Timer /></el-icon>
        <span>{{ timerDisplay }}</span>
      </div>
    </el-tooltip>

    <!-- Hover 快捷操作 -->
    <Transition name="actions-fade">
      <div v-if="hovering" class="issue-card__actions" @click.stop @mousedown.stop>
        <!-- 「这一步能推到哪 / 缺什么」（v2.22.19）：以前只有拖过去被拦下才知道，
             规则写在设计器里、拦的理由藏在拖拽失败里，看板上没有任何预告 -->
        <el-popover placement="right" :width="300" trigger="click" @show="loadRoute">
          <template #reference>
            <button
              class="issue-card__action issue-card__action--route"
              data-test="card-route"
              title="这一步能推到哪"
              aria-label="这一步能推到哪"
              @click.stop
            >
              <el-icon :size="14"><Guide /></el-icon>
            </button>
          </template>
          <div class="route-panel" data-test="card-route-panel">
            <div class="route-panel__title">这一步能推到哪</div>
            <div v-if="routeLoading" class="route-panel__hint">正在算…</div>
            <template v-else-if="routeItems.length">
              <div
                v-for="item in routeItems"
                :key="item.toColumnId"
                :class="['route-panel__row', { 'is-blocked': !item.allowed }]"
                :data-allowed="item.allowed ? '1' : '0'"
              >
                <span class="route-panel__mark">{{ item.allowed ? '✓' : '✗' }}</span>
                <span class="route-panel__text">
                  <template v-if="item.allowed">可以推到「{{ item.toColumnName }}」</template>
                  <template v-else>推不到「{{ item.toColumnName }}」：{{ item.reason || '条件不满足' }}</template>
                </span>
              </div>
              <div class="route-panel__foot">带「✗」的只能等条件补齐；具体规则在项目 →「工作流」里</div>
            </template>
            <div v-else class="route-panel__hint">{{ routeEmptyText }}</div>
          </div>
        </el-popover>
        <el-tooltip v-if="!isDone" content="标记完成" placement="top">
          <button class="issue-card__action issue-card__action--done" @click.stop="$emit('complete', issue)">
            <el-icon :size="14"><Check /></el-icon>
          </button>
        </el-tooltip>
        <el-tooltip content="编辑" placement="top">
          <button class="issue-card__action" @click.stop="$emit('edit', issue)">
            <el-icon :size="14"><EditPen /></el-icon>
          </button>
        </el-tooltip>
      </div>
    </Transition>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import type { IssueCard } from '@/types'
import StoryCard from './story/StoryCard.vue'
import BugCard from './bug/BugCard.vue'
import TaskCard from './task/TaskCard.vue'
import { EditPen, Check, Timer, Guide } from '@element-plus/icons-vue'
import { useIssueTimer } from '@/composables/useIssueTimer'
import { getAvailableTransitions } from '@/api/workflow'

const props = defineProps<{ issue: IssueCard; projectId?: number }>()
defineEmits<{
  click: [issue: IssueCard]
  edit: [issue: IssueCard]
  complete: [issue: IssueCard]
}>()

// ===== 「这一步能推到哪 / 缺什么」（v2.22.19） =====
// 后端 /workflow/transitions 本来就逐条给了 allowed + reason（含"验收标准还差几项"这类），
// 以前只有拖拽被拦下时前端才调它；现在点卡片上那个路牌就能先看一眼。
type RouteItem = { toColumnId: number; toColumnName: string; allowed: boolean; reason?: string }
const routeItems = ref<RouteItem[]>([])
/** 初值是 true：第一帧还没有答案，此时说"没有配下一步"就是撒谎（这轮 e2e 就是这么抓到它的） */
const routeLoading = ref(true)
const routeFailed = ref(false)
/** 缓存键：同一个 id + 同一列才算"同一份规则"，卡片换列后要重新算 */
let routeLoadedFor = ''

const routeEmptyText = computed(() => {
  if (routeFailed.value) return '算不出来（接口报错），稍后再试'
  return '这一步没有配下一步 —— 需要项目管理员在「工作流」里连线'
})

async function loadRoute() {
  const key = `${props.issue.id}:${props.issue.columnId}`
  if (routeLoadedFor === key) {
    routeLoading.value = false
    return
  }
  const projectId = props.projectId ?? props.issue.projectId
  if (!projectId) {
    routeFailed.value = true
    routeItems.value = []
    return
  }
  routeLoading.value = true
  routeFailed.value = false
  try {
    const res = await getAvailableTransitions(
      projectId,
      props.issue.type || 'TASK',
      props.issue.columnId,
      props.issue.id
    )
    routeItems.value = (res?.data || []) as RouteItem[]
    routeLoadedFor = key
  } catch {
    routeFailed.value = true
    routeItems.value = []
  } finally {
    routeLoading.value = false
  }
}

// 进行中自动计时（v2.16.0）
const {
  isRunning,
  elapsedSeconds,
  display: timerDisplay,
  tooltip: timerTooltip,
} = useIssueTimer(() => props.issue)

// BUG 类型用 bugStatus 判断，其他类型用 status 判断
const isDone = computed(() => {
  if (props.issue.type === 'BUG') return props.issue.bugStatus === 'CLOSED'
  return props.issue.status === 'DONE'
})

const hovering = ref(false)
</script>

<style scoped lang="scss">
/* 进行中计时徽标：右下角小胶囊，等宽数字避免秒数跳动时抖动 */
.issue-card__timer {
  position: absolute;
  right: 8px;
  bottom: 6px;
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 1px 6px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.02em;
  color: var(--text-secondary);
  background: var(--bg-hover);
  pointer-events: none;
  z-index: 2;

  &.is-running {
    color: var(--color-primary);
    background: var(--color-primary-lighter);

    .el-icon {
      animation: issue-timer-blink 1.6s ease-in-out infinite;
    }
  }
}

@keyframes issue-timer-blink {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.35; }
}

.issue-card-wrapper {
  position: relative;
  margin-bottom: 10px;
  border-radius: var(--border-radius-md);
  transition: all 0.3s cubic-bezier(0.34, 1.56, 0.64, 1);

  &:hover {
    transform: translateY(-3px) scale(1.01);
    box-shadow: 0 8px 28px rgba(0, 0, 0, 0.1), 0 2px 6px rgba(79, 70, 229, 0.06);
  }
}

.issue-card__actions {
  position: absolute;
  top: 8px;
  right: 8px;
  display: flex;
  gap: 5px;
  z-index: 10;
}

.issue-card__action {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: none;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  box-shadow:
    0 4px 14px rgba(0, 0, 0, 0.12),
    0 1px 3px rgba(0, 0, 0, 0.06);
  cursor: pointer;
  color: var(--text-secondary);
  transition: all 0.25s cubic-bezier(0.34, 1.56, 0.64, 1);

  &:hover {
    color: var(--color-primary);
    transform: scale(1.15) rotate(-5deg);
    box-shadow: 0 6px 18px rgba(79, 70, 229, 0.25);
  }

  &--done:hover {
    color: var(--color-success);
    box-shadow: 0 6px 18px rgba(16, 185, 129, 0.25);
  }

  &--danger:hover {
    color: var(--color-danger, #ef4444);
  }
}

.actions-fade-enter-active,
.actions-fade-leave-active {
  transition: opacity 0.2s ease, transform 0.25s cubic-bezier(0.34, 1.56, 0.64, 1) ease;
}
.actions-fade-enter-from,
.actions-fade-leave-to {
  opacity: 0;
  transform: translateY(-6px) scale(0.85);
}

/* 「这一步能推到哪」面板（v2.22.19） */
.issue-card__action--route:hover {
  color: var(--color-warning, #f59e0b);
}

.route-panel {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.route-panel__title {
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.02em;
  color: var(--text-primary);
}

.route-panel__row {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-regular);

  &.is-blocked {
    color: var(--text-secondary);
  }
}

.route-panel__mark {
  flex: none;
  width: 14px;
  text-align: center;
  font-weight: 700;
}

.route-panel__text {
  flex: 1;
  word-break: break-word;
}

.route-panel__hint {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.route-panel__foot {
  margin-top: 2px;
  padding-top: 6px;
  border-top: 1px solid var(--border-color-light);
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
}
</style>
