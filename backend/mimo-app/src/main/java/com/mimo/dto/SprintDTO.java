package com.mimo.dto;

import lombok.Data;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class SprintDTO {

    @Data
    public static class CreateRequest {
        @NotNull
        private Long projectId;
        @NotBlank
        private String name;
        private String goal;
        @NotNull
        private LocalDate startDate;
        @NotNull
        private LocalDate endDate;
    }

    /**
     * 完成迭代（v2.22.40）：收掉一个迭代时，**未完成的工作项去哪**必须说清楚。
     *
     * <p>以前 `/sprints/{id}/complete` 只翻两行状态位，什么都不回报 ——
     * 那些卡于是永远指着一个 `COMPLETED` 的迭代：不在 Backlog、不在新迭代，
     * 迭代页的"未完成 N 个"、燃尽图、交付分析全都继续把它们算在已结束的迭代里。
     *
     * <p>{@code moveTo} 四个取值（**都必须回报条数**）：
     * <ul>
     *   <li>{@code BACKLOG}（默认）：{@code sprint_id = null}，回到 Backlog 等下一次规划；</li>
     *   <li>{@code NEXT}：移到**本项目下一个还没开始的迭代**（没有就 409，让你先建一个）；</li>
     *   <li>{@code TARGET}：移到 {@code targetSprintId}（必须同项目、不是自己、没完成）；</li>
     *   <li>{@code KEEP}：**留在本迭代**（这是明确的选择，不是忘了处理；结果里会回报 kept 条数）。</li>
     * </ul>
     * 无论选哪个，**都不搬看板列** —— 完成迭代只解决"这些活归哪个迭代"，
     * 卡在哪个列是看板自己的事（v2.22.16/17 已经把列变成唯一事实）。
     */
    @Data
    public static class CompleteRequest {
        /** BACKLOG / NEXT / TARGET / KEEP，不传按 BACKLOG */
        private String moveTo;
        /** moveTo=TARGET 时必填 */
        private Long targetSprintId;
    }

    @Data
    public static class CompleteResult {
        private Long sprintId;
        private String sprintName;
        /** 完成时还没做完的工作项数（判据同看板：没进终态列） */
        private int openIssueCount;
        private int doneIssueCount;
        /** 真正被移走 / 留下的条数 */
        private int movedIssueCount;
        private int keptIssueCount;
        /** BACKLOG / KEPT / 目标迭代名 */
        private String movedTo;
        private Long targetSprintId;
        private String targetSprintName;
        /** 完成时拍的交付快照 id（没有工作项时为 null） */
        private Long snapshotId;
    }

    /** 点「完成」之前先看一眼：还有几个没做完、有没有下一个迭代可以接（界面据此给三个选项） */
    @Data
    public static class ClosingPreviewVO {
        private Long sprintId;
        private String sprintName;
        private int openIssueCount;
        private int doneIssueCount;
        /** 本项目里下一个还没开始的迭代（没有就是 null —— 界面别画一个点不动的选项） */
        private Long nextSprintId;
        private String nextSprintName;
    }

    @Data
    public static class UpdateRequest {
        @NotBlank(message = "Sprint 名称不能为空")
        private String name;
        private String goal;
        @NotNull(message = "开始日期不能为空")
        private LocalDate startDate;
        @NotNull(message = "结束日期不能为空")
        private LocalDate endDate;
    }

    @Data
    public static class SprintVO {
        private Long id;
        private String name;
        private String goal;
        private LocalDate startDate;
        private LocalDate endDate;
        private Boolean isActive;
        private String status;
        private Integer totalIssues;
        private Integer completedIssues;
        private LocalDateTime createdAt;
    }

    @Data
    public static class BurndownPoint {
        private String date;
        private Double idealRemaining;
        private Double actualRemaining;
    }

    @Data
    public static class BurndownVO {
        private Long sprintId;
        private String sprintName;
        private LocalDate startDate;
        private LocalDate endDate;
        private Integer totalPoints;
        private List<BurndownPoint> points;
    }

    @Data
    public static class MemberStat {
        private String username;
        private Long assigneeId;
        private Integer totalAssigned;
        private Integer completed;
        private Integer overdue;
        private Double completionRate;
        private Double avgDaysInColumn;
    }

    @Data
    public static class SprintStatsVO {
        private Long sprintId;
        private String sprintName;
        private Integer totalIssues;
        private Integer completedIssues;
        private Double overallCompletionRate;
        private Double overallOverdueRate;
        private List<MemberStat> memberStats;
    }
}
