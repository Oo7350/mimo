package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mimo.entity.ActivityLog;
import com.mimo.entity.Issue;
import com.mimo.entity.IssueChangeRequest;
import com.mimo.entity.Notification;
import com.mimo.entity.Project;
import com.mimo.entity.TeamMember;
import com.mimo.entity.User;
import com.mimo.mapper.IssueChangeRequestMapper;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.TeamMemberMapper;
import com.mimo.mapper.UserMapper;
import com.mimo.support.RowCaches;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * 变更申请的"收尾"动作（v2.22.43）：作废一条、以及人走了把他名下的待审申请清掉。
 *
 * <p>为什么单独一个类：这件事实在太容易漏。测量结果是 ——
 * 申请人被停用（离职）之后，那条 {@code PENDING} 会<b>永远</b>留在库里：
 * 「撤回」只给申请人本人，而申请人已经登不进来；管理员唯一能做的是"替他批了"或"替他驳了"，
 * 而"批准"意味着<b>在申请人不在场的情况下把变更应用到卡上</b>。中间那条最中性的路（作废）根本不存在。
 *
 * <p>同时它还要守住另一件事：作废之后<b>这张卡不能继续被焊死</b>。
 * {@code submit} 的唯一约束是"同一张卡只能有一条 PENDING"，所以只要那条 PENDING 一直躺着，
 * 谁都再提不了变更（实测 409「该工作项已有待处理的变更申请」）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChangeRequestCleanupService {

    private final IssueChangeRequestMapper issueChangeRequestMapper;
    private final IssueMapper issueMapper;
    private final ProjectMapper projectMapper;
    private final TeamMemberMapper teamMemberMapper;
    private final UserMapper userMapper;
    private final RoleService roleService;
    private final NotificationService notificationService;
    private final ActivityLogService activityLogService;

    /** VOIDED = 作废（既不是申请人撤回，也不是被驳回）：中性收尾，不留"通过/不通过"的判断 */
    public static final String STATUS_VOIDED = "VOIDED";

    /**
     * 把一条 PENDING 标成作废，并留下"谁作的废、为什么"。
     *
     * @param issue 可以为 null（工作项已经删了）：那样就只改状态，不发与卡有关的通知
     */
    public void markVoided(IssueChangeRequest request, Issue issue, String reason, Long operatorId, String trigger) {
        if (request == null) return;
        request.setStatus(STATUS_VOIDED);
        request.setReviewNote(reason);
        request.setReviewedAt(LocalDateTime.now());
        issueChangeRequestMapper.updateById(request);

        String issueLabel = issue == null ? "（工作项已删除）" : issue.getIssueKey() + " " + safe(issue.getTitle());
        writeAudit(operatorId, request, "CHANGE_VOIDED",
                "作废了 " + issueLabel + " 的变更申请：" + reason + "（" + trigger + "）");

        // 告诉申请人：你的申请被作废了，以及这张卡现在可以重新提交
        if (request.getApplicantId() != null) {
            notifyOne(request.getApplicantId(), "ISSUE_CHANGE_VOIDED", "你的变更申请被作废了",
                    "申请改的是「" + issueLabel + "」。作废原因：" + reason
                            + "。这条申请既不算通过也不算驳回 —— 那张卡现在可以重新提交变更。",
                    request);
        }
        // 告诉现在管这张卡的人：卡已经解冻，可以重新走流程
        if (issue != null) {
            for (Long uid : reviewerCandidates(issue)) {
                if (Objects.equals(uid, request.getApplicantId()) || Objects.equals(uid, operatorId)) continue;
                notifyOne(uid, "ISSUE_CHANGE_VOIDED",
                        "「" + issue.getIssueKey() + "」的变更申请已作废",
                        "这条申请（申请人：" + nameOf(request.getApplicantId()) + "）作废了，原因：" + reason
                                + "。这张卡现在可以重新提交变更。",
                        request);
            }
        }
        log.info("变更申请作废: request={} issue={} operator={} trigger={} reason={}",
                request.getId(), request.getIssueId(), operatorId, trigger, reason);
    }

    /**
     * 用户停用 / 删除时的联动：把他名下的 PENDING 全部作废。
     *
     * <p>不这么做的话，这个人走了之后他提的每一条申请都变成一个"谁都动不了"的锁，
     * 而它们锁住的是别人正在用的卡。
     *
     * @return 作废了几条
     */
    public int voidPendingOfUser(Long userId, String reason, Long operatorId) {
        if (userId == null) return 0;
        List<IssueChangeRequest> pending = issueChangeRequestMapper.selectList(
                new LambdaQueryWrapper<IssueChangeRequest>()
                        .eq(IssueChangeRequest::getApplicantId, userId)
                        .eq(IssueChangeRequest::getStatus, "PENDING")
                        .last("FOR UPDATE"));
        int count = 0;
        for (IssueChangeRequest row : pending) {
            Issue issue = issueMapper.selectById(row.getIssueId());
            markVoided(row, issue, reason, operatorId, "OFFBOARD");
            count++;
        }
        if (count > 0) {
            log.info("用户 {} 的待审变更申请已全部作废，共 {} 条（{}）", userId, count, reason);
        }
        return count;
    }

    /**
     * 现在"该管这条申请"的人：项目负责人 + 报告人 + 这个团队里带 team.manage 权限的人。
     *
     * <p>这个列表有三个用途：提交时通知谁、界面上写"会收到通知的人是谁"、
     * 以及判断"是不是一个人都没有"（那时候必须明说，而不是让人干等）。
     */
    public List<Long> reviewerCandidates(Issue issue) {
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        if (issue == null) return new ArrayList<>();
        Project project = RowCaches.project(projectMapper, issue.getProjectId());
        if (project != null && project.getOwnerId() != null) ids.add(project.getOwnerId());
        if (issue.getReporterId() != null) ids.add(issue.getReporterId());
        if (project != null && project.getTeamId() != null) {
            ids.addAll(teamAdminsOf(project.getTeamId()));
        }
        return new ArrayList<>(ids);
    }

    /** 团队里带 team.manage 的人（走 RBAC，和 isTeamAdmin 同一套判定） */
    private List<Long> teamAdminsOf(Long teamId) {
        List<Long> memberIds = teamMemberMapper.selectList(new LambdaQueryWrapper<TeamMember>()
                        .eq(TeamMember::getTeamId, teamId))
                .stream().map(TeamMember::getUserId).filter(Objects::nonNull).distinct().toList();
        if (memberIds.isEmpty()) return List.of();
        return new ArrayList<>(roleService.usersWithPermissionInScope(
                memberIds, AccessControlService.PERM_TEAM_ADMIN, "TEAM", teamId));
    }

    /** 账号现在还能不能登录（停用 / 删除之后为 false）—— 界面据此说"申请人已停用" */
    public boolean isActiveUser(Long userId) {
        if (userId == null) return false;
        User u = RowCaches.user(userMapper, userId);
        return u != null && UserAdminService.STATUS_ACTIVE.equals(u.getStatus());
    }

    /** 用户名：查不到就说"未知"，不编一个 id 冒充名字 */
    public String nameOf(Long userId) {
        if (userId == null) return "未知";
        User u = RowCaches.user(userMapper, userId);
        return u == null ? "未知" : u.getUsername();
    }

    private void writeAudit(Long operatorId, IssueChangeRequest request, String action, String detail) {
        ActivityLog log = new ActivityLog();
        log.setUserId(operatorId);
        log.setUsername(nameOf(operatorId));
        log.setTargetType("ISSUE_CHANGE_REQUEST");
        log.setTargetId(request.getId());
        log.setAction(action);
        log.setDetail(detail);
        activityLogService.save(log);
    }

    private void notifyOne(Long userId, String type, String title, String content, IssueChangeRequest request) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setRelatedId(request.getIssueId());
        n.setRelatedType("ISSUE");
        n.setIsRead(0);
        notificationService.create(n);
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }
}
