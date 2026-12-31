package com.mimo.dto;

import lombok.Data;

import java.util.List;

/**
 * 账号管理（v2.22.38）的请求/响应体。
 *
 * <p>这一组 DTO 存在的理由：以前"用户"这个概念只以「用户名 + 头像」的形式出现在成员列表里，
 * 没有任何地方能回答"这个人现在还能不能登录、有没有被停过、为什么停的"。
 */
public class UserAdminDTO {

    public record OwnedTeam(Long id, String name) {}

    /** 账号列表/详情的一行 */
    @Data
    public static class UserAdminVO {
        private Long id;
        private String username;
        private String email;
        private String avatar;
        /** 旧的角色字段（ROLE_ADMIN / ROLE_MEMBER），仅展示用；真正的权限在 RBAC 里 */
        private String role;
        /** ACTIVE / DISABLED */
        private String status;
        private String disabledAt;
        private String disabledReason;
        private String createdAt;
        /** 是不是系统管理员（含 RBAC 授权，不只旧字段）—— 决定这颗"停用"按钮是不是危险按钮 */
        private boolean systemAdmin;
        /** 他在几个团队里、几个项目里 */
        private int teamCount;
        private int projectCount;
        /** 他手上还没做完的工作项（判据同看板：没进终态列） */
        private long openIssueCount;
        /** 他是几个团队的群主 / 几个项目的负责人 —— 不为 0 就删不掉，必须先转交 */
        private int ownedTeamCount;
        /** 仅系统管理员可从账号目录跨团队代办转交。 */
        private List<OwnedTeam> ownedTeams = List.of();
        private int ownedProjectCount;
        /** 当前操作者能不能管他（前端据此决定按钮显不显示，后端仍会再判一次） */
        private boolean manageable;
    }

    /** 停用请求 */
    @Data
    public static class DisableRequest {
        /** 停用原因：会原样显示给当事人（登录被拒时）+ 写进审计 */
        private String reason;
    }

    /** 自助注销请求（本人操作，必须验密码） */
    @Data
    public static class DeleteSelfRequest {
        private String password;
        /** 他手上还有活时为 true 才继续：这些卡会变成「未指派」 */
        private boolean force;
    }

    /**
     * 离职交接（v2.22.39）：把某人名下的活**交给另一个人**。
     *
     * <p>为什么不用「删除」自动改派：停用/删除只是"关掉登录门"，而活要不要交给谁、
     * 交给谁合适，是人的决定。上一轮把"自动改派为未指派"写进了删除流程（那是兜底），
     * 这一轮补的是"有人接手"这条路 —— 不然一停用，他那一堆卡就全变成没人认领的孤儿，
     * 项目负责人只能一张一张手动改。
     */
    @Data
    public static class HandoverRequest {
        /** 接手人 */
        private Long toUserId;
        /** 把他名下未完成的工作项转给接手人（默认 true） */
        private Boolean moveIssues;
        /** 把他所在的**项目成员**身份也交给接手人（接手人不在那个项目里就加进去） */
        private Boolean moveMemberships;
    }

    @Data
    public static class HandoverResult {
        private Long fromUserId;
        private Long toUserId;
        private String fromUsername;
        private String toUsername;
        /** 真正转过去的工作项条数 */
        private int movedIssueCount;
        /** 为了让接手人看得见那些活，额外加进去的项目数 */
        private int addedProjectCount;
        /** 跟着交接过去的项目成员关系 / 团队关系条数 */
        private int movedProjectMemberCount;
        private int movedTeamMemberCount;
        /** 涉及的活所在的项目名（最多列 3 个，界面上要能说清"交的是哪些项目里的活"） */
        private List<String> projectNames;
    }

    /** 删除的结果：让界面能说清"改了哪些东西"，而不是只回一句"成功" */
    @Data
    public static class DeleteUserResult {
        private Long userId;
        private String username;
        /** 改成「未指派」的工作项条数 */
        private int unassignedIssueCount;
        /** 清掉的团队成员关系 / 项目成员关系条数 */
        private int removedTeamCount;
        private int removedProjectCount;
        /** 历史留痕（评论/工时/聊天/审计）保留的条数，用来在界面上说明"他的历史还在" */
        private List<String> keptHistory;
    }
}
