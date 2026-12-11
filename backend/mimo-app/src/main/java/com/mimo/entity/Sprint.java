package com.mimo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("sprints")
public class Sprint {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String name;
    private String goal;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer isActive;
    private String status;     // PLANNING / ACTIVE / COMPLETED
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /**
     * 软删标记（v2.22.41，回收站）。
     *
     * <p>迭代以前是**硬删**（删完连燃尽快照、交付快照一起砍），删错了没有任何退路。
     * 加上 {@code @TableLogic} 之后 BaseMapper 的所有查询自动只看 {@code deleted = 0}，
     * 于是"删掉的迭代"从业务视角彻底消失、从回收站视角还能找回来。
     */
    @TableLogic
    private Integer deleted;

    private LocalDateTime deletedAt;

    private Long deletedBy;
}
