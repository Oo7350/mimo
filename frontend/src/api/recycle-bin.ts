import request from "./request";

/**
 * 回收站（v2.22.41）。
 *
 * <p>Types 里只有三样东西：项目 / 迭代 / 工作项 —— 这也是**删除能撤销**的全部范围。
 * 看板列、成员关系不在里面：它们不是"独立的东西"，而是项目的组成部分，
 * 恢复项目时自然就回来了。
 */
export type RecycleType = "PROJECT" | "SPRINT" | "ISSUE";

export interface RecycleItem {
  type: RecycleType;
  id: number;
  name: string;
  subtitle?: string;
  projectId?: number;
  projectName?: string;
  teamId?: number;
  teamName?: string;
  deletedAt?: string | null;
  deletedBy?: number | null;
  deletedByName?: string;
  retentionDays: number;
  daysLeft: number;
  restorable: boolean;
  blockedReason?: string;
}

export interface RecycleCounts {
  projects: number;
  sprints: number;
  issues: number;
}

export interface RestoreResult {
  type: RecycleType;
  id: number;
  name: string;
  restoredIssues: number;
  restoredSprints: number;
}

export interface PurgeResult {
  type: RecycleType;
  id: number;
  name: string;
  removedIssues: number;
  removedSprints: number;
  removedColumns: number;
  removedMembers: number;
  removedRelated: number;
}

export function listRecycleBin(params: {
  type: RecycleType;
  keyword?: string;
  page?: number;
  size?: number;
}) {
  return request.get<any, { code: number; message: string; data: { records: RecycleItem[]; total: number } }>(
    "/recycle-bin",
    { params }
  );
}

export function getRecycleCounts() {
  return request.get<any, { code: number; message: string; data: RecycleCounts }>("/recycle-bin/counts");
}

export function restoreFromRecycleBin(type: RecycleType, id: number) {
  return request.post<any, { code: number; message: string; data: RestoreResult }>(
    `/recycle-bin/${type}/${id}/restore`
  );
}

/** 彻底删除（不可恢复）—— 后端只给系统管理员 / 团队管理员 */
export function purgeFromRecycleBin(type: RecycleType, id: number) {
  return request.delete<any, { code: number; message: string; data: PurgeResult }>(
    `/recycle-bin/${type}/${id}`
  );
}
