/** v2.22.43：VOIDED = 作废（既不是撤回，也不是驳回）—— 把被它焊住的那张卡解开 */
export type GovernanceStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN' | 'VOIDED'

export interface FieldDiff {
  field: string
  before: unknown
  after: unknown
}

export interface IssueVersion {
  id: number
  issueId: number
  versionNo: number
  snapshot: Record<string, unknown>
  changeSummary?: string
  source: string
  operatorId: number
  operatorName?: string
  createdAt: string
}

export interface IssueChangeRequest {
  id: number
  issueId: number
  issueKey: string
  issueTitle: string
  /** v2.22.36：跨项目的「我的申请」要显示它属于哪个项目 */
  projectId?: number
  projectName?: string
  baseVersion: number
  currentVersion: number
  proposedChanges: Record<string, unknown>
  diffs: FieldDiff[]
  changeReason: string
  status: GovernanceStatus
  applicantId: number
  applicantName?: string
  reviewerId?: number
  reviewerName?: string
  reviewNote?: string
  reviewedAt?: string
  createdAt: string
  versionConflict: boolean

  // ── v2.22.43：这几个字段由后端算，界面照抄 ──
  // 以前卡片上对**所有人**都显示「撤回 / 通过 / 驳回」，点下去才知道 403 —— 界面在撒谎。
  canApprove?: boolean
  canWithdraw?: boolean
  canVoid?: boolean
  /** 申请人账号还能不能登录（停用/删除之后为 false） */
  applicantActive?: boolean
  /** 这条申请现在谁会管；没人能审时这里会明说 */
  reviewerHint?: string | null
}

export interface IssueReview {
  id: number
  issueId: number
  roundNo: number
  submitterId: number
  submitterName?: string
  completionNote?: string
  evidenceUrls: string[]
  status: GovernanceStatus
  reviewerId?: number
  reviewerName?: string
  reviewNote?: string
  submittedAt: string
  reviewedAt?: string
}

export type ImpactRiskLevel = 'LOW' | 'MEDIUM' | 'HIGH'

export interface AffectedIssue {
  id: number
  issueKey: string
  title: string
  type: string
  status?: string
  sprintId?: number
  sprintName?: string
  completed: boolean
  relation: string
}

export interface AffectedSprint {
  id: number
  name: string
  status?: string
  active: boolean
}

export interface IssueImpact {
  requestId: number
  issueId: number
  issueKey: string
  issueTitle: string
  affectedIssueCount: number
  affectedTaskCount: number
  completedTaskCount: number
  affectedIssues: AffectedIssue[]
  affectedSprintId?: number
  affectedSprintName?: string
  affectedSprints: AffectedSprint[]
  currentSprintId?: number
  currentSprintName?: string
  proposedSprintId?: number
  proposedSprintName?: string
  sprintScopeChanged: boolean
  activeSprintAffected: boolean
  currentStoryPoints: number
  proposedStoryPoints: number
  storyPointDelta: number
  workloadDelta: number
  currentDueDate?: string
  proposedDueDate?: string
  dueDateDeltaDays?: number
  riskLevel: ImpactRiskLevel
  riskReasons: string[]
}
