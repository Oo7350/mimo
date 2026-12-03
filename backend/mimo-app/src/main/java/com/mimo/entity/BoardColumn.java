package com.mimo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("board_columns")
public class BoardColumn {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String name;
    private Integer sortOrder;
    private String color;
    /**
     * 是不是终态列：1=是（拖进去就算完成），0=否，null=没标记（按列名兜底，见 BoardColumnRules）。
     *
     * <p>v2.22.13 起"是不是完成列"是列上的数据，不再靠猜列名——否则改个名字就会
     * 悄悄改掉完成率与流程门禁（BUG-171）。</p>
     */
    private Integer isTerminal;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
