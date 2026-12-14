import request from './request'
import type {
  FieldDiff,
  ResubmitDraft,
  IssueChangeRequest,
  IssueImpact,
  IssueReview,
  IssueVersion,
} from '@/types/governance'

export function listIssueVersions(issueId: number) {
  return request.get<IssueVersion[]>(`/issues/${issueId}/versions`)
}

export function getIssueVersion(issueId: number, versionNo: number) {
  return request.get<Record<string, unknown>>(`/issues/${issueId}/versions/${versionNo}`)
}

export function diffIssueVersions(issueId: number, from: number, to: number) {
  return request.get<FieldDiff[]>(`/issues/${issueId}/versions/diff`, { params: { from, to } })
}

export function listIssueChangeRequests(issueId: number) {
  return request.get<IssueChangeRequest[]>(`/issues/${issueId}/change-requests`)
}

export function submitIssueChangeRequest(
  issueId: number,
  data: {
    baseVersion: number
    proposedChanges: Record<string, unknown>
    changeReason: string
  },
) {
  return request.post<IssueChangeRequest>(`/issues/${issueId}/change-requests`, data)
}

/**
 * 我提交的变更申请（v2.22.36）。
 *
 * 和 listPendingIssueChangeRequests（待我审的）是一对：那个是"等我处理"，
 * 这个是"我提了、在等谁"。缺了这边，提完申请就只剩"回那张卡的版本页签里翻"这一条路。
 */
export function listMyIssueChangeRequests(status?: string) {
  return request.get<IssueChangeRequest[]>('/issue-change-requests/my', {
    params: status ? { status } : undefined,
  })
}

export function listPendingIssueChangeRequests() {
  return request.get<IssueChangeRequest[]>('/issue-change-requests/pending')
}

/**
 * 作废一条待审的变更申请（v2.22.43）。
 *
 * 补的是这条中性路：申请人自己不能审自己提的申请，可他离职了/不动了，
 * 那条 PENDING 会一直卡着这张卡（谁都再提不了变更）。作废不通过、不驳回、不留判断，只把卡解开。
 * 必须写原因 —— 申请人得知道发生了什么。
 */
/**
 * 「基于这条重提」的草稿（v2.22.44）。
 *
 * 驳回 / 撤回 / 作废之后用它把原字段带回来，并看清"这几项现在是什么值、有没有被人改过"。
 * 已经有别的待审申请、或者要改的字段现在都是目标值了，后端会直接说 canResubmit=false + 原因。
 */
export function getIssueChangeRequestDraft(id: number) {
  return request.get<ResubmitDraft>(`/issue-change-requests/${id}/resubmit-draft`)
}

export function voidIssueChangeRequest(id: number, reason: string) {
  return request.put<IssueChangeRequest>(`/issue-change-requests/${id}/void`, { reason })
}

export function getIssueChangeRequestImpact(id: number) {
  return request.get<IssueImpact>(`/issue-change-requests/${id}/impact`)
}

export function approveIssueChangeRequest(id: number, note?: string) {
  return request.put<IssueChangeRequest>(`/issue-change-requests/${id}/approve`, { note })
}

export function rejectIssueChangeRequest(id: number, note: string) {
  return request.put<IssueChangeRequest>(`/issue-change-requests/${id}/reject`, { note })
}

export function withdrawIssueChangeRequest(id: number) {
  return request.put(`/issue-change-requests/${id}/withdraw`)
}

export function listIssueReviews(issueId: number) {
  return request.get<IssueReview[]>(`/issues/${issueId}/reviews`)
}

export function submitIssueReview(
  issueId: number,
  data: { completionNote?: string; evidenceUrls?: string[] },
) {
  return request.post<IssueReview>(`/issues/${issueId}/reviews`, data)
}

export function approveIssueReview(id: number, note?: string) {
  return request.put<IssueReview>(`/issue-reviews/${id}/approve`, { note })
}

export function rejectIssueReview(id: number, note: string) {
  return request.put<IssueReview>(`/issue-reviews/${id}/reject`, { note })
}
