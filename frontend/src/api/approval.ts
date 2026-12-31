import request from './request'

export function createApproval(data: any) {
  return request.post('/approvals', data)
}

export function getPendingApprovals(teamId: number) {
  return request.get(`/approvals/team/${teamId}/pending`)
}

export function getAllPendingApprovals() {
  return request.get(`/approvals/pending`)
}

/** 「我的申请」一页（v2.22.46）：分页由后端算 —— 以前 page/size 收下就丢（BUG-250） */
export interface MyApprovalPage {
  code: number
  message: string
  data: { records: any[]; total: number; current: number; size: number; pages: number }
}

export interface MyApprovalCounts {
  all: number
  pending: number
  approved: number
  rejected: number
}

export function getMyApprovals(params: { page?: number; size?: number } = {}) {
  const query: Record<string, unknown> = {}
  if (params.page) query.page = params.page
  if (params.size) query.size = params.size
  return request.get<any, MyApprovalPage>('/approvals/my', { params: query })
}

/** 「我的审批申请」各状态各几条（v2.22.46） */
export function getMyApprovalCounts() {
  return request.get<any, { code: number; message: string; data: MyApprovalCounts }>('/approvals/my/counts')
}

export function approveRequest(id: number) {
  return request.put(`/approvals/${id}/approve`)
}

export function rejectRequest(id: number, reason?: string) {
  return request.put(`/approvals/${id}/reject`, null, { params: { reason } })
}

export function withdrawApproval(id: number) {
  return request.put(`/approvals/${id}/withdraw`)
}

export function cleanupExpiredApprovals() {
  return request.post(`/approvals/cleanup-expired`)
}

export function retryExecution(id: number) {
  return request.post<string>(`/approvals/${id}/retry-execution`)
}

export interface HistoryRow {
  id:number
  title:string
  teamId:number
  requesterId:number
  requesterUsername?:string
  teamName?:string
  projectName?:string
  targetType:string
  dataJson?:string
  status:string
  execStatus?:string
  execError?:string
  execAttempts?:number
  createdAt?:string
  updatedAt?:string
  approvedAt?:string
  lastExecAt?:string
  rejectReason?:string
  approverUsername?:string
}

export function getApprovalHistory(params:{ page:number; filter:string; id?:number }) {
  return request.get<{records:HistoryRow[];total:number}>('/approvals/history', { params })
}
