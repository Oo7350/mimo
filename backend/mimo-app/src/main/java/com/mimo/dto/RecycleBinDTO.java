package com.mimo.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 回收站（v2.22.41）。
 *
 * <p>为什么要有这个东西：删除在这个系统里以前是**不可撤销的半砍** —— 实测删一个项目之后
 * `projects.deleted = 1`（软删），但 `board_columns` / `sprints` / `project_members` 被**物理删掉**，
 * 工作项被软删。也就是说"恢复"这件事根本无从谈起：恢复出来的会是一个空项目。
 *
 * <p>现在三样（项目 / 迭代 / 工作项）都是**成套软删**：删的时候只打墓碑、不砍子表，
 * 同时记下"谁、什么时候"删的 —— 恢复就真的能还原现场。
 */
public final class RecycleBinDTO {

    private RecycleBinDTO() {
    }

    /** 回收站里的一条（项目 / 迭代 / 工作项三种）。 */
    @Data
    public static class RecycleItemVO {
        /** PROJECT / SPRINT / ISSUE */
        private String type;
        private Long id;
        /** 项目名 / 迭代名 / 工作项标题 */
        private String name;
        /** 项目 key / "属于 项目名" / "KEY-12 · 项目名" */
        private String subtitle;

        private Long projectId;
        private String projectName;
        private Long teamId;
        private String teamName;

        private LocalDateTime deletedAt;
        private Long deletedBy;
        /** 展示用；删的人已经不在了（或被删了）就是"未知" —— 不编造 */
        private String deletedByName;

        /** 保留期（天）与据此算出的倒计时；**到期不会自动清理**，只用来提示"该处理了" */
        private long retentionDays;
        private long daysLeft;

        /** 现在能不能恢复；不能就给出原因（界面据此置灰并显示原因，不给一个点不动的按钮） */
        private boolean restorable;
        private String blockedReason;
    }

    @Data
    public static class RecycleCountVO {
        private long projects;
        private long sprints;
        private long issues;

        public long total() {
            return projects + sprints + issues;
        }
    }

    public record ColumnOption(Long id, String name) {}

    public record RestoreOptions(boolean columnMissing, boolean sprintMissing, boolean canRestoreSprint,
                                 boolean completed, List<ColumnOption> columns) {}

    /** 恢复的结果：说清还原了多少行，别只说一句"操作成功" */
    @Data
    public static class RestoreResult {
        private String type;
        private Long id;
        private String name;
        /** 一起被还原的工作项 / 迭代数（删项目时被带走的那些） */
        private int restoredIssues;
        private int restoredSprints;
        /**
         * 跟着一起回来的从属记录条数（评论 / 附件 / 版本 / 变更申请 / 验收 / 标签 / 工时，v2.22.45）。
         *
         * <p>为什么要有：删卡以前会把子表物理删掉，于是"恢复"出来的是空壳 —— 界面得能说出
         * "连同 N 条记录一起回来"，而不是只报一句"恢复成功"让人以为讨论和附件都还在。
         */
        private int restoredRelated;
    }

    /** 便捷构造：让 Service 那边一眼能读出"恢复的是什么" */
    public static class RestoreResults {
        private RestoreResults() {
        }

        public static RestoreResult project(Long id, String name, int issues, int sprints) {
            RestoreResult r = new RestoreResult();
            r.setType("PROJECT");
            r.setId(id);
            r.setName(name);
            r.setRestoredIssues(issues);
            r.setRestoredSprints(sprints);
            return r;
        }

        public static RestoreResult sprint(Long id, String name) {
            RestoreResult r = new RestoreResult();
            r.setType("SPRINT");
            r.setId(id);
            r.setName(name);
            return r;
        }

        public static RestoreResult issue(Long id, String name) {
            RestoreResult r = new RestoreResult();
            r.setType("ISSUE");
            r.setId(id);
            r.setName(name);
            return r;
        }
    }

    /**
     * 保留期策略（v2.22.42）。
     *
     * <p>界面必须按这份**实际生效**的配置说话：清理关着的时候写「数据不会自己消失」，
     * 不能一边关着一边显示"到期自动清理" —— 那就是界面在撒谎。
     */
    @Data
    public static class PurgePolicyVO {
        private boolean autoPurgeEnabled;
        private int retentionDays;
        /** 提前几天提醒（提醒过才有"到期被删"的知情） */
        private int noticeDays;
        private String cron;
        /** 下次执行时间；清理关着时为空 */
        private String nextRunAt;
        /** 已经过期、等着被清的条数（关着也照算，好让管理员知道"开关一开会发生什么"） */
        private long overdueCount;
        /** 已经提醒过、还没被清的条数 */
        private long noticedCount;
    }

    /** 清理计划里的一条：告诉管理员"现在跑一次会删掉这些"，不猜、不省略 */
    @Data
    public static class PurgePlanItemVO {
        private String type;
        private Long id;
        private String name;
        private LocalDateTime deletedAt;
        /** 已过期多少天（可以为 0 —— 正好到期那条） */
        private long overdueDays;
        /** 距离"到期被清理"还剩几天，负数表示已经过期 */
        private long daysLeft;
        /** 这一条提醒过没有（提醒是"告知"，不是"征求同意"） */
        private boolean noticed;
    }

    /** 一次清理运行的结果：分阶段说清"提醒了几条 / 清了什么 / 跳过什么" */
    @Data
    public static class PurgeRunResult {
        /** AUTO / MANUAL */
        private String trigger;
        private boolean dryRun;
        private int retentionDays;
        /** 过期判据的时间点：`deleted_at <= cutoff` 的才清 */
        private LocalDateTime cutoff;
        private int noticed;
        private int purged;
        private int skipped;
        /** 要清的条数（dry-run 也照给） */
        private int planned;
        private int removedIssues;
        private int removedSprints;
        private int removedColumns;
        private int removedMembers;
        private int removedRelated;
        /** 从磁盘上删掉的附件文件个数（v2.22.45 / BUG-246）：以前只删行，文件永远留在 uploads/ */
        private int removedFiles;
        /** 清理明细（dry-run 时就是"将要删什么"） */
        private List<PurgePlanItemVO> items;
        /** 中文摘要，直接可以放到提示条里 */
        private String summary;
    }

    /**
     * 台账行（v2.22.42）：自动/手动清理必须能一条条查回来。
     *
     * <p>「东西没了但没人说得清什么时候没的」是自动清理最坏的样子，所以这张表两段都留痕：
     * `noticedAt` 说明"提前告诉过"，`purgedAt` + 计数说明"真的删了什么"。
     */
    @Data
    public static class PurgeLedgerVO {
        private Long id;
        private String type;
        private Long targetId;
        private String name;
        private LocalDateTime deletedAt;
        private LocalDateTime noticedAt;
        private String noticeReason;
        private LocalDateTime purgedAt;
        /** AUTO / MANUAL */
        private String triggerType;
        private Long operatorId;
        private String operatorName;
        private int removedIssues;
        private int removedSprints;
        private int removedColumns;
        private int removedMembers;
        private int removedRelated;
        /** 从磁盘上删掉的附件文件个数（v2.22.45 / BUG-246）：以前只删行，文件永远留在 uploads/ */
        private int removedFiles;
    }

    /** 彻底删除的结果：删干净了什么，逐项列出来 */
    @Data
    public static class PurgeResult {
        private String type;
        private Long id;
        private String name;
        private int removedIssues;
        private int removedSprints;
        private int removedColumns;
        private int removedMembers;
        private int removedRelated;
        /** 从磁盘上删掉的附件文件个数（v2.22.45 / BUG-246）：以前只删行，文件永远留在 uploads/ */
        private int removedFiles;
    }
}
