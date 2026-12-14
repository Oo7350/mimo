package com.mimo.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 回收站的保留期台账（v2.22.42）。
 *
 * <p>一行 = 一条墓碑（项目 / 迭代 / 工作项）。它同时做两件事：
 * <ul>
 *   <li><b>台账</b>：谁在什么时候、以什么理由被提醒过、被清掉了、清掉多少行；</li>
 *   <li><b>幂等锁</b>：{@code uk_target} 保证同一条只提醒一次、只清理一次
 *       （定时任务重跑、手动"现在清一次"和定时撞上，都不会清两遍）。</li>
 * </ul>
 */
@Data
@TableName("recycle_purge_ledger")
public class RecyclePurgeLedger {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** PROJECT / SPRINT / ISSUE */
    private String targetType;
    private Long targetId;
    private String targetName;

    /** 墓碑时间（保留期从这一刻算），照抄回收站里那一行的 deleted_at */
    private LocalDateTime deletedAt;

    /** 提醒过的时间：非空表示"已经告诉过相关的人了，别重复打扰" */
    private LocalDateTime noticedAt;
    private String noticeReason;

    /** 真删掉的时间：非空表示"这条已经彻底删除"，不能再删第二次 */
    private LocalDateTime purgedAt;

    /** AUTO（定时任务）/ MANUAL（人点了"现在清理一次"） */
    private String triggerType;

    private Integer removedIssues;
    private Integer removedSprints;
    private Integer removedColumns;
    private Integer removedMembers;
    private Integer removedRelated;

    /** 那次彻底删除从磁盘上删掉的附件文件个数（v2.22.45 / BUG-246） */
    private Integer removedFiles;

    /** 手动清理时是谁点的；自动清理留空（= 系统） */
    private Long operatorId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
