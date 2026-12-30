package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.RecycleBinDTO;
import com.mimo.dto.RecycleBinDTO.ColumnOption;
import com.mimo.dto.RecycleBinDTO.RestoreOptions;
import com.mimo.util.IssueTimerUtil;
import com.mimo.entity.ActivityLog;
import com.mimo.entity.Issue;
import com.mimo.entity.BoardColumn;
import com.mimo.util.BoardColumnRules;
import com.mimo.entity.Notification;
import com.mimo.entity.Project;
import com.mimo.entity.Sprint;
import com.mimo.entity.Team;
import com.mimo.entity.User;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.RecycleBinMapper;
import com.mimo.mapper.TeamMapper;
import com.mimo.mapper.UserMapper;
import com.mimo.support.RowCaches;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 回收站（v2.22.41）—— 让"删除"变成**可撤销**的。
 *
 * <p>它解决的是一个实测出来的硬伤：删一个项目之后数库，
 * `projects.deleted = 1`（软删）但 `board_columns` / `sprints` / `project_members` 全被**物理删掉**。
 * 也就是说"恢复"根本不存在，连补一个接口也救不回来 —— 恢复出来会是个空项目。
 *
 * <p>所以这个类的两条前提：
 * <ol>
 *   <li>删除动作改成**成套软删**（{@code ProjectService#deleteProject} / {@code SprintService#deleteSprint}
 *       / {@code IssueService#delete} 都只打墓碑 + 盖"谁、何时"），子表一律留着；</li>
 *   <li>这里负责"列出来 / 还原现场 / 真删干净"三件事，并且**每条都要说清数字**。</li>
 * </ol>
 *
 * <p>两条刻意的不做：
 * <ul>
 *   <li>**不承诺自动清理**。{@code retention-days} 只用来算"还剩几天"这个提示；
 *       到期**不会**自动物理删除（那需要一个定时任务，没做就不在界面上写）。</li>
 *   <li>**不把"彻底删除"给项目负责人**。恢复是"撤销"，可以给；彻底删除是"不可恢复"，只给
 *       系统管理员 / 团队管理员 —— 权限按后果分，而不是按"他是不是管这个项目"分。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecycleBinService {

    private final RecycleBinMapper recycleBinMapper;
    private final ProjectMapper projectMapper;
    private final TeamMapper teamMapper;
    private final UserMapper userMapper;
    private final AccessControlService accessControlService;
    private final ActivityLogService activityLogService;
    private final NotificationService notificationService;
    /** v2.22.45：彻底删除时要连磁盘文件一起清（附件行删了、文件还在 uploads/ 里是最典型的泄漏） */
    private final AttachmentService attachmentService;
    /** v2.22.45：彻底删除后，指向它的站内通知也该一起清（点开只会落到"不存在"） */
    private final com.mimo.mapper.NotificationMapper notificationMapper;
    /**
     * v2.22.45（BUG-249）：手动彻底删除也要写一行台账。
     *
     * <p>台账抽屉上写着「什么时候提醒过、什么时候真删了、删掉多少行，都在这儿」，
     * 清理那列还会区分「自动 / 手动」—— 但只有定时清理那条路写台账，
     * 用户在回收站里点"彻底删除"是**查不到**的。要么台账别这么说，要么补上。
     */
    private final com.mimo.mapper.RecyclePurgeLedgerMapper ledgerMapper;

    /** 保留期只用来算"还剩几天"，**不做自动清理**（做了才写，没做就不写）。 */
    @Value("${mimo.recycle-bin.retention-days:30}")
    private int retentionDays;

    public static final String TYPE_PROJECT = "PROJECT";
    public static final String TYPE_SPRINT = "SPRINT";
    public static final String TYPE_ISSUE = "ISSUE";

    /** 彻底删除时按 issue_id 清掉的从属表（清不干净就会留下指不到任何工作项的行）。 */
    private static final List<String> ISSUE_CHILD_TABLES = List.of(
            "attachments", "comments", "issue_change_requests", "issue_labels", "issue_reviews",
            "issue_versions", "work_logs");

    /** 彻底删除项目时按 project_id 清掉的从属表。 */
    private static final List<String> PROJECT_CHILD_TABLES = List.of(
            "workflows", "wiki_pages", "rag_documents", "reports", "calendar_events",
            "webhook_configs", "activity_logs", "approval_requests", "issue_key_sequences");

    // ══════════════════════════ 列表 ══════════════════════════

    public IPage<RecycleBinDTO.RecycleItemVO> list(String type, String keyword, int page, int size, Long me) {
        String t = normalizeType(type);
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Scope scope = scopeOf(me);

        if (TYPE_PROJECT.equals(t)) {
            long total = recycleBinMapper.countDeletedProjects(scope.all, me, scope.teamIds, kw);
            List<Project> rows = recycleBinMapper.selectDeletedProjects(
                    scope.all, me, scope.teamIds, kw, size, (page - 1) * size);
            List<RecycleBinDTO.RecycleItemVO> vos = new ArrayList<>();
            for (Project p : rows) vos.add(projectVO(p));
            return pageOf(page, size, total, vos);
        }
        if (TYPE_SPRINT.equals(t)) {
            long total = recycleBinMapper.countDeletedSprints(scope.all, me, scope.teamIds, kw);
            List<Sprint> rows = recycleBinMapper.selectDeletedSprints(
                    scope.all, me, scope.teamIds, kw, size, (page - 1) * size);
            List<RecycleBinDTO.RecycleItemVO> vos = new ArrayList<>();
            for (Sprint s : rows) vos.add(sprintVO(s));
            return pageOf(page, size, total, vos);
        }
        long total = recycleBinMapper.countDeletedIssues(scope.all, me, scope.teamIds, kw);
        List<Issue> rows = recycleBinMapper.selectDeletedIssues(
                scope.all, me, scope.teamIds, kw, size, (page - 1) * size);
        List<RecycleBinDTO.RecycleItemVO> vos = new ArrayList<>();
        for (Issue i : rows) vos.add(issueVO(i));
        return pageOf(page, size, total, vos);
    }

    /** 入口角标：三类各有多少条（顺带给出总数，界面上别让用户点三次才知道）。 */
    public RecycleBinDTO.RecycleCountVO counts(Long me) {
        Scope scope = scopeOf(me);
        RecycleBinDTO.RecycleCountVO vo = new RecycleBinDTO.RecycleCountVO();
        vo.setProjects(recycleBinMapper.countDeletedProjects(scope.all, me, scope.teamIds, null));
        vo.setSprints(recycleBinMapper.countDeletedSprints(scope.all, me, scope.teamIds, null));
        vo.setIssues(recycleBinMapper.countDeletedIssues(scope.all, me, scope.teamIds, null));
        return vo;
    }

    // ══════════════════════════ 恢复 ══════════════════════════

    /**
     * 还原一条记录。
     *
     * <p>还原的**不只是那一行**：删项目时被一起带走的工作项与迭代（同一个删除时间戳 + 操作人）
     * 会一起回来 —— 否则"恢复项目"又变成一个空壳，那就白做了这个回收站。
     */
    @Transactional
    public RecycleBinDTO.RestoreResult restore(String type, Long id, Long me) {
        return restore(type, id, me, null, null);
    }

    @Transactional
    public RecycleBinDTO.RestoreResult restore(String type, Long id, Long me, Long columnId, String sprintAction) {
        String t = normalizeType(type);
        if (TYPE_PROJECT.equals(t)) return restoreProject(id, me);
        if (TYPE_SPRINT.equals(t)) return restoreSprint(id, me);
        return restoreIssue(id, me, columnId, sprintAction);
    }

    private RecycleBinDTO.RestoreResult restoreProject(Long id, Long me) {
        Project p = recycleBinMapper.selectDeletedProject(id);
        if (p == null) {
            throw new BusinessException(ResultCode.NOT_FOUND,
                    "回收站里没有这个项目了（可能已经被彻底删除）");
        }
        requireScope(p.getTeamId(), p.getOwnerId(), me, "恢复");
        // 唯一键被活着的项目占着的话，恢复会让它"撞号" —— 说清楚，别让用户猜
        if (p.getKey() != null && recycleBinMapper.countLiveProjectWithKey(p.getKey(), id) > 0) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "已经有一个活着的项目用了同样的 key「" + p.getKey() + "」，先把它改掉再恢复这个");
        }

        int rows = recycleBinMapper.restoreProjectRow(id);
        if (rows == 0) {
            throw new BusinessException(ResultCode.CONFLICT, "这个项目不在回收站里（可能刚被恢复过）");
        }
        int issues = 0;
        int sprints = 0;
        if (p.getDeletedAt() != null) {
            issues = recycleBinMapper.restoreIssuesStamped(id, p.getDeletedBy(), p.getDeletedAt());
            sprints = recycleBinMapper.restoreSprintsStamped(id, p.getDeletedBy(), p.getDeletedAt());
        }
        // 老墓碑（v2.22.19 之前没有 deleted_at）没法按时间戳区分，按"没有时间"兜底还原
        issues += recycleBinMapper.restoreLegacyIssues(id);
        sprints += recycleBinMapper.restoreLegacySprints(id);
        RowCaches.invalidateAll();

        int related = recycleBinMapper.relatedRecordsOfProject(id);
        audit(me, "PROJECT", id, "RESTORE",
                "从回收站恢复项目：" + nameOf(p) + "（一起还原工作项 " + issues + " 个、迭代 " + sprints
                        + " 个、从属记录 " + related + " 条）");
        notify(p.getOwnerId(), "PROJECT_RESTORED", "项目已从回收站恢复",
                "「" + nameOf(p) + "」已经从回收站恢复，工作项 " + issues + " 个、迭代 " + sprints
                        + " 个、从属记录 " + related + " 条一起回来了。",
                id, "PROJECT");

        RecycleBinDTO.RestoreResult result = RecycleBinDTO.RestoreResults.project(id, nameOf(p), issues, sprints);
        result.setRestoredRelated(related);
        return result;
    }

    private RecycleBinDTO.RestoreResult restoreSprint(Long id, Long me) {
        Sprint s = recycleBinMapper.selectDeletedSprint(id);
        if (s == null) {
            throw new BusinessException(ResultCode.NOT_FOUND,
                    "回收站里没有这个迭代了（可能已经被彻底删除）");
        }
        Project p = projectMapper.selectById(s.getProjectId());
        if (p == null) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "这个迭代所属的项目还在回收站里。先恢复项目，再恢复它的迭代");
        }
        requireScope(p.getTeamId(), p.getOwnerId(), me, "恢复");
        if ("ACTIVE".equals(s.getStatus()) || Integer.valueOf(1).equals(s.getIsActive())) {
            if (projectMapper.lockForSprintStart(s.getProjectId()) == null
                    || recycleBinMapper.currentSprintId(s.getProjectId()) != null) {
                throw new BusinessException(ResultCode.CONFLICT, "无法恢复活动迭代，请检查项目并先完成当前迭代");
            }
        }
        int rows = recycleBinMapper.restoreSprintRow(id);
        if (rows == 0) {
            throw new BusinessException(ResultCode.CONFLICT, "这个迭代不在回收站里（可能刚被恢复过）");
        }
        RowCaches.invalidateAll();
        audit(me, "SPRINT", id, "RESTORE",
                "从回收站恢复迭代：" + s.getName() + "（所属项目 " + p.getName() + "）");
        return RecycleBinDTO.RestoreResults.sprint(id, s.getName());
    }

    private Issue requireDeletedIssue(Long id, Long me) {
        Issue i = recycleBinMapper.selectDeletedIssue(id);
        if (i == null) {
            throw new BusinessException(ResultCode.NOT_FOUND,
                    "回收站里没有这张卡了（可能已经被彻底删除）");
        }
        Project p = projectMapper.selectById(i.getProjectId());
        if (p == null) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "这张卡所属的项目还在回收站里。先恢复项目，它名下的卡会一起回来");
        }
        requireScope(p.getTeamId(), p.getOwnerId(), me, "恢复");
        return i;
    }

    public RestoreOptions restoreOptions(Long id, Long me) {
        return targets(requireDeletedIssue(id, me), false).options();
    }

    private record Targets(RestoreOptions options, List<BoardColumn> columns) {}

    private Targets targets(Issue issue, boolean lock) {
        Long projectId = issue.getProjectId();
        List<BoardColumn> columns = recycleBinMapper.restoreColumns(projectId, lock);
        boolean completed = "DONE".equals(issue.getStatus());
        // 历史数据的空列按看板首列展示。首列也没有时必须先建列。
        boolean columnMissing = issue.getColumnId() == null ? columns.isEmpty()
                : columns.stream().noneMatch(c -> c.getId().equals(issue.getColumnId()));
        List<BoardColumn> eligible = columnMissing ? columns.stream()
                .filter(c -> BoardColumnRules.isTerminal(c) == completed).toList() : List.of();
        Sprint sprint = issue.getSprintId() == null ? null
                : recycleBinMapper.restoreSprintTarget(projectId, issue.getSprintId(), lock);
        boolean canRestore = sprint != null && Integer.valueOf(1).equals(sprint.getDeleted());
        boolean sprintMissing = issue.getSprintId() != null && (sprint == null || canRestore);
        return new Targets(new RestoreOptions(columnMissing, sprintMissing, canRestore, completed,
                eligible.stream().map(c -> new ColumnOption(c.getId(), c.getName())).toList()), eligible);
    }

    private RecycleBinDTO.RestoreResult restoreIssue(Long id, Long me, Long columnId, String sprintAction) {
        Issue i = requireDeletedIssue(id, me);
        Targets targets = targets(i, true);
        RestoreOptions options = targets.options();
        if ((!options.columnMissing() && columnId != null) || (!options.sprintMissing() && sprintAction != null)) {
            throw new BusinessException(ResultCode.CONFLICT, "原位置仍可用，请刷新回收站后按原位置恢复");
        }
        String detail = "";
        if (options.columnMissing()) {
            BoardColumn target = targets.columns().stream().filter(c -> c.getId().equals(columnId))
                    .findFirst().orElseThrow(() -> new BusinessException(ResultCode.CONFLICT,
                            "原列已失效，请选择本项目的" + (options.completed() ? "终态列" : "非终态列")));
            String oldStatus = i.getStatus();
            i.setColumnId(columnId);
            i.setStatus(BoardService.columnToStatus(target));
            IssueTimerUtil.apply(i, oldStatus);
            detail += "，改放到「" + target.getName() + "」";
        }
        if (options.sprintMissing()) {
            if ("BACKLOG".equals(sprintAction)) {
                i.setSprintId(null);
                detail += "，退回 Backlog";
            } else if ("RESTORE".equals(sprintAction) && options.canRestoreSprint()) {
                restoreSprint(i.getSprintId(), me);
                detail += "，一并恢复原迭代 #" + i.getSprintId();
            } else {
                throw new BusinessException(ResultCode.CONFLICT, "原迭代已失效，请重新选择恢复方式");
            }
        }
        // v2.22.45：先把"跟着一起回来"的条数数出来（删卡不再硬删子表，所以这里数到的就是真数）
        int related = recycleBinMapper.relatedRecordsOfIssue(id);
        int rows = recycleBinMapper.restoreIssueRow(i);
        if (rows == 0) {
            throw new BusinessException(ResultCode.CONFLICT, "这张卡不在回收站里（可能刚被恢复过）");
        }
        RowCaches.invalidateAll();
        audit(me, "ISSUE", id, "RESTORE",
                "从回收站恢复工作项：" + issueKeyOf(i) + "「" + i.getTitle() + "」（连同从属记录 "
                        + related + " 条）" + detail);
        RecycleBinDTO.RestoreResult result = RecycleBinDTO.RestoreResults.issue(id, i.getTitle());
        result.setRestoredRelated(related);
        if ("RESTORE".equals(sprintAction)) result.setRestoredSprints(1);
        return result;
    }

    // ══════════════════════════ 彻底删除 ══════════════════════════

    /**
     * 彻底删除（真物理删除，**不可恢复**）。
     *
     * <p>权限比恢复严一档：只给系统管理员 / 团队管理员。理由很简单 ——
     * 恢复是"撤销"，负责人也该能做；彻底删除是"数据没了"，不能只凭"他是这个项目的负责人"。
     */
    @Transactional
    public RecycleBinDTO.PurgeResult purge(String type, Long id, Long me) {
        String t = normalizeType(type);
        RecycleBinDTO.PurgeResult r;
        if (TYPE_PROJECT.equals(t)) r = purgeProject(id, me, true);
        else if (TYPE_SPRINT.equals(t)) r = purgeSprint(id, me, true);
        else r = purgeIssue(id, me, true);
        // v2.22.45（BUG-249）：手动删的也要留痕 —— 否则台账里永远只有定时任务删的那些
        writeManualLedger(r, me);
        return r;
    }

    /**
     * 以**系统身份**彻底删除（v2.22.42 保留期清理用）。
     *
     * <p>定时任务里没有"当前用户"，所以这里**不做权限判断** —— 权限的边界改由调用方守：
     * 只有两条路会走进来，① 定时任务（按配置的保留期），② 管理员显式点"现在清理一次"。
     * 审计照写，用户名记「系统」。
     */
    @Transactional
    public RecycleBinDTO.PurgeResult purgeAsSystem(String type, Long id) {
        String t = normalizeType(type);
        if (TYPE_PROJECT.equals(t)) return purgeProject(id, null, false);
        if (TYPE_SPRINT.equals(t)) return purgeSprint(id, null, false);
        return purgeIssue(id, null, false);
    }

    /** 保留期（天）—— 界面上"还剩几天"与清理策略用的是同一个数 */
    public int retentionDays() {
        return retentionDays;
    }

    private RecycleBinDTO.PurgeResult purgeProject(Long id, Long me, boolean enforce) {
        Project p = recycleBinMapper.selectDeletedProject(id);
        if (p == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "回收站里没有这个项目了");
        }
        if (enforce) requirePurgeScope(p.getTeamId(), me);

        // v2.22.45（BUG-246）：删行之前先把 issueId 取出来 —— 附件文件在磁盘上，只能按 issueId 找。
        // 以前这里只按表删行，文件永远留在 uploads/（实测：删干净之后磁盘上还有文件）。
        List<Long> issueIds = recycleBinMapper.issueIdsOfProject(id);
        int files = attachmentService.deleteFilesByIssues(issueIds);

        int related = 0;
        for (String table : ISSUE_CHILD_TABLES) {
            related += recycleBinMapper.hardDeleteIssueChildren(table, id);
        }
        // 指向这些卡的站内通知也一起清：卡没了，通知点开只会落到"不存在"
        related += clearIssueNotifications(issueIds);
        related += notificationMapper.delete(new LambdaQueryWrapper<com.mimo.entity.Notification>()
                .eq(com.mimo.entity.Notification::getRelatedType, "PROJECT")
                .eq(com.mimo.entity.Notification::getRelatedId, id));
        int issues = recycleBinMapper.hardDeleteIssuesOfProject(id);
        int sprints = recycleBinMapper.hardDeleteSprintsOfProject(id);
        // 迭代的快照表是按 sprint_id 的，先按项目名下的迭代清
        related += recycleBinMapper.hardDeleteDeliveryOfProject(id);
        int columns = recycleBinMapper.hardDeleteColumns(id);
        int members = recycleBinMapper.hardDeleteMembers(id);
        for (String table : PROJECT_CHILD_TABLES) {
            related += recycleBinMapper.hardDeleteProjectChildren(table, id);
        }
        recycleBinMapper.hardDeleteProject(id);
        RowCaches.invalidateAll();

        audit(me, "PROJECT", id, "PURGE",
                "彻底删除项目：" + nameOf(p) + "（工作项 " + issues + " 个、迭代 " + sprints
                        + " 个、看板列 " + columns + " 个、成员 " + members + " 条、从属记录 " + related
                        + " 条、磁盘文件 " + files + " 个）");

        RecycleBinDTO.PurgeResult r = new RecycleBinDTO.PurgeResult();
        r.setType(TYPE_PROJECT);
        r.setId(id);
        r.setName(nameOf(p));
        r.setRemovedIssues(issues);
        r.setRemovedSprints(sprints);
        r.setRemovedColumns(columns);
        r.setRemovedMembers(members);
        r.setRemovedRelated(related);
        r.setRemovedFiles(files);
        return r;
    }

    private RecycleBinDTO.PurgeResult purgeSprint(Long id, Long me, boolean enforce) {
        Sprint s = recycleBinMapper.selectDeletedSprint(id);
        if (s == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "回收站里没有这个迭代了");
        }
        if (enforce) requirePurgeScope(projectTeamOf(s.getProjectId()), me);

        int related = recycleBinMapper.hardDeleteBurndownOfSprint(id)
                + recycleBinMapper.hardDeleteDeliveryOfSprint(id);
        recycleBinMapper.hardDeleteSprint(id);
        RowCaches.invalidateAll();

        audit(me, "SPRINT", id, "PURGE",
                "彻底删除迭代：" + s.getName() + "（连带快照 " + related + " 条）");
        RecycleBinDTO.PurgeResult r = new RecycleBinDTO.PurgeResult();
        r.setType(TYPE_SPRINT);
        r.setId(id);
        r.setName(s.getName());
        r.setRemovedRelated(related);
        return r;
    }

    private RecycleBinDTO.PurgeResult purgeIssue(Long id, Long me, boolean enforce) {
        Issue i = recycleBinMapper.selectDeletedIssue(id);
        if (i == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "回收站里没有这张卡了");
        }
        if (enforce) requirePurgeScope(projectTeamOf(i.getProjectId()), me);

        // v2.22.45（BUG-246）：附件文件在磁盘上，只能按 issueId 找 —— 先删文件，再删行。
        int files = attachmentService.deleteFilesByIssues(List.of(id));

        int related = 0;
        for (String table : ISSUE_CHILD_TABLES) {
            related += recycleBinMapper.hardDeleteChildrenOfIssue(table, id);
        }
        // v2.22.45：删卡不再顺手删通知（那样"恢复"回来就没了），所以改从这里清 ——
        // 彻底删除之后这些通知点开只会落到"不存在"，留着就是垃圾。
        related += clearIssueNotifications(List.of(id));
        recycleBinMapper.hardDeleteIssue(id);
        RowCaches.invalidateAll();

        audit(me, "ISSUE", id, "PURGE",
                "彻底删除工作项：" + issueKeyOf(i) + "「" + i.getTitle() + "」（连带从属记录 " + related
                        + " 条、磁盘文件 " + files + " 个）");
        RecycleBinDTO.PurgeResult r = new RecycleBinDTO.PurgeResult();
        r.setType(TYPE_ISSUE);
        r.setId(id);
        r.setName(i.getTitle());
        r.setRemovedRelated(related);
        r.setRemovedFiles(files);
        return r;
    }

    /**
     * 手动彻底删除补一行台账（有就更新，没有就新建）。
     *
     * <p>为什么 upsert：这条墓碑可能已经被"提醒"阶段写过一行（`noticedAt` 那条），
     * 那时该更新它而不是再插一行 —— 一张墓碑在台账里应该只有一行。
     */
    private void writeManualLedger(RecycleBinDTO.PurgeResult r, Long me) {
        if (r == null || r.getType() == null || r.getId() == null) return;
        LocalDateTime now = LocalDateTime.now();
        com.mimo.entity.RecyclePurgeLedger row = ledgerMapper.selectOne(
                new LambdaQueryWrapper<com.mimo.entity.RecyclePurgeLedger>()
                        .eq(com.mimo.entity.RecyclePurgeLedger::getTargetType, r.getType())
                        .eq(com.mimo.entity.RecyclePurgeLedger::getTargetId, r.getId()));
        if (row == null) {
            row = new com.mimo.entity.RecyclePurgeLedger();
            row.setTargetType(r.getType());
            row.setTargetId(r.getId());
            row.setTargetName(r.getName());
            row.setNoticedAt(now);
            row.setNoticeReason("手动彻底删除（没有提前提醒）");
            row.setDeletedAt(now);
        }
        row.setPurgedAt(now);
        row.setTriggerType("MANUAL");
        row.setOperatorId(me);
        row.setRemovedIssues(r.getRemovedIssues());
        row.setRemovedSprints(r.getRemovedSprints());
        row.setRemovedColumns(r.getRemovedColumns());
        row.setRemovedMembers(r.getRemovedMembers());
        row.setRemovedRelated(r.getRemovedRelated());
        row.setRemovedFiles(r.getRemovedFiles());
        if (row.getId() == null) ledgerMapper.insert(row);
        else ledgerMapper.updateById(row);
    }

    /** 清掉指向这些工作项的站内通知（彻底删除时用；删卡时不删，否则恢复回来就少了通知） */
    private int clearIssueNotifications(List<Long> issueIds) {
        if (issueIds == null || issueIds.isEmpty()) return 0;
        return notificationMapper.delete(new LambdaQueryWrapper<com.mimo.entity.Notification>()
                .eq(com.mimo.entity.Notification::getRelatedType, "ISSUE")
                .in(com.mimo.entity.Notification::getRelatedId, issueIds));
    }

    // ══════════════════════════ 内部 ══════════════════════════

    private record Scope(boolean all, List<Long> teamIds) {
    }

    /** 我能看见哪些团队的回收站：系统管理员看全部；团队管理员看自己管的团队；其余人按"负责人"看。 */
    private Scope scopeOf(Long me) {
        if (accessControlService.isSystemAdmin(me)) return new Scope(true, List.of());
        Map<Long, String> teams = adminTeamsOf(me);
        return new Scope(false, new ArrayList<>(teams.keySet()));
    }

    private Map<Long, String> adminTeamsOf(Long me) {
        Map<Long, String> map = new HashMap<>();
        for (Team t : teamMapper.selectList(new LambdaQueryWrapper<Team>())) {
            if (accessControlService.isTeamAdmin(me, t.getId())) map.put(t.getId(), t.getName());
        }
        return map;
    }

    private void requireScope(Long teamId, Long ownerId, Long me, String action) {
        if (accessControlService.isSystemAdmin(me)) return;
        if (ownerId != null && ownerId.equals(me)) return;
        if (teamId != null && accessControlService.isTeamAdmin(me, teamId)) return;
        throw new BusinessException(ResultCode.FORBIDDEN,
                "只有系统管理员、团队管理员或这个项目的负责人能" + action + "它");
    }

    private void requirePurgeScope(Long teamId, Long me) {
        if (accessControlService.isSystemAdmin(me)) return;
        if (teamId != null && accessControlService.isTeamAdmin(me, teamId)) return;
        throw new BusinessException(ResultCode.FORBIDDEN,
                "彻底删除只给系统管理员或团队管理员 —— 恢复是撤销，谁都能做；彻底删除是把数据删没了，"
                        + "不能只凭\"他是这个项目的负责人\"");
    }

    private Long projectTeamOf(Long projectId) {
        if (projectId == null) return null;
        Project p = projectMapper.selectById(projectId);
        return p == null ? null : p.getTeamId();
    }

    private String normalizeType(String type) {
        if (type == null) throw new BusinessException(ResultCode.BAD_REQUEST, "没说是哪一类（项目 / 迭代 / 工作项）");
        String t = type.trim().toUpperCase();
        if (!List.of(TYPE_PROJECT, TYPE_SPRINT, TYPE_ISSUE).contains(t)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "「" + type + "」不是回收站里的类型。可选：PROJECT（项目）/ SPRINT（迭代）/ ISSUE（工作项）");
        }
        return t;
    }

    private <T> void fillCommon(RecycleBinDTO.RecycleItemVO vo, Long teamId, Long projectId) {
        vo.setTeamId(teamId);
        if (teamId != null) {
            Team t = teamMapper.selectById(teamId);
            vo.setTeamName(t == null ? null : t.getName());
        }
        if (projectId != null) {
            Project p = RowCaches.project(projectMapper, projectId);
            vo.setProjectId(projectId);
            vo.setProjectName(p == null ? null : p.getName());
        }
        vo.setRetentionDays(retentionDays);
    }

    private void fillDeleted(RecycleBinDTO.RecycleItemVO vo, LocalDateTime deletedAt, Long deletedBy) {
        vo.setDeletedAt(deletedAt);
        vo.setDeletedBy(deletedBy);
        if (deletedBy != null) {
            User u = RowCaches.user(userMapper, deletedBy);
            // 删的人自己也注销了/被删了 —— 显示"未知"，不编一个名字出来
            vo.setDeletedByName(u == null ? "未知" : u.getUsername());
        } else {
            vo.setDeletedByName("未知");
        }
        if (deletedAt == null) {
            vo.setDaysLeft(retentionDays);
        } else {
            long passed = Duration.between(deletedAt, LocalDateTime.now()).toDays();
            vo.setDaysLeft(Math.max(0, retentionDays - passed));
        }
    }

    private RecycleBinDTO.RecycleItemVO projectVO(Project p) {
        RecycleBinDTO.RecycleItemVO vo = new RecycleBinDTO.RecycleItemVO();
        vo.setType(TYPE_PROJECT);
        vo.setId(p.getId());
        vo.setName(p.getName());
        vo.setSubtitle(p.getKey());
        fillCommon(vo, p.getTeamId(), null);
        fillDeleted(vo, p.getDeletedAt(), p.getDeletedBy());
        vo.setRestorable(true);
        return vo;
    }

    private RecycleBinDTO.RecycleItemVO sprintVO(Sprint s) {
        RecycleBinDTO.RecycleItemVO vo = new RecycleBinDTO.RecycleItemVO();
        vo.setType(TYPE_SPRINT);
        vo.setId(s.getId());
        vo.setName(s.getName());
        Project p = RowCaches.project(projectMapper, s.getProjectId());
        vo.setSubtitle(p == null ? "所属项目已不在" : p.getName() + " · " + s.getStatus());
        fillCommon(vo, p == null ? null : p.getTeamId(), s.getProjectId());
        fillDeleted(vo, s.getDeletedAt(), s.getDeletedBy());
        vo.setRestorable(true);
        return vo;
    }

    private RecycleBinDTO.RecycleItemVO issueVO(Issue i) {
        RecycleBinDTO.RecycleItemVO vo = new RecycleBinDTO.RecycleItemVO();
        vo.setType(TYPE_ISSUE);
        vo.setId(i.getId());
        vo.setName(i.getTitle());
        Project p = RowCaches.project(projectMapper, i.getProjectId());
        vo.setSubtitle(issueKeyOf(i) + (p == null ? "" : " · " + p.getName()));
        fillCommon(vo, p == null ? null : p.getTeamId(), i.getProjectId());
        fillDeleted(vo, i.getDeletedAt(), i.getDeletedBy());
        vo.setRestorable(true);
        return vo;
    }

    private IPage<RecycleBinDTO.RecycleItemVO> pageOf(int page, int size,
                                                     long total, List<RecycleBinDTO.RecycleItemVO> rows) {
        Page<RecycleBinDTO.RecycleItemVO> p = new Page<>(page, size);
        p.setTotal(total);
        p.setRecords(rows);
        return p;
    }

    private String nameOf(Project p) {
        return p.getName() == null ? ("项目 #" + p.getId()) : p.getName();
    }

    private String issueKeyOf(Issue i) {
        return i.getIssueKey() == null ? ("#" + i.getId()) : i.getIssueKey();
    }

    private void audit(Long me, String targetType, Long targetId, String action, String detail) {
        User operator = me == null ? null : userMapper.selectById(me);
        ActivityLog entry = new ActivityLog();
        entry.setUserId(me);
        entry.setUsername(operator == null ? "系统" : operator.getUsername());
        entry.setTargetType(targetType);
        entry.setTargetId(targetId);
        entry.setAction(action);
        entry.setDetail(detail);
        activityLogService.save(entry);
    }

    private void notify(Long userId, String type, String title, String content,
                        Long relatedId, String relatedType) {
        if (userId == null) return;
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setRelatedId(relatedId);
        n.setRelatedType(relatedType);
        n.setIsRead(0);
        notificationService.create(n);
    }
}
