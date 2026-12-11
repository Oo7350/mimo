package com.mimo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("users")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;
    private String password;
    private String email;
    private String avatar;
    private String role;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /**
     * 账号状态（v2.22.38）：ACTIVE 正常 / DISABLED 已停用。
     *
     * <p>和 {@link #deleted} 是两件事：停用**可恢复**（请假、临时冻结），删除不可恢复。
     * 认证层每请求都会看它 —— 停用要"下一次请求就进不来"，不能等到 token 过期。
     */
    private String status;

    private LocalDateTime disabledAt;

    private String disabledReason;

    /** 逻辑删除时间：保留期从这一刻算（和 issues.deleted_at 一个口径） */
    private LocalDateTime deletedAt;

    @TableLogic
    private Integer deleted;
}
