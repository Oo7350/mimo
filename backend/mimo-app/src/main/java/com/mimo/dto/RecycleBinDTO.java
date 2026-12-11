package com.mimo.dto;

import lombok.Data;

import java.time.LocalDateTime;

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

    /** 恢复的结果：说清还原了多少行，别只说一句"操作成功" */
    @Data
    public static class RestoreResult {
        private String type;
        private Long id;
        private String name;
        /** 一起被还原的工作项 / 迭代数（删项目时被带走的那些） */
        private int restoredIssues;
        private int restoredSprints;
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
    }
}
