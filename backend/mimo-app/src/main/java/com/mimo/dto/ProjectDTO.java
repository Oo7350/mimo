package com.mimo.dto;

import lombok.Data;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.time.LocalDateTime;

public class ProjectDTO {

    @Data
    public static class CreateRequest {
        @NotBlank(message = "项目名称不能为空")
        private String name;
        @NotBlank(message = "项目Key不能为空")
        private String key;
        private String description;
        private String template = "SCRUM";
        @NotNull(message = "团队ID不能为空")
        private Long teamId;
    }

    /**
     * 项目更新：只允许改名称和描述。
     * Key 故意不可改——任务编号（issue_key）的前缀就是它，改了会让历史任务编号与项目对不上。
     */
    @Data
    public static class UpdateRequest {
        @NotBlank(message = "项目名称不能为空")
        private String name;
        private String description;
    }

    /** 添加项目成员（v2.22.35）：角色可选，默认 ROLE_MEMBER。 */
    @Data
    public static class AddMemberRequest {
        @NotNull(message = "成员ID不能为空")
        private Long userId;
        /** ROLE_ADMIN / ROLE_MEMBER，不传按成员算 */
        private String role;
    }

    /** 改项目成员角色（v2.22.35）。 */
    @Data
    public static class UpdateMemberRoleRequest {
        @NotBlank(message = "角色不能为空")
        private String role;
    }

    /**
     * 项目成员（v2.22.35）。
     *
     * <p>以前这个项目里只有"加人"这一半：`project_members` 有 role 字段，但既不读、也没有列表和移除接口，
     * 于是「把谁拉进来了、他现在是什么角色、怎么请他出去」全靠翻数据库。这里把三件事都摆到界面上。
     */
    @Data
    public static class MemberVO {
        private Long userId;
        private String username;
        private String role;
        private LocalDateTime joinedAt;
        /** 是不是项目负责人（负责人不能被移除/降级） */
        private boolean owner;
        /** 是不是团队管理员（团队管理员天然能管这个项目，成员名单里要标出来） */
        private boolean teamAdmin;
        /** 他手上还没做完的工作项数量 —— 移除他之前必须让人看见这个数 */
        private long openIssueCount;
    }

    @Data
    public static class ProjectVO {
        private Long id;
        private String name;
        private String key;
        private String description;
        private String template;
        private Long teamId;
        private String teamName;
        private Long ownerId;
        private String ownerName;
        private LocalDateTime createdAt;
    }
}
