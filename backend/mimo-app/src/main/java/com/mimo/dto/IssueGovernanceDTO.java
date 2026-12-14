package com.mimo.dto;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class IssueGovernanceDTO {

    @Data
    public static class IssueVersionVO {
        private Long id;
        private Long issueId;
        private Integer versionNo;
        private JsonNode snapshot;
        private String changeSummary;
        private String source;
        private Long operatorId;
        private String operatorName;
        private LocalDateTime createdAt;
    }

    @Data
    public static class FieldDiff {
        private String field;
        private Object before;
        private Object after;
    }

    @Data
    public static class CreateChangeRequest {
        @NotNull
        private Integer baseVersion;
        @NotEmpty
        private Map<String, Object> proposedChanges;
        @NotBlank
        private String changeReason;
    }

    /**
     * 「基于这条重提」的草稿（v2.22.44）。
     *
     * <p>一条申请被驳回 / 撤回 / 作废之后，界面上一个按钮都没有 —— 想再提一次只能自己记住
     * 当初要改哪几项、从什么改成什么，再回到那张卡手打一遍；而这期间别人可能已经改过同样的字段，
     * 于是"重提"要么重复劳动，要么拿一份过时的心智提交上去。
     *
     * <p>这个结构就是为了不再靠记性：原样带回要改的字段，并**逐项说清它现在是什么值**。
     */
    @Data
    public static class ResubmitDraftVO {
        private Long requestId;
        private Long issueId;
        private String issueKey;
        private String issueTitle;
        private String projectName;
        /** 原申请的状态：REJECTED / WITHDRAWN / VOIDED */
        private String originalStatus;
        /** 原申请基于的版本 */
        private Integer originalBaseVersion;
        /** 现在该基于的版本（直接拿它提交不会 409） */
        private Integer baseVersion;
        private String changeReason;
        /** 上次的驳回/作废说明 —— 重提时得知道自己上次为什么没过 */
        private String previousReviewNote;
        /** 原样带回来要改的字段（键是字段名） */
        private Map<String, Object> proposedChanges;
        /** 建议这次真提交的字段（去掉"现在已经是目标值"的那些） */
        private Map<String, Object> resubmitFields;
        /** 逐项变化：这项现在是什么值、有没有被人改过 */
        private List<FieldDrift> fields;
        private Boolean canResubmit;
        /** canResubmit=false 时说清为什么，不给人一个点不动的按钮 */
        private String why;
    }

    @Data
    public static class FieldDrift {
        private String field;
        /** 原申请当时想改成的值 */
        private Object proposed;
        /** 申请基线上这个字段的值 */
        private Object atBase;
        /** 现在这个字段的值 */
        private Object atNow;
        /**
         * ALREADY_APPLIED —— 现在已经是目标值（不用再改）
         * DRIFTED —— 提交之后被人改过（现在不是当初那个基线了）
         * UNCHANGED —— 和基线一致，照原样可提
         * BASELINE_UNKNOWN —— 当时那个版本查不到了，看不出有没有被人改过
         */
        private String status;
    }

    /** 作废一条待审变更申请（v2.22.43）：必须写原因，否则申请人不知道发生了什么 */
    @Data
    public static class VoidRequest {
        private String reason;
    }

    @Data
    public static class ReviewChangeRequest {
        private String note;
    }

    @Data
    public static class ChangeRequestVO {
        private Long id;
        private Long issueId;
        private String issueKey;
        private String issueTitle;
        /** v2.22.36：跨项目的「我的申请」要显示它属于哪个项目 */
        private Long projectId;
        private String projectName;
        private Integer baseVersion;
        private Integer currentVersion;
        private Map<String, Object> proposedChanges;
        private List<FieldDiff> diffs;
        private String changeReason;
        private String status;
        private Long applicantId;
        private String applicantName;
        private Long reviewerId;
        private String reviewerName;
        private String reviewNote;
        private LocalDateTime reviewedAt;
        private LocalDateTime createdAt;
        private Boolean versionConflict;

        // ── v2.22.43：这条申请"我现在能对它做什么"，由后端算、界面照抄 ──
        //
        // 以前界面只能自己猜权限（申请人？报告人？负责人？），猜错就出现"点了才 403"。
        // 下面四个字段与后端的判定是同一份代码，界面不再重复实现一遍规则。
        private Boolean canApprove;
        private Boolean canWithdraw;
        private Boolean canVoid;
        /** 申请人账号现在还能不能登录（停用/删除之后为 false） */
        private Boolean applicantActive;
        /** 这条申请现在谁会管：没人的时候这里会明说"没有人能审，需要管理员介入" */
        private String reviewerHint;
    }

    @Data
    public static class SubmitReviewRequest {
        private String completionNote;
        private List<String> evidenceUrls;
    }

    @Data
    public static class ReviewVO {
        private Long id;
        private Long issueId;
        private Integer roundNo;
        private Long submitterId;
        private String submitterName;
        private String completionNote;
        private List<String> evidenceUrls;
        private String status;
        private Long reviewerId;
        private String reviewerName;
        private String reviewNote;
        private LocalDateTime submittedAt;
        private LocalDateTime reviewedAt;
    }

    @Data
    public static class ImpactVO {
        private Long requestId;
        private Long issueId;
        private String issueKey;
        private String issueTitle;
        private Integer affectedIssueCount;
        private Integer affectedTaskCount;
        private Integer completedTaskCount;
        private List<AffectedIssueVO> affectedIssues;
        private Long affectedSprintId;
        private String affectedSprintName;
        private List<AffectedSprintVO> affectedSprints;
        private Long currentSprintId;
        private String currentSprintName;
        private Long proposedSprintId;
        private String proposedSprintName;
        private Boolean sprintScopeChanged;
        private Boolean activeSprintAffected;
        private Integer currentStoryPoints;
        private Integer proposedStoryPoints;
        private Integer storyPointDelta;
        private Integer workloadDelta;
        private LocalDate currentDueDate;
        private LocalDate proposedDueDate;
        private Long dueDateDeltaDays;
        private String riskLevel;
        private List<String> riskReasons;
    }

    @Data
    public static class AffectedIssueVO {
        private Long id;
        private String issueKey;
        private String title;
        private String type;
        private String status;
        private Long sprintId;
        private String sprintName;
        private Boolean completed;
        private String relation;
    }

    @Data
    public static class AffectedSprintVO {
        private Long id;
        private String name;
        private String status;
        private Boolean active;
    }

    /**
     * 「我的申请」各状态各几条（v2.22.46 / BUG-250）。
     *
     * <p>分页之后界面上的页签数字原来是列表长度 —— 一页 20 条就写 20，
     * 那不是"我提过几条"，是"这一页有几条"。这里由后端一次 GROUP BY 算清，前端照抄。
     */
    @Data
    public static class MyRequestCountsVO {
        /** 全部（各状态相加） */
        private long all;
        private long pending;
        private long approved;
        private long rejected;
        private long withdrawn;
        private long voided;
    }
}
