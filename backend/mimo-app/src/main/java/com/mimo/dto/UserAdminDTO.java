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
