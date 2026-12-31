package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.ProjectDTO.ProjectVO;
import com.mimo.entity.*;
import com.mimo.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DeliveryReminderService {
    private final IssueMapper issues;
    private final IssueReviewMapper reviews;
    private final NotificationMapper notices;
    private final UserMapper users;
    private final ProjectService projects;
    private final ProjectAccessService access;
    private final NotificationService notifications;
    private final ObjectMapper json;

    public enum Kind {
        TASK("DELIVERY_TASK", "任务跟进"), REVIEW("TASK_REVIEW_NUDGE", "验收跟进");
        final String type;
        final String title;
        Kind(String type, String title) { this.type = type; this.title = title; }
    }

    public record Entry(Long id, String code, String title, String project, Kind kind,
                        String reason, Long recipientId, String recipient, boolean canRemind,
                        LocalDateTime lastSent, boolean resolved) {}

    private boolean open(Issue issue) {
        return issue != null && !"DONE".equals(issue.getStatus());
    }

    private Set<Long> dependencies(Issue issue) {
        String raw = issue.getDependencies();
        if (raw == null || raw.isBlank()) return Set.of();
        try {
            Long[] ids = json.readValue(raw, Long[].class);
            if (ids == null) return Set.of();
            return Arrays.stream(ids).filter(Objects::nonNull).filter(id -> !id.equals(issue.getId()))
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        } catch (JsonProcessingException invalidLegacyData) {
            return Set.of();
        }
    }

    private String taskRisk(Issue issue, Map<Long, Issue> scope, LocalDate today) {
        if (!open(issue)) return "";
        List<String> reasons = new ArrayList<>();
        if (issue.getDueDate() != null && issue.getDueDate().isBefore(today)) {
            reasons.add("逾期 · " + issue.getDueDate() + " 到期");
        }
        for (Long id : dependencies(issue)) {
            Issue dep = scope.get(id);
            if (open(dep) && issue.getProjectId().equals(dep.getProjectId())) {
                reasons.add("受阻 · 等待 " + dep.getIssueKey());
                break;
            }
        }
        return String.join(" / ", reasons);
    }

    private Map<Long, IssueReview> pending(Collection<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return reviews.selectList(new LambdaQueryWrapper<IssueReview>()
                .in(IssueReview::getIssueId, ids).eq(IssueReview::getStatus, "PENDING"))
                .stream().collect(Collectors.toMap(IssueReview::getIssueId, r -> r, (a,b) -> a));
    }

    private Long recipient(Issue issue, Kind kind, IssueReview review) {
        if (kind == Kind.TASK) return issue.getAssigneeId();
        return review != null && Objects.equals(review.getSubmitterId(), issue.getReporterId())
                ? null : issue.getReporterId();
    }

    private boolean active(User u) {
        return u != null && (u.getStatus() == null || "ACTIVE".equals(u.getStatus()));
    }

    private record Key(Long issue, String type, Long user) {}

    public List<Entry> list(Long actor) {
        Map<Long, ProjectVO> visible = projects.listByUser(actor).stream()
                .collect(Collectors.toMap(ProjectVO::getId, p -> p));
        if (visible.isEmpty()) return List.of();
        Map<Long, Issue> scope = issues.selectList(new LambdaQueryWrapper<Issue>()
                .select(Issue::getId, Issue::getProjectId, Issue::getTitle, Issue::getIssueKey,
                        Issue::getStatus, Issue::getDueDate, Issue::getAssigneeId, Issue::getReporterId, Issue::getDependencies)
                .in(Issue::getProjectId, visible.keySet()))
                .stream().collect(Collectors.toMap(Issue::getId, i -> i));
        if (scope.isEmpty()) return List.of();
        LocalDate today = LocalDate.now();
        Map<Long, IssueReview> waiting = pending(scope.keySet());
        Map<Key, LocalDateTime> history = new HashMap<>();
        for (Notification n : notices.selectList(new LambdaQueryWrapper<Notification>()
                .ge(Notification::getCreatedAt, today.minusDays(6).atStartOfDay())
                .eq(Notification::getRelatedType, "ISSUE")
                .in(Notification::getType, Kind.TASK.type, Kind.REVIEW.type)
                .in(Notification::getRelatedId, scope.keySet()))) {
            history.merge(new Key(n.getRelatedId(), n.getType(), n.getUserId()), n.getCreatedAt(),
                    (a,b) -> a.isAfter(b) ? a : b);
        }
        Set<Long> ids = new HashSet<>();
        for (Issue i : scope.values()) {
            ids.add(i.getAssigneeId());
            ids.add(i.getReporterId());
        }
        ids.remove(null);
        Map<Long, User> names = ids.isEmpty() ? Map.of() : users.selectBatchIds(ids)
                .stream().collect(Collectors.toMap(User::getId, u -> u));
        List<Entry> result = new ArrayList<>();
        for (Issue i : scope.values()) {
            ProjectVO p = visible.get(i.getProjectId());
            boolean owner = actor.equals(p.getOwnerId());
            IssueReview review = waiting.get(i.getId());
            for (Kind kind : Kind.values()) {
                Long to = recipient(i, kind, review);
                if (!owner && !actor.equals(to)) continue;
                String reason = kind == Kind.TASK ? taskRisk(i, scope, today) : review == null ? "" : "待验收";
                LocalDateTime sent = history.get(new Key(i.getId(), kind.type, to));
                if (reason.isEmpty() && sent == null) continue;
                User u = names.get(to);
                boolean canSend = owner && !actor.equals(to) && active(u) && !reason.isEmpty()
                        && (sent == null || sent.isBefore(today.atStartOfDay()));
                result.add(new Entry(i.getId(), i.getIssueKey(), i.getTitle(), p.getName(), kind,
                        reason, to, active(u) ? u.getUsername() : null, canSend, sent, reason.isEmpty()));
            }
        }
        result.sort(Comparator.comparing(Entry::resolved).thenComparing(Entry::id).thenComparing(Entry::kind));
        return result;
    }

    @Transactional
    public boolean remind(Long id, Kind kind, Long actor, Long expected) {
        Issue issue = issues.lockForTransition(id);
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        Project project = access.requireProject(issue.getProjectId(), actor);
        if (!actor.equals(project.getOwnerId())) throw new BusinessException(ResultCode.FORBIDDEN);
        LocalDate today = LocalDate.now();
        IssueReview review = kind == Kind.REVIEW ? pending(List.of(id)).get(id) : null;
        String reason;
        if (kind == Kind.TASK) {
            Set<Long> deps = dependencies(issue);
            Map<Long, Issue> scope = deps.isEmpty() ? Map.of() : issues.selectBatchIds(deps)
                    .stream().collect(Collectors.toMap(Issue::getId, i -> i));
            reason = taskRisk(issue, scope, today);
        } else {
            reason = review == null ? "" : "待验收";
        }
        if (reason.isEmpty()) throw new BusinessException(ResultCode.CONFLICT, "风险已解除，请刷新清单");
        Long to = recipient(issue, kind, review);
        if (to == null || !to.equals(expected) || actor.equals(to) || !active(users.selectById(to)) || !access.canAccessProject(project.getId(), to)) {
            throw new BusinessException(ResultCode.CONFLICT, "没有可提醒的接收人，请检查指派或验收资格");
        }
        // 同一工作项先加锁。使用当前读，避免并发事务用旧快照重复提醒。
        if (!notices.selectList(new LambdaQueryWrapper<Notification>()
                .eq(Notification::getUserId, to).eq(Notification::getType, kind.type)
                .eq(Notification::getRelatedType, "ISSUE").eq(Notification::getRelatedId, id)
                .ge(Notification::getCreatedAt, today.atStartOfDay()).last("LIMIT 1 FOR UPDATE")).isEmpty()) return false;
        Notification n = new Notification();
        n.setUserId(to);
        n.setRelatedId(id);
        n.setRelatedType("ISSUE");
        n.setType(kind.type);
        n.setTitle(kind.title);
        n.setContent("项目负责人提醒你处理 " + issue.getIssueKey() + " · " + reason);
        n.setIsRead(0);
        notifications.create(n);
        return true;
    }
}
