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
  /** 跟着一起回来的从属记录条数（评论 / 附件 / 版本 / 变更申请 / 验收 / 标签 / 工时，v2.22.45） */
  restoredRelated: number;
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
  /** 那次彻底删除从磁盘上删掉的附件文件个数（v2.22.45） */
  removedFiles: number;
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

export interface RestoreOptions {
  columnMissing: boolean;
  sprintMissing: boolean;
  canRestoreSprint: boolean;
  completed: boolean;
  columns: { id: number; name: string }[];
}

export interface RestoreChoice {
  columnId?: number;
  sprintAction?: "BACKLOG" | "RESTORE";
}

export function getRestoreOptions(id: number) {
  return request.get<any, { data: RestoreOptions }>(`/recycle-bin/ISSUE/${id}/restore-options`);
}

export function restoreFromRecycleBin(type: RecycleType, id: number, params?: RestoreChoice) {
  return request.post<any, { code: number; message: string; data: RestoreResult }>(
    `/recycle-bin/${type}/${id}/restore`, null, { params }
  );
}

// ══════════ 保留期策略与到期清理（v2.22.42）══════════

export interface PurgePolicy {
  autoPurgeEnabled: boolean;
  retentionDays: number;
  noticeDays: number;
  cron?: string;
  nextRunAt?: string | null;
  overdueCount: number;
  noticedCount: number;
}

export interface PurgePlanItem {
  type: RecycleType;
  id: number;
  name: string;
  deletedAt?: string | null;
  overdueDays: number;
  daysLeft: number;
  noticed: boolean;
}

export interface PurgeRunResult {
  trigger: string;
  dryRun: boolean;
  retentionDays: number;
  cutoff?: string;
  noticed: number;
  purged: number;
  skipped: number;
  planned: number;
  removedIssues: number;
  removedSprints: number;
  removedColumns: number;
  removedMembers: number;
  removedRelated: number;
  removedFiles: number;
  items: PurgePlanItem[];
  summary: string;
}

export interface PurgeLedgerRow {
  id: number;
  type: RecycleType;
  targetId: number;
  name: string;
  deletedAt?: string | null;
  noticedAt?: string | null;
  noticeReason?: string;
  purgedAt?: string | null;
  triggerType?: string;
  operatorName?: string;
  removedIssues: number;
  removedSprints: number;
  removedColumns: number;
  removedMembers: number;
  removedRelated: number;
  removedFiles: number;
}

/** 策略：清理开没开、保留几天、下次什么时候跑（界面必须按它说话） */
export function getPurgePolicy() {
  return request.get<any, { code: number; message: string; data: PurgePolicy }>("/recycle-bin/purge-policy");
}

/** 清理计划：现在跑一次会彻底删掉哪些 */
export function getPurgePlan(olderThanDays?: number) {
  return request.get<any, { code: number; message: string; data: PurgePlanItem[] }>("/recycle-bin/purge-plan", {
    params: { olderThanDays },
  });
}

/** 现在清理一次（dryRun=true 只是预览，不删任何东西） */
export function runPurge(dryRun: boolean, olderThanDays?: number) {
  return request.post<any, { code: number; message: string; data: PurgeRunResult }>("/recycle-bin/run-purge", null, {
    params: { dryRun, olderThanDays },
  });
}

/** 台账：最近提醒 / 清理了些什么 */
export function getPurgeLedger(page = 1, size = 10, keyword?: string, type?: RecycleType) {
  return request.get<any, { code: number; message: string; data: { records: PurgeLedgerRow[]; total: number } }>(
    "/recycle-bin/purge-ledger",
    { params: { page, size, keyword, type } }
  );
}

/** 彻底删除（不可恢复）—— 后端只给系统管理员 / 团队管理员 */
export function purgeFromRecycleBin(type: RecycleType, id: number) {
  return request.delete<any, { code: number; message: string; data: PurgeResult }>(
    `/recycle-bin/${type}/${id}`
  );
}
