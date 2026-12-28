import request from "./request";

export function generateReport(data: { projectId: number; type?: string; reportDate?: string }) {
  return request.post("/reports/generate", data);
}

export function updateReport(data: { id: number; content: string }) {
  return request.put("/reports", data);
}

export function submitReport(id: number) {
  return request.put(`/reports/${id}/submit`);
}

export function getReports(params?: { projectId?: number; type?: string }) {
  return request.get("/reports", { params });
}

export function getReportById(id: number) {
  return request.get(`/reports/${id}`);
}

export function getProjectStats(projectId: number) {
  return request.get(`/reports/stats/${projectId}`);
}

export interface ReportEvidence {
  id: number
  issueKey: string
  title: string
  status: string
  type: string
  bugStatus?: string
  version?: number
  completedAt?: string
  completionVersion?: number
  completionTitle?: string
  completionColumnId?: number | null
  completionColumnName?: string | null
  approvedRound?: number
  sprintId?: number
  assigneeId?: number
}

export function getReportEvidence(id: number) {
  return request.get<ReportEvidence[] | null>(`/reports/${id}/evidence`)
}

export interface RetroTopic {
  code: string
  label: string
  issueIds: number[]
  question: string
}

export interface ReportRetro {
  mode: 'AI' | 'RULES' | 'EMPTY'
  message?: string
  model?: string
  promptRef?: string
  topics: RetroTopic[]
}

export function generateRetro(id: number) {
  return request.post<ReportRetro>(`/reports/${id}/retrospective`, null, { timeout: 65000 })
}
