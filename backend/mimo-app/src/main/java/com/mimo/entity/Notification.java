package com.mimo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("notifications")
public class Notification {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private String type;
    private String title;
    private String content;
    private Long relatedId;
    private String relatedType;
    private Integer isRead;
    private LocalDateTime acknowledgedAt;
    private Long reminderReviewId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
