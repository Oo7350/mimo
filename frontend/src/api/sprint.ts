import request from "./request";

export interface SprintVO {
  id: number
  name: string
  goal?: string
  startDate: string
  endDate: string
  isActive: boolean
  status: string
  totalIssues?: number
  completedIssues?: number
  createdAt: string
}

export type SprintHealthLevel = 'HEALTHY' | 'WATCH' | 'AT_RISK'

export interface ForecastIssue {
  id: number
  issueKey: string
  title: string
}

export interface ForecastItem extends ForecastIssue {
  version: number
  priority: string
  storyPoints?: number | null
  assigneeId?: number | null
  assigneeName?: string | null
  dueDate?: string | null
  blockers: ForecastIssue[]
}

export function adjustSprintItem(sprintId: number, item: ForecastItem, reason: string,
  target: { assigneeId: number } | { targetSprintId: number }, reportInline: (message: string) => void) {
  return request.post<{ status: 'PENDING' | 'APPLIED', requestId?: number }>(
    '/sprints/' + sprintId + '/adjustments', {
      issueId: item.id, version: item.version, previousAssigneeId: item.assigneeId ?? null, reason, ...target,
    }, { reportInline })
}

export interface SprintForecast {
  status: 'PLANNING' | 'CLOSED' | 'EMPTY' | 'COMPLETE' | 'INSUFFICIENT' | 'PROJECTED' | 'OVERDUE'
  projectedFinish?: string | null
  dailyPace?: number | null
  requiredPace?: number | null
  unestimatedCount: number
  items: ForecastItem[]
}

export function delayMetric(health: SprintHealthVO) {
  const status = health.forecast?.status
  const days = health.estimatedDelayDays + ' 天'
  if (status === 'OVERDUE') return { label: '已超期', value: days }
  if (!status || status === 'PROJECTED') return { label: '预计延期', value: days }
  const labels = { PLANNING: '未开始', CLOSED: '已结束', EMPTY: '无工作项', COMPLETE: '已完成', INSUFFICIENT: '待估算' }
  return { label: '交付预测', value: labels[status] }
}

export interface SprintHealthVO {
  sprintId: number
  sprintName: string
  projectId: number
  projectName?: string
  sprintStatus: string
  startDate: string
  endDate: string
  calculatedDate: string
  totalDays: number
  elapsedDays: number
  remainingDays: number
  timeProgress: number
  workProgress: number
  progressGap: number
  totalIssues: number
  completedIssues: number
  totalStoryPoints: number
  completedStoryPoints: number
  remainingStoryPoints: number
  trackingBasis: 'STORY_POINTS' | 'ISSUE_COUNT'
  overdueCount: number
  blockedCount: number
  pendingReviewCount: number
  forecast?: SprintForecast
  estimatedDelayDays: number
  healthScore: number
  healthLevel: SprintHealthLevel
  riskReasons: string[]
  suggestions: string[]
  calculatedAt: string
}

export interface SprintHealthAiSummaryVO {
  summary: string
  aiAvailable: boolean
  provider?: string
  deterministicSuggestions: string[]
}

export interface SprintPlanCandidate {
  id: number
  issueKey: string
  title: string
  type: string
  priority: string
  status: string
  storyPoints?: number
  dueDate?: string
  blocked: boolean
  dependencyIssueKeys: string[]
}

export interface SprintPlanTask {
  id: number
  issueKey: string
  title: string
  type: string
  priority: string
  storyPoints?: number
  dueDate?: string
  blocked: boolean
  reason: string
}

export interface SprintPlanVO {
  projectId: number
  sprintId?: number
  sprintName?: string
  capacityPoints: number
  historicalVelocity: number
  availablePoints: number
  totalRecommendedPoints: number
  aiAvailable: boolean
  summary: string
  /** 候选为空时的原因（v2.22.1）：NO_ISSUES / ALL_DONE / ALL_SCHEDULED / NOTHING_PLANNABLE；有候选时为 null */
  emptyReason?: string | null
  risks: string[]
  candidates: SprintPlanCandidate[]
  recommendedTasks: SprintPlanTask[]
  generatedAt: string
}

export interface SprintPlanApplyResult {
  sprintId: number
  appliedCount: number
  totalStoryPoints: number
  appliedIssueIds: number[]
}

export function getSprints(projectId: number) {
  return request.get(`/sprints/project/${projectId}`);
}

export function getSprintById(id: number) {
  return request.get(`/sprints/${id}`);
}

export function getBurndown(sprintId: number) {
  return request.get(`/sprints/${sprintId}/burndown`);
}

export function getSprintStats(sprintId: number) {
  return request.get(`/sprints/${sprintId}/stats`);
}

export function getSprintHealth(sprintId: number) {
  return request.get<SprintHealthVO>(`/sprints/${sprintId}/health`)
}

export function getSprintHealthAiSummary(sprintId: number) {
  return request.post<SprintHealthAiSummaryVO>(`/sprints/${sprintId}/health/ai-summary`)
}

export function suggestSprintPlan(data: {
  projectId: number
  sprintId: number
  capacityPoints?: number
}) {
  return request.post<SprintPlanVO>('/ai/suggest-sprint-plan', data)
}

export function applySprintPlan(sprintId: number, issueIds: number[]) {
  return request.post<SprintPlanApplyResult>(`/sprints/${sprintId}/apply-plan`, { issueIds })
}

export function createSprint(data: { projectId: number; name: string; startDate: string; endDate: string; goal?: string }) {
  return request.post("/sprints", data);
}

export function startSprint(id: number) {
  return request.put(`/sprints/${id}/start`);
}

/** 完成迭代时的去向（v2.22.40）：不传 = 退回 Backlog */
export type SprintMoveTo = 'BACKLOG' | 'NEXT' | 'TARGET' | 'KEEP'

export interface CompleteSprintResult {
  sprintId: number
  sprintName: string
  /** 完成时还没做完的（判据同看板：没进终态列） */
  openIssueCount: number
  doneIssueCount: number
  movedIssueCount: number
  keptIssueCount: number
  movedTo: string
  targetSprintId?: number
  targetSprintName?: string
  snapshotId?: number
}

/** 点「完成」之前的预检：还有几个没做完、有没有下一个迭代能接 */
export interface SprintClosingPreview {
  sprintId: number
  sprintName: string
  openIssueCount: number
  doneIssueCount: number
  nextSprintId?: number
  nextSprintName?: string
}

export function getClosingPreview(id: number) {
  return request.get<SprintClosingPreview>(`/sprints/${id}/closing-preview`)
}

/**
 * 完成迭代（v2.22.40，BUG-234）。
 *
 * 以前这一步只翻状态位、什么都不回报，未完成的工作项**继续挂在已结束的迭代上** ——
 * 而界面那句确认框写着「完成后未完成的任务将回退到 Backlog」，是句假话。
 * 现在必须选一个去向（不传按 BACKLOG），接口回报真实条数。
 */
export function completeSprint(
  id: number,
  payload?: { moveTo?: SprintMoveTo; targetSprintId?: number }
) {
  return request.put<CompleteSprintResult>(`/sprints/${id}/complete`, payload ?? {})
}

export function quickStartSprint(projectId: number) {
  return request.post(`/sprints/quick/${projectId}`);
}

/**
 * 删除迭代（v2.22.36）。以前没有这个动作 —— 建错了的迭代只能一直挂着。
 * 不带 force 时，里面有工作项会被 409 挡住并返回真实数量；带 force 才把工作项退回 Backlog。
 */
export function deleteSprint(id: number, force = false) {
  return request.delete(`/sprints/${id}`, { params: { force } })
}

export function takeSnapshot(sprintId: number, data?: { doneIssues?: number; remainingIssues?: number }) {
  return request.post(`/sprints/${sprintId}/snapshot`, data || {});
}

export function completeMigration(sprintId: number) {
  return request.put(`/sprints/${sprintId}/complete-migration`);
}

export function addToSprint(issueId: number, sprintId: number) {
  return request.put(`/sprints/${issueId}/add-to-sprint/${sprintId}`);
}
