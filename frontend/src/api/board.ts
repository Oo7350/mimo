import request from "./request";

export function getBoard(projectId: number) {
  return request.get(`/board/${projectId}`);
}

export function createColumn(data: {
  projectId: number;
  name: string;
  color?: string;
  sortOrder?: number;
  /** 终态列：拖进去就算完成。不传 = 后端按列名推断一次并落库（向后兼容） */
  isTerminal?: boolean;
}) {
  return request.post("/board/column", data);
}

export function updateColumn(data: {
  id: number;
  name?: string;
  color?: string;
  sortOrder?: number;
  /** true 变终态列 / false 变普通列；不传 = 不动 */
  isTerminal?: boolean;
}) {
  return request.put("/board/column", data);
}

export function deleteColumn(id: number) {
  return request.delete(`/board/column/${id}`);
}

export function sortColumns(columnIds: number[]) {
  return request.put("/board/column/sort", { columnIds });
}

export function moveIssue(data: { issueId: number; targetColumnId: number; sortOrder: number },
  explainFailure?: (message: string) => Promise<string>) {
  return request.put("/board/issue/move", data, { explainFailure });
}

export interface CompletionOption { id: number; name: string }

export function getCompletionOptions(issueId: number, reportInline?: (text:string)=>void) {
  return request.get<never, { data: CompletionOption[] }>(`/board/issue/${issueId}/completion-options`, {reportInline});
}
