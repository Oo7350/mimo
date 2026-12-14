package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.RecycleBinDTO;
import com.mimo.dto.RecycleBinDTO.PurgePlanItemVO;
import com.mimo.dto.RecycleBinDTO.PurgePolicyVO;
import com.mimo.dto.RecycleBinDTO.PurgeResult;
import com.mimo.dto.RecycleBinDTO.PurgeRunResult;
import com.mimo.entity.ActivityLog;
import com.mimo.entity.Issue;
import com.mimo.entity.Notification;
import com.mimo.entity.Project;
import com.mimo.entity.RecyclePurgeLedger;
import com.mimo.entity.Sprint;
import com.mimo.entity.User;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.RecycleBinMapper;
import com.mimo.mapper.RecyclePurgeLedgerMapper;
import com.mimo.mapper.UserMapper;
import com.mimo.support.RowCaches;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 保留期策略与到期清理（v2.22.42）。
 *
 * <p>v2.22.41 的回收站只敢在界面上写「还剩 N 天 · 不自动清理」—— 因为确实没有清理，
 * 那时候写"到期自动清理"就是撒谎。<b>这一轮把它做成真的</b>，并且补上自动删数据必须先有的三件事：
 *
 * <ol>
 *   <li><b>预告</b>：到期前 {@code notice-days} 天给相关的人发一条通知（同一行只发一次，靠台账去重）；</li>
 *   <li><b>台账</b>：每一条"什么时候、以什么理由（到期 / 手动）、删掉了多少行"都留痕，
 *       界面和审计都能查 —— 自动删东西最怕的就是"东西没了，但没人说得清什么时候没的"；</li>
 *   <li><b>可以问"现在会删什么"</b>：{@link #plan(Integer)} 返回真实清单，
 *       管理员随时能在删之前看清楚（后台也用它做 dry-run）。</li>
 * </ol>
 *
 * <p>三条刻意的边界：
 * <ul>
 *   <li><b>默认关闭</b>（{@code mimo.recycle-bin.auto-purge-enabled=false}）：
 *       升级之后自己开始删数据不是"特性"，是事故。关着的时候界面必须写"数据不会自己消失"。</li>
 *   <li><b>只清 {@code deleted_at} 有值的</b>：老墓碑（v2.22.19 之前没有删除时间）算不出保留期，
 *       一律不动 —— 宁可让它一直留着，也不能凭猜把它删了。</li>
 *   <li><b>手动"现在清一次"只给系统管理员</b>：它以系统身份跨团队执行，
 *       团队管理员能让它清自己团队的东西、但没法阻止它清别人团队的 —— 所以不给。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecycleBinPurgeService {

    private final RecycleBinMapper recycleBinMapper;
    private final RecyclePurgeLedgerMapper ledgerMapper;
    private final RecycleBinService recycleBinService;
    private final ProjectMapper projectMapper;
    private final UserMapper userMapper;
    private final NotificationService notificationService;
    private final ActivityLogService activityLogService;
    private final AccessControlService accessControlService;

    @Value("${mimo.recycle-bin.retention-days:30}")
    private int retentionDays;

    @Value("${mimo.recycle-bin.auto-purge-enabled:false}")
    private boolean autoPurgeEnabled;

    @Value("${mimo.recycle-bin.notice-days:3}")
    private int noticeDays;

    @Value("${mimo.recycle-bin.purge-cron:0 30 3 * * *}")
    private String purgeCron;

    /** 一次运行最多处理多少条（防止配置写错时一个请求扫全表） */
    private static final int BATCH_LIMIT = 200;

    // ══════════════════════════ 策略 ══════════════════════════

    public PurgePolicyVO policy() {
        PurgePolicyVO vo = new PurgePolicyVO();
        vo.setAutoPurgeEnabled(autoPurgeEnabled);
        vo.setRetentionDays(retentionDays);
        vo.setNoticeDays(noticeDays);
        vo.setCron(purgeCron);
        if (autoPurgeEnabled) {
            vo.setNextRunAt(nextRunAt());
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retentionDays);
        vo.setOverdueCount(countExpired(cutoff));
        vo.setNoticedCount(ledgerMapper.selectCount(new LambdaQueryWrapper<RecyclePurgeLedger>()
                .isNotNull(RecyclePurgeLedger::getNoticedAt)
                .isNull(RecyclePurgeLedger::getPurgedAt)));
        return vo;
    }

    /** 下次执行时间：从 cron 推。算不出来就返回 null（界面显示"未排期"，不编一个时间） */
    private String nextRunAt() {
        try {
            CronExpression cron = CronExpression.parse(purgeCron);
            LocalDateTime next = cron.next(LocalDateTime.now());
            return next == null ? null : next.toString();
        } catch (IllegalArgumentException e) {
            log.warn("清理 cron 表达式不合法，自动清理不会按时跑：{}", purgeCron);
            return null;
        }
    }

    // ══════════════════════════ 计划（"现在会删什么"） ══════════════════════════

    /**
     * 清理计划：按 {@code olderThanDays}（不传 = 策略里的保留期）列出**真的会被清掉**的那些。
     * 这个接口存在的意义就是"删之前先能看清"，所以它返回的是即将被删的原样清单。
     */
    public List<PurgePlanItemVO> plan(Integer olderThanDays) {
        int days = olderThanDays == null ? retentionDays : Math.max(0, olderThanDays);
        LocalDateTime cutoff = LocalDateTime.now().minusDays(days);
        List<Item> items = collect(cutoff);
        List<PurgePlanItemVO> vos = new ArrayList<>();
        for (Item it : items) {
            vos.add(toPlan(it, cutoff));
        }
        return vos;
    }

    /**
     * 台账分页：最近发生了什么（提醒 / 清理），一条条可查。
     *
     * <p>只按 `purged_at` 或 `noticed_at` 有值的行给出来 —— 从没提醒也没清过的空台账行
     * （被恢复/手动删掉的墓碑留下的）对"事后追账"没有意义，列出来只会让人误以为它被清理过。
     */
    public IPage<RecycleBinDTO.PurgeLedgerVO> ledger(int page, int size, String keyword, String type, Long me) {
        requireManager(me);
        LambdaQueryWrapper<RecyclePurgeLedger> qw = new LambdaQueryWrapper<RecyclePurgeLedger>()
                .and(w -> w.isNotNull(RecyclePurgeLedger::getPurgedAt)
                        .or().isNotNull(RecyclePurgeLedger::getNoticedAt))
                .like(keyword != null && !keyword.isBlank(), RecyclePurgeLedger::getTargetName, keyword)
                .eq(type != null && !type.isBlank(), RecyclePurgeLedger::getTargetType,
                        type == null ? null : type.trim().toUpperCase())
                .orderByDesc(RecyclePurgeLedger::getId);
        Page<RecyclePurgeLedger> p = new Page<>(page, size);
        IPage<RecyclePurgeLedger> rows = ledgerMapper.selectPage(p, qw);
        List<RecycleBinDTO.PurgeLedgerVO> vos = new ArrayList<>();
        for (RecyclePurgeLedger l : rows.getRecords()) {
            RecycleBinDTO.PurgeLedgerVO vo = new RecycleBinDTO.PurgeLedgerVO();
            vo.setId(l.getId());
            vo.setType(l.getTargetType());
            vo.setTargetId(l.getTargetId());
            vo.setName(l.getTargetName());
            vo.setDeletedAt(l.getDeletedAt());
            vo.setNoticedAt(l.getNoticedAt());
            vo.setNoticeReason(l.getNoticeReason());
            vo.setPurgedAt(l.getPurgedAt());
            vo.setTriggerType(l.getTriggerType());
            vo.setOperatorId(l.getOperatorId());
            if (l.getOperatorId() != null) {
                User u = RowCaches.user(userMapper, l.getOperatorId());
                vo.setOperatorName(u == null ? "未知" : u.getUsername());
            } else if (l.getPurgedAt() != null) {
                vo.setOperatorName("系统");
            }
            vo.setRemovedIssues(nz(l.getRemovedIssues()));
            vo.setRemovedSprints(nz(l.getRemovedSprints()));
            vo.setRemovedColumns(nz(l.getRemovedColumns()));
            vo.setRemovedMembers(nz(l.getRemovedMembers()));
            vo.setRemovedRelated(nz(l.getRemovedRelated()));
            vo.setRemovedFiles(nz(l.getRemovedFiles()));
            vos.add(vo);
        }
        Page<RecycleBinDTO.PurgeLedgerVO> out = new Page<>(page, size);
        out.setTotal(rows.getTotal());
        out.setRecords(vos);
        return out;
    }

    private int nz(Integer v) {
        return v == null ? 0 : v;
    }

    // ══════════════════════════ 执行 ══════════════════════════

    /** 定时任务入口：**开关关着就什么也不做**（并且在日志里说清是因为关着） */
    public void runScheduled() {
        if (!autoPurgeEnabled) {
            log.debug("回收站自动清理没开（mimo.recycle-bin.auto-purge-enabled=false），跳过");
            return;
        }
        try {
            PurgeRunResult r = run(null, false, null, "AUTO");
            log.info("回收站自动清理完成：{}", r.getSummary());
        } catch (RuntimeException e) {
            // 定时任务不能把异常往上抛（会把调度线程带崩），但必须留痕
            log.error("回收站自动清理失败", e);
        }
    }

    /**
     * 跑一次清理（或只预览）。
     *
     * @param olderThanDays 覆盖保留期；{@code null} = 用策略里的值
     * @param dryRun        true 只算不删（返回"将要删什么"）
     * @param operatorId    手动执行的人；自动清理传 null
     * @param trigger       AUTO / MANUAL
     */
    @Transactional
    public PurgeRunResult run(Integer olderThanDays, boolean dryRun, Long operatorId, String trigger) {
        int days = olderThanDays == null ? retentionDays : Math.max(0, olderThanDays);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cutoff = now.minusDays(days);

        List<Item> expired = collect(cutoff);
        PurgeRunResult result = new PurgeRunResult();
        result.setTrigger(trigger);
        result.setDryRun(dryRun);
        result.setRetentionDays(days);
        result.setCutoff(cutoff);
        result.setPlanned(expired.size());

        List<PurgePlanItemVO> plan = new ArrayList<>();
        int noticed = 0;
        int purged = 0;
        int skipped = 0;
        int issues = 0;
        int sprints = 0;
        int columns = 0;
        int members = 0;
        int related = 0;
        int files = 0;

        // ── 阶段一：提醒（到期前 noticeDays 天内、还没提醒过的）──
        for (Item it : itemsToNotice(now, days)) {
            if (dryRun) {
                noticed++;
                continue;
            }
            RecyclePurgeLedger ledger = ledgerOf(it);
            if (ledger.getNoticedAt() != null || ledger.getPurgedAt() != null) continue;
            ledger.setNoticedAt(now);
            ledger.setNoticeReason("到期前 " + noticeDays + " 天提醒（保留期 " + days + " 天）");
            ledgerMapper.updateById(ledger);
            notifyOwner(it, "RECYCLE_NOTICE",
                    "「" + it.name + "」快被清掉了（还剩 " + daysLeftOf(it, now) + " 天）",
                    "它在回收站里已经放了 " + ageDaysOf(it, now) + " 天，超过保留期（" + days
                            + " 天）后会被自动彻底删除，删除后不可恢复。想留着就先去回收站恢复它。");
            noticed++;
        }

        // ── 阶段二：清理 ──
        for (Item it : expired) {
            PurgePlanItemVO vo = toPlan(it, cutoff);
            plan.add(vo);
            if (dryRun) {
                continue;
            }
            RecyclePurgeLedger ledger = ledgerOf(it);
            if (ledger.getPurgedAt() != null) {
                skipped++;   // 台账说已经清过（重跑 / 并发），不重复删
                continue;
            }
            PurgeResult r;
            try {
                r = recycleBinService.purgeAsSystem(it.type, it.id);
            } catch (BusinessException e) {
                // 已经不在了（比如项目被先清掉，它的迭代/卡跟着没了）：记"跳过"，不算失败
                skipped++;
                continue;
            }
            ledger.setPurgedAt(now);
            ledger.setTriggerType(trigger);
            ledger.setOperatorId(operatorId);
            ledger.setRemovedIssues(r.getRemovedIssues());
            ledger.setRemovedSprints(r.getRemovedSprints());
            ledger.setRemovedColumns(r.getRemovedColumns());
            ledger.setRemovedMembers(r.getRemovedMembers());
            ledger.setRemovedRelated(r.getRemovedRelated());
            ledger.setRemovedFiles(r.getRemovedFiles());
            if (ledger.getNoticedAt() == null) {
                ledger.setNoticedAt(now);
                ledger.setNoticeReason("清理时才知道要删（补记，未提前通知）");
            }
            ledgerMapper.updateById(ledger);
            purged++;
            issues += r.getRemovedIssues();
            sprints += r.getRemovedSprints();
            columns += r.getRemovedColumns();
            members += r.getRemovedMembers();
            related += r.getRemovedRelated();
            files += r.getRemovedFiles();
            notifyOwner(it, "RECYCLE_PURGED",
                    "「" + it.name + "」已被彻底删除",
                    "它在回收站里放满了 " + days + " 天，已经按保留期策略彻底删除，数据不可恢复。"
                            + "（更早的一条通知里说过这件事。）");
        }

        result.setNoticed(noticed);
        result.setPurged(purged);
        result.setSkipped(skipped);
        result.setRemovedIssues(issues);
        result.setRemovedSprints(sprints);
        result.setRemovedColumns(columns);
        result.setRemovedMembers(members);
        result.setRemovedRelated(related);
        result.setRemovedFiles(files);
        result.setItems(plan);
        result.setSummary(summaryOf(result, days));

        // 运行级台账：自动删数据必须能回答"什么时候、删了多少"（每条明细在 recycle_purge_ledger 里）
        if (!dryRun) {
            audit(operatorId, trigger, result.getSummary());
        }
        return result;
    }

    private String summaryOf(PurgeRunResult r, int days) {
        String who = "AUTO".equals(r.getTrigger()) ? "自动清理" : "手动清理";
        if (r.isDryRun()) {
            return "预览（" + who + "·保留 " + days + " 天）：现在会彻底删除 "
                    + r.getPlanned() + " 条（工作项 " + r.getRemovedIssues() + "、迭代 " + r.getRemovedSprints() + " 未计入这时还没删）";
        }
        return who + "完成（保留 " + days + " 天）：提醒 " + r.getNoticed() + " 条、彻底删除 " + r.getPurged()
                + " 条、跳过 " + r.getSkipped() + " 条；连带删掉工作项 " + r.getRemovedIssues()
                + " 个、迭代 " + r.getRemovedSprints() + " 个、看板列 " + r.getRemovedColumns()
                + " 个、成员 " + r.getRemovedMembers() + " 条、从属记录 " + r.getRemovedRelated()
                + " 条、磁盘文件 " + r.getRemovedFiles() + " 个";
    }

    // ══════════════════════════ 内部 ══════════════════════════

    private record Item(String type, Long id, String name, LocalDateTime deletedAt,
                        Long projectId, Long ownerId) {
    }

    private long ageDaysOf(Item it, LocalDateTime now) {
        return it.deletedAt == null ? 0 : Duration.between(it.deletedAt, now).toDays();
    }

    private long daysLeftOf(Item it, LocalDateTime now) {
        return it.deletedAt == null ? retentionDays : retentionDays - ageDaysOf(it, now);
    }

    private PurgePlanItemVO toPlan(Item it, LocalDateTime cutoff) {
        PurgePlanItemVO vo = new PurgePlanItemVO();
        vo.setType(it.type);
        vo.setId(it.id);
        vo.setName(it.name);
        vo.setDeletedAt(it.deletedAt);
        long overdue = it.deletedAt == null ? 0 : Duration.between(it.deletedAt, cutoff).toDays();
        vo.setOverdueDays(Math.max(0, overdue));
        long left = it.deletedAt == null ? retentionDays
                : retentionDays - Duration.between(it.deletedAt, LocalDateTime.now()).toDays();
        vo.setDaysLeft(left);
        RecyclePurgeLedger ledger = ledgerMapper.selectOne(new LambdaQueryWrapper<RecyclePurgeLedger>()
                .eq(RecyclePurgeLedger::getTargetType, it.type)
                .eq(RecyclePurgeLedger::getTargetId, it.id));
        vo.setNoticed(ledger != null && ledger.getNoticedAt() != null);
        return vo;
    }

    /** 已过期的墓碑（父级还活着的那种；父级被删的跟着父级走，不重复计） */
    private List<Item> collect(LocalDateTime cutoff) {
        List<Item> items = new ArrayList<>();
        for (Project p : recycleBinMapper.selectExpiredProjects(cutoff, BATCH_LIMIT)) {
            items.add(new Item("PROJECT", p.getId(), p.getName(), p.getDeletedAt(), null, p.getOwnerId()));
        }
        for (Sprint s : recycleBinMapper.selectExpiredSprints(cutoff, BATCH_LIMIT)) {
            Project p = RowCaches.project(projectMapper, s.getProjectId());
            items.add(new Item("SPRINT", s.getId(), s.getName(), s.getDeletedAt(),
                    s.getProjectId(), p == null ? null : p.getOwnerId()));
        }
        for (Issue i : recycleBinMapper.selectExpiredIssues(cutoff, BATCH_LIMIT)) {
            Project p = RowCaches.project(projectMapper, i.getProjectId());
            items.add(new Item("ISSUE", i.getId(), i.getTitle(), i.getDeletedAt(),
                    i.getProjectId(), p == null ? null : p.getOwnerId()));
        }
        return items;
    }

    private long countExpired(LocalDateTime cutoff) {
        return recycleBinMapper.countExpiredProjects(cutoff)
                + recycleBinMapper.countExpiredSprints(cutoff)
                + recycleBinMapper.countExpiredIssues(cutoff);
    }

    /** 该提醒的：距到期 <= noticeDays 天、且还没过期（过期的这一轮就直接清了，再提醒是废话） */
    private List<Item> itemsToNotice(LocalDateTime now, int days) {
        LocalDateTime cutoff = now.minusDays(Math.max(0, days - noticeDays));
        List<Item> out = new ArrayList<>();
        for (Item it : collect(cutoff)) {
            if (it.deletedAt == null) continue;
            long left = days - ageDaysOf(it, now);
            if (left > 0 && left <= noticeDays) out.add(it);
        }
        return out;
    }

    /** 台账行：没有就建（唯一键保证一条墓碑只有一行） */
    private RecyclePurgeLedger ledgerOf(Item it) {
        RecyclePurgeLedger ledger = ledgerMapper.selectOne(new LambdaQueryWrapper<RecyclePurgeLedger>()
                .eq(RecyclePurgeLedger::getTargetType, it.type)
                .eq(RecyclePurgeLedger::getTargetId, it.id));
        if (ledger != null) return ledger;
        ledger = new RecyclePurgeLedger();
        ledger.setTargetType(it.type);
        ledger.setTargetId(it.id);
        ledger.setTargetName(it.name);
        ledger.setDeletedAt(it.deletedAt);
        ledger.setRemovedIssues(0);
        ledger.setRemovedSprints(0);
        ledger.setRemovedColumns(0);
        ledger.setRemovedMembers(0);
        ledger.setRemovedRelated(0);
        ledgerMapper.insert(ledger);
        return ledger;
    }

    private void notifyOwner(Item it, String type, String title, String content) {
        if (it.ownerId == null) return;
        User owner = RowCaches.user(userMapper, it.ownerId);
        if (owner == null) return;   // 负责人自己不在了，就没人可通知（不编一个收件人）
        Notification n = new Notification();
        n.setUserId(it.ownerId);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setRelatedId(it.id);
        n.setRelatedType(it.type);
        n.setIsRead(0);
        notificationService.create(n);
    }

    private void audit(Long operatorId, String trigger, String summary) {
        User operator = operatorId == null ? null : userMapper.selectById(operatorId);
        ActivityLog log = new ActivityLog();
        log.setUserId(operatorId);
        log.setUsername(operator == null ? "系统" : operator.getUsername());
        log.setTargetType("RECYCLE_BIN");
        log.setTargetId(0L);
        log.setAction("PURGE_RUN");
        log.setDetail(trigger + " · " + summary);
        activityLogService.save(log);
    }

    /** 看策略 / 看计划：系统管理员或团队管理员（他们才管得着"要不要清"这件事） */
    public void requireManager(Long me) {
        if (accessControlService.isSystemAdmin(me)) return;
        // 团队管理员：手里至少有一个团队的管权（这里只判"是不是某个团队的 admin"，
        // 具体清算范围由策略本身决定 —— 策略是全局配置，不是某个团队的数据）
        // 注意 resolveAdminScope 返回的是字符串（SYSTEM / TEAM / NONE），不是集合 ——
        // 这里曾经写成 .isEmpty()：String.isEmpty() 也能编译通过，但语义完全反了
        // （NONE 的 isEmpty() 也是 false，等于"谁都能看策略"）。
        boolean anyTeam = AccessControlService.ADMIN_SCOPE_TEAM
                .equals(accessControlService.resolveAdminScope(me));
        if (!anyTeam) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "保留期策略只给系统管理员或团队管理员看");
        }
    }

    /** 手动"现在清一次"的权限：只给系统管理员（它以系统身份跨团队执行） */
    public void requireManualRunner(Long me) {
        if (!accessControlService.isSystemAdmin(me)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "「现在清理一次」只给系统管理员 —— 它以系统身份跨团队执行，团队管理员没法限定它只碰自己团队");
        }
    }
}
