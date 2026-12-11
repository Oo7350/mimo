package com.mimo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("projects")
public class Project {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    @TableField("`key`")
    private String key;
    private String description;
    private String template;
    private Long teamId;
    private Long ownerId;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;

    /** 删除时间（v2.22.41 回收站）：没有它，回收站连"还剩几天"都说不出来。 */
    private LocalDateTime deletedAt;

    /** 谁删的（同一次删除会给名下的工作项/迭代盖同一个时间戳，恢复时按它精确还原）。 */
    private Long deletedBy;
}
