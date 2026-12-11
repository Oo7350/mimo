package com.mimo.common;

import lombok.Getter;

@Getter
public enum ResultCode {

    SUCCESS(200, "操作成功"),
    BAD_REQUEST(400, "请求参数错误"),
    UNAUTHORIZED(401, "未授权，请先登录"),
    FORBIDDEN(403, "无权限访问"),
    NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "数据冲突"),
    INTERNAL_ERROR(500, "服务器内部错误"),
    /** 依赖的外部服务暂时不可用（如 AI 未配置 / 上游失败），业务数据未被修改 */
    SERVICE_UNAVAILABLE(503, "服务暂时不可用"),

    // 业务错误码 1xxx
    USERNAME_EXISTS(1001, "用户名已存在"),
    EMAIL_EXISTS(1002, "邮箱已被注册"),
    USER_NOT_FOUND(1003, "用户不存在"),
    PASSWORD_ERROR(1004, "密码错误"),
    TOKEN_EXPIRED(1005, "Token已过期"),
    TOKEN_INVALID(1006, "Token无效"),

    /** 账号被停用（可恢复）。403：他知道自己是谁，只是不被允许进来 */
    USER_DISABLED(1007, "账号已被停用"),
    /** 账号已被删除（不可恢复）。401：相当于"这个身份不存在了" */
    USER_DELETED(1008, "账号已被删除"),
    /** 最后一个可用的系统管理员不能停用/删除 —— 否则没人能再进来救人 */
    USER_LAST_ADMIN(1009, "这是最后一个可用的系统管理员"),
    /** 他还是团队群主：必须先转交团队 */
    USER_OWNS_TEAM(1010, "他还是团队群主"),
    /** 他还是项目负责人：必须先转交项目 */
    USER_OWNS_PROJECT(1011, "他还是项目负责人"),
    /** 他手上还有未完成的工作项：要带 force 才继续（这些卡会变成未指派） */
    USER_HAS_OPEN_ISSUES(1012, "他手上还有未完成工作项"),

    TEAM_NOT_FOUND(1101, "团队不存在"),
    TEAM_NAME_EXISTS(1102, "团队名称已存在"),
    NOT_TEAM_ADMIN(1103, "非团队管理员，无权操作"),
    ALREADY_IN_TEAM(1104, "已是团队成员"),

    PROJECT_NOT_FOUND(1201, "项目不存在"),
    NOT_PROJECT_MEMBER(1202, "非项目成员"),

    ISSUE_NOT_FOUND(1301, "任务不存在"),
    COLUMN_NOT_FOUND(1302, "看板列不存在"),

    SPRINT_NOT_FOUND(1401, "Sprint不存在"),
    SPRINT_DATE_CONFLICT(1402, "Sprint日期冲突");

    private final int code;
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
