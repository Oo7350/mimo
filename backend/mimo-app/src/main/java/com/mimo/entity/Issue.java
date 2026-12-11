package com.mimo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("issues")
public class Issue {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private Long columnId;
    private Long sprintId;
    private String issueKey;
    private String title;
    private String description;
    private String type;       // STORY / TASK / BUG
    private String priority;   // HIGHEST / HIGH / MEDIUM / LOW / LOWEST
    private String status;     // TODO / IN_PROGRESS / DONE (STORY/TASK); BUG uses bugStatus
    private Long assigneeId;
    private Long reporterId;
    private LocalDate dueDate;
    private Integer sortOrder;
    private Integer storyPoints;
    private String severity;
    private String stepsToRepro;
    // 甘特图字段 — v2.9.3
    private LocalDate planStartDate;
    private LocalDate planEndDate;
    private String dependencies;   // JSON 数组字符串, e.g. "[1,5,8]"
    // STORY 专属
    private String userRole;
    private String userGoal;
    private String businessValue;
    private String acceptanceCriteria;  // JSON string
    private String epic;
    private Long parentId;
    // BUG 专属
    private String bugStatus;   // NEW/CONFIRMED/IN_PROGRESS/RESOLVED/VERIFIED/CLOSED/REOPENED
    private String environment;
    private String expectedResult;
    private String actualResult;
    private String foundVersion;
    private String fixedVersion;
    // 进行中计时（v2.16.0）：进入进行中记录开始时间，离开时把时长累加进 seconds
    // 注意：停止计时要把 started_at 置空，而 MyBatis-Plus 默认忽略 null 字段，
    // 所以这里必须用 updateStrategy = IGNORED，否则"停止计时"永远落不了库。
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private LocalDateTime inProgressStartedAt;
    private Long inProgressSeconds;
    // Timestamps
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;

    /**
     * 谁删的（v2.22.41 回收站）。
     *
     * <p>老数据（以及"单独删一张卡"的路径）这里可能是空 —— 界面上显示"未知"，不编造。
     * 删**项目**时会给名下所有工作项盖同一个时间戳 + 同一个操作人，恢复项目时按这两个值
     * 精确还原"那次删除一起带走的卡"，不会把用户早先单独删掉的卡一起复活。
     */
    private Long deletedBy;

    /** 逻辑删除的时间（v2.22.19）：保留期从这一刻算，物理清理脚本按它筛。 */
    private LocalDateTime deletedAt;
}
