package com.mimo.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import java.util.HashSet;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

public class IssueDTO {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Data
    public static class CreateRequest {
        @NotNull
        private Long projectId;
        private Long columnId;
        private Long sprintId;
        @NotBlank(message = "标题不能为空")
        private String title;
        private String description;
        @NotBlank
        private String type = "TASK";
        private String priority = "MEDIUM";
        private Long assigneeId;
        private LocalDate dueDate;
        private Integer storyPoints;
        private String severity;
        private String stepsToRepro;
        // 甘特图 — v2.9.3
        private LocalDate planStartDate;
        private LocalDate planEndDate;
        private String dependencies;
        private List<String> labels;
        // STORY 专属
        private String userRole;
        private String userGoal;
        private String businessValue;
        private List<AcceptanceCriterion> acceptanceCriteria;
        private String epic;
        private Long parentId;
        // BUG 专属
        private String environment;
        private String expectedResult;
        private String actualResult;
        private String foundVersion;
        private String fixedVersion;
    }

    @Data
    public static class UpdateRequest {
        @NotNull
        private Long id;
        private String title;
        private String description;
        private String type;
        private String priority;
        private Long assigneeId;
        private Long sprintId;
        /** 批量加入迭代时仅允许从 Backlog 加入，普通编辑保持原有语义。 */
        private Boolean onlyIfUnscheduled;
        private Long columnId;
        private LocalDate dueDate;
        private Integer storyPoints;
        private String severity;
        private String stepsToRepro;
        // 甘特图 — v2.9.3
        private LocalDate planStartDate;
        private LocalDate planEndDate;
        private String dependencies;
        private String status;
        // STORY 专属
        private String userRole;
        private String userGoal;
        private String businessValue;
        private List<AcceptanceCriterion> acceptanceCriteria;
        private String epic;
        private Long parentId;
        // BUG 专属
        private String bugStatus;
        private String environment;
        private String expectedResult;
        private String actualResult;
        private String foundVersion;
        private String fixedVersion;
        @JsonIgnore
        private Set<String> clearFields = new HashSet<>();

        // Jackson only invokes setters for properties present in the update.
        private void trackClear(String field, Object value) {
            if (value == null) clearFields.add(field);
            else clearFields.remove(field);
        }

        @JsonSetter
        public void setAssigneeId(Long value) {
            trackClear("assigneeId", value);
            assigneeId = value;
        }

        @JsonSetter
        public void setDueDate(LocalDate value) {
            trackClear("dueDate", value);
            dueDate = value;
        }

        @JsonSetter
        public void setParentId(Long value) {
            trackClear("parentId", value);
            parentId = value;
        }
    }

    @Data
    public static class MoveRequest {
        @NotNull
        private Long issueId;
        @NotNull
        private Long targetColumnId;
        @NotNull
        private Integer sortOrder;
    }

    @Data
    public static class IssueVO {
        private Long id;
        private String issueKey;
        private String title;
        private String description;
        private String type;
        private String priority;
        private String status;
        private Long columnId;
        private String columnName;
        private Long sprintId;
        private String sprintName;
        private Long assigneeId;
        private String assigneeName;
        private String assigneeAvatar;
        /**
         * 指派人的账号状态（v2.22.39）：ACTIVE / DISABLED。
         *
         * <p>为什么卡片要带这个：停用只是"不许登录"，历史卡片上的指派人还是他。
         * 界面上只显示一个名字，看板看起来一切正常，其实这张卡永远不会有人动 ——
         * 所以卡片要能说出「已停用」，负责人看到才知道该去交接。
         */
        private String assigneeStatus;
        private Long reporterId;
        private String reporterName;
        private LocalDate dueDate;
        private Integer sortOrder;
        private Integer storyPoints;
        private String severity;
        private String stepsToRepro;
        // 甘特图 — v2.9.3
        private LocalDate planStartDate;
        private LocalDate planEndDate;
        private String dependencies;
        private List<IssueLabelVO> labels;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        // 进行中计时（v2.16.0）：startedAt 非空表示正在计时；seconds 是此前累计的秒数
        private LocalDateTime inProgressStartedAt;
        private Long inProgressSeconds;
        // STORY 专属
        private String userRole;
        private String userGoal;
        private String businessValue;
        private List<AcceptanceCriterion> acceptanceCriteria;
        private String epic;
        private Long parentId;
        private String parentIssueKey;
        private String parentTitle;
        private List<IssueVO> subTasks;
        // BUG 专属
        private String bugStatus;
        private String environment;
        private String expectedResult;
        private String actualResult;
        private String foundVersion;
        private String fixedVersion;
        private Long projectId;
    }

    @Data
    public static class AcceptanceCriterion {
        private String id;
        private String text;
        private boolean done;
    }

    @Data
    public static class IssueLabelVO {
        private Long id;
        private String label;
        private String color;
    }

    @Data
    public static class QueryRequest {
        private Long projectId;
        private Long sprintId;
        private Long assigneeId;
        private String type;
        private String priority;
        private String status;
        private String keyword;
        private String bugStatus;
        private String epic;
        private Long parentId;
        // 边界（v2.22.33 / BUG-218）：以前这两个字段只有默认值、没有任何约束 ——
        //   size=100000 → 整表拉回内存；size=-1 → MP 当成"不分页"；size=null → 拆箱 NPE → 500。
        // 现在超界/为空都是 400 + 一句人能看懂的话。
        @NotNull(message = "page 不能为空")
        @Min(value = 1, message = "page 从 1 开始")
        private Integer page = 1;

        @NotNull(message = "size 不能为空")
        @Min(value = 1, message = "size 至少 1")
        @Max(value = 200, message = "size 最大 200（要更多请分页拉，别一次拉全表）")
        private Integer size = 20;
    }

    @Data
    public static class BugStatusRequest {
        @NotNull
        private Long issueId;
        @NotBlank
        private String bugStatus;
    }

    @Data
    public static class AcceptanceCriteriaRequest {
        @NotBlank
        private String text;
    }

    // ---- Serialization helpers ----

    public static List<AcceptanceCriterion> parseAcceptanceCriteria(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return MAPPER.readValue(json, new TypeReference<List<AcceptanceCriterion>>() {});
        } catch (JsonProcessingException e) {
            return new ArrayList<>();
        }
    }

    public static String toJson(List<AcceptanceCriterion> list) {
        if (list == null || list.isEmpty()) return null;
        try {
            return MAPPER.writeValueAsString(list);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
