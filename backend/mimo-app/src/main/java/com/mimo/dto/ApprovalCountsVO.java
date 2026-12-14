package com.mimo.dto;

import lombok.Data;

/**
 * 「我的审批申请」按状态计数（v2.22.46）。
 *
 * <p>分页之后不能再拿"本页条数"当页签数字 —— 那是"这一页有几条"，不是"我提过几条"。
 */
@Data
public class ApprovalCountsVO {
    /** 全部（各状态相加） */
    private long all;
    private long pending;
    private long approved;
    private long rejected;
}
