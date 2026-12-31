package com.mimo.dto;

import lombok.Data;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.util.List;

public class BoardDTO {

    @Data
    public static class CreateColumnRequest {
        @NotNull
        private Long projectId;
        @NotBlank
        private String name;
        private String color;
        private Integer sortOrder;
        /**
         * 这一列是不是终态（拖进去就算完成）。不传 = 建列时按列名推断一次并落库。
         *
         * <p>v2.22.13 起"是不是完成列"是列上的数据：以前靠列名里有没有「完成/done」，
         * 改名就等于改口径（BUG-171）。</p>
         */
        private Boolean isTerminal;
    }

    @Data
    public static class UpdateColumnRequest {
        @NotNull
        private Long id;
        private String name;
        private String color;
        private Integer sortOrder;
        /** 改终态标记：true 变终态列、false 变普通列；不传 = 不动 */
        private Boolean isTerminal;
    }

    @Data
    public static class SortRequest {
        @NotNull
        private List<Long> columnIds;
    }

    @Data
    public static class ColumnVO {
        private Long id;
        private String name;
        private String color;
        private Integer sortOrder;
        /** 终态列标记：前端据此给列加「终态」标识，并解释"拖进来就算完成" */
        private Boolean isTerminal;
        /**
         * 这一列**没接入**哪些工作项类型的工作流（v2.22.28，BUG-203）。
         *
         * <p>空列表 = 全都接上了，一切正常。非空（例如 {@code ["TASK"]}）表示：任务卡既进不来也出不去
         * ——后端 {@code validateTransition} 会拦，但**以前看板列头什么都不说**，
         * 用户只能靠"拖一下试试"才发现。前端据此在列头挂一个可解释的提示。</p>
         *
         * <p>只算**有在用工作流**的类型：某个类型压根没配工作流时后端放行所有转换，
         * 那种情况不算"没接入"，报出来只会制造噪音。</p>
         */
        private List<String> notInWorkflows;
        private List<IssueDTO.IssueVO> issues;
    }

    @Data
    public static class BoardVO {
        private List<Long> pendingReviewIssueIds;
        private Long projectId;
        private String projectName;
        private List<ColumnVO> columns;
    }
}
