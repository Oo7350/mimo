package com.mimo.service;

import com.mimo.common.BusinessException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 保留期策略与到期清理（v2.22.42）。
 *
 * <p>这一组用例守三件事：**开关关着就绝不删**、**删之前先提醒**、**删了要留台账且只删一次**。
 */
@ExtendWith(MockitoExtension.class)
class RecycleBinPurgeServiceTest {

    @Mock private RecycleBinMapper recycleBinMapper;
    @Mock private RecyclePurgeLedgerMapper ledgerMapper;
    @Mock private RecycleBinService recycleBinService;
    @Mock private ProjectMapper projectMapper;
    @Mock private UserMapper userMapper;
    @Mock private NotificationService notificationService;
    @Mock private ActivityLogService activityLogService;
    @Mock private AccessControlService accessControlService;

    private RecycleBinPurgeService service;

    @BeforeEach
    void setUp() {
        service = new RecycleBinPurgeService(recycleBinMapper, ledgerMapper, recycleBinService,
                projectMapper, userMapper, notificationService, activityLogService, accessControlService);
        ReflectionTestUtils.setField(service, "retentionDays", 30);
        ReflectionTestUtils.setField(service, "autoPurgeEnabled", false);
        ReflectionTestUtils.setField(service, "noticeDays", 3);
        ReflectionTestUtils.setField(service, "purgeCron", "0 30 3 * * *");
    }

    private Project project(Long id, String name, Long ownerId, LocalDateTime deletedAt) {
        Project p = new Project();
        p.setId(id);
        p.setName(name);
        p.setOwnerId(ownerId);
        p.setDeleted(1);
        p.setDeletedAt(deletedAt);
        p.setDeletedBy(1L);
        return p;
    }

    private PurgeResult purgeResult(int issues, int sprints, int columns, int members, int related) {
        PurgeResult r = new PurgeResult();
        r.setRemovedIssues(issues);
        r.setRemovedSprints(sprints);
        r.setRemovedColumns(columns);
        r.setRemovedMembers(members);
        r.setRemovedRelated(related);
        return r;
    }

    private User owner() {
        User u = new User();
        u.setId(7L);
        u.setUsername("owner");
        return u;
    }

    // ═══════════ 开关：关着就绝不删 ═══════════

    @Test
    void 自动清理关着时定时任务一行都不动() {
        service.runScheduled();

        verify(recycleBinService, never()).purgeAsSystem(anyString(), anyLong());
        verify(ledgerMapper, never()).insert(any());
        verify(notificationService, never()).create(any());
    }

    @Test
    void 策略如实说出未开启并且没有下次执行时间() {
        when(recycleBinMapper.countExpiredProjects(any())).thenReturn(0L);
        when(recycleBinMapper.countExpiredSprints(any())).thenReturn(0L);
        when(recycleBinMapper.countExpiredIssues(any())).thenReturn(0L);
        when(ledgerMapper.selectCount(any())).thenReturn(0L);

        PurgePolicyVO vo = service.policy();

        assertThat(vo.isAutoPurgeEnabled()).isFalse();
        // 关着的时候不能给"下次执行时间"，否则界面会写"将于 X 点自动清理"
        assertThat(vo.getNextRunAt()).isNull();
        assertThat(vo.getRetentionDays()).isEqualTo(30);
        assertThat(vo.getNoticeDays()).isEqualTo(3);
    }

    @Test
    void 策略开着时要给出下次执行时间() {
        ReflectionTestUtils.setField(service, "autoPurgeEnabled", true);
        when(recycleBinMapper.countExpiredProjects(any())).thenReturn(1L);
        when(recycleBinMapper.countExpiredSprints(any())).thenReturn(2L);
        when(recycleBinMapper.countExpiredIssues(any())).thenReturn(3L);
        when(ledgerMapper.selectCount(any())).thenReturn(4L);

        PurgePolicyVO vo = service.policy();

        assertThat(vo.isAutoPurgeEnabled()).isTrue();
        assertThat(vo.getNextRunAt()).isNotBlank();
        // 过期条数照算（关着也算，这样开关一按下去就知道会发生什么）
        assertThat(vo.getOverdueCount()).isEqualTo(6);
        assertThat(vo.getNoticedCount()).isEqualTo(4);
    }

    // ═══════════ 计划：删之前先看得见 ═══════════

    @Test
    void 计划里逐条标明过期了几天_还剩几天() {
        LocalDateTime deletedAt = LocalDateTime.now().minusDays(32);
        when(recycleBinMapper.selectExpiredProjects(any(), anyInt()))
                .thenReturn(List.of(project(638L, "老项目", 7L, deletedAt)));
        when(recycleBinMapper.selectExpiredSprints(any(), anyInt())).thenReturn(List.of());
        when(recycleBinMapper.selectExpiredIssues(any(), anyInt())).thenReturn(List.of());
        when(ledgerMapper.selectOne(any())).thenReturn(null);

        List<PurgePlanItemVO> plan = service.plan(null);

        assertThat(plan).hasSize(1);
        assertThat(plan.get(0).getType()).isEqualTo("PROJECT");
        assertThat(plan.get(0).getName()).isEqualTo("老项目");
        assertThat(plan.get(0).getOverdueDays()).isGreaterThanOrEqualTo(2);
        assertThat(plan.get(0).getDaysLeft()).isNegative();
        assertThat(plan.get(0).isNoticed()).isFalse();
    }

    @Test
    void 计划只列父级还活着的迭代与卡_不重复计数() {
        when(recycleBinMapper.selectExpiredProjects(any(), anyInt())).thenReturn(List.of());
        Sprint s = new Sprint();
        s.setId(788L);
        s.setProjectId(639L);
        s.setName("Sprint 7");
        s.setDeleted(1);
        s.setDeletedAt(LocalDateTime.now().minusDays(40));
        when(recycleBinMapper.selectExpiredSprints(any(), anyInt())).thenReturn(List.of(s));
        Issue i = new Issue();
        i.setId(13362L);
        i.setProjectId(639L);
        i.setTitle("卡");
        i.setDeleted(1);
        i.setDeletedAt(LocalDateTime.now().minusDays(40));
        when(recycleBinMapper.selectExpiredIssues(any(), anyInt())).thenReturn(List.of(i));
        when(projectMapper.selectById(639L)).thenReturn(project(639L, "活着的项目", 7L, null));
        when(ledgerMapper.selectOne(any())).thenReturn(null);

        List<PurgePlanItemVO> plan = service.plan(null);

        assertThat(plan).hasSize(2);
        assertThat(plan.get(0).getType()).isEqualTo("SPRINT");
        assertThat(plan.get(1).getType()).isEqualTo("ISSUE");
    }

    // ═══════════ 预览：dry-run 什么都不改 ═══════════

    @Test
    void 预览只算不删_也不发通知不写台账() {
        when(recycleBinMapper.selectExpiredProjects(any(), anyInt()))
                .thenReturn(List.of(project(638L, "老项目", 7L, LocalDateTime.now().minusDays(40))));
        when(recycleBinMapper.selectExpiredSprints(any(), anyInt())).thenReturn(List.of());
        when(recycleBinMapper.selectExpiredIssues(any(), anyInt())).thenReturn(List.of());
        when(ledgerMapper.selectOne(any())).thenReturn(null);

        PurgeRunResult r = service.run(null, true, 1L, "MANUAL");

        assertThat(r.isDryRun()).isTrue();
        assertThat(r.getPlanned()).isEqualTo(1);
        assertThat(r.getPurged()).isZero();
        assertThat(r.getItems()).hasSize(1);
        assertThat(r.getSummary()).contains("预览");
        verify(recycleBinService, never()).purgeAsSystem(anyString(), anyLong());
        verify(ledgerMapper, never()).insert(any());
        verify(activityLogService, never()).save(any());
    }

    // ═══════════ 真跑：删 + 台账 + 审计 + 通知 ═══════════

    @Test
    void 过期的条目被彻底删除_并把每一行都记进台账() {
        when(recycleBinMapper.selectExpiredProjects(any(), anyInt()))
                .thenReturn(List.of(project(638L, "老项目", 7L, LocalDateTime.now().minusDays(40))));
        when(recycleBinMapper.selectExpiredSprints(any(), anyInt())).thenReturn(List.of());
        when(recycleBinMapper.selectExpiredIssues(any(), anyInt())).thenReturn(List.of());
        when(ledgerMapper.selectOne(any())).thenReturn(null);
        when(recycleBinService.purgeAsSystem("PROJECT", 638L))
                .thenReturn(purgeResult(14, 3, 4, 2, 44));
        when(userMapper.selectById(7L)).thenReturn(owner());

        PurgeRunResult r = service.run(null, false, 1L, "MANUAL");

        assertThat(r.getPurged()).isEqualTo(1);
        assertThat(r.getRemovedIssues()).isEqualTo(14);
        assertThat(r.getRemovedColumns()).isEqualTo(4);
        verify(recycleBinService).purgeAsSystem("PROJECT", 638L);

        ArgumentCaptor<RecyclePurgeLedger> inserted = ArgumentCaptor.forClass(RecyclePurgeLedger.class);
        ArgumentCaptor<RecyclePurgeLedger> updated = ArgumentCaptor.forClass(RecyclePurgeLedger.class);
        verify(ledgerMapper).insert(inserted.capture());
        verify(ledgerMapper).updateById(updated.capture());
        assertThat(updated.getValue().getPurgedAt()).isNotNull();
        assertThat(updated.getValue().getTriggerType()).isEqualTo("MANUAL");
        assertThat(updated.getValue().getRemovedIssues()).isEqualTo(14);
        // 没提前通知过的，台账里要如实补记"未提前通知"，而不是假装通知过
        assertThat(updated.getValue().getNoticeReason()).contains("未提前通知");
    }

    @Test
    void 台账说已经清过的条目_重跑时跳过不重复删() {
        when(recycleBinMapper.selectExpiredProjects(any(), anyInt()))
                .thenReturn(List.of(project(638L, "老项目", 7L, LocalDateTime.now().minusDays(40))));
        when(recycleBinMapper.selectExpiredSprints(any(), anyInt())).thenReturn(List.of());
        when(recycleBinMapper.selectExpiredIssues(any(), anyInt())).thenReturn(List.of());
        RecyclePurgeLedger done = new RecyclePurgeLedger();
        done.setTargetType("PROJECT");
        done.setTargetId(638L);
        done.setPurgedAt(LocalDateTime.now().minusHours(1));
        done.setNoticedAt(LocalDateTime.now().minusDays(1));
        when(ledgerMapper.selectOne(any())).thenReturn(done);

        PurgeRunResult r = service.run(null, false, null, "AUTO");

        assertThat(r.getPurged()).isZero();
        assertThat(r.getSkipped()).isEqualTo(1);
        verify(recycleBinService, never()).purgeAsSystem(anyString(), anyLong());
    }

    @Test
    void 父项目先被清掉导致子行已经不在了_记为跳过而不是失败() {
        when(recycleBinMapper.selectExpiredProjects(any(), anyInt())).thenReturn(List.of());
        Sprint s = new Sprint();
        s.setId(788L);
        s.setProjectId(639L);
        s.setName("Sprint 7");
        s.setDeletedAt(LocalDateTime.now().minusDays(40));
        when(recycleBinMapper.selectExpiredSprints(any(), anyInt())).thenReturn(List.of(s));
        when(recycleBinMapper.selectExpiredIssues(any(), anyInt())).thenReturn(List.of());
        when(projectMapper.selectById(639L)).thenReturn(project(639L, "项目", 7L, null));
        when(ledgerMapper.selectOne(any())).thenReturn(null);
        when(recycleBinService.purgeAsSystem("SPRINT", 788L))
                .thenThrow(new BusinessException(com.mimo.common.ResultCode.NOT_FOUND, "回收站里没有这个迭代了"));

        PurgeRunResult r = service.run(null, false, null, "AUTO");

        assertThat(r.getSkipped()).isEqualTo(1);
        assertThat(r.getPurged()).isZero();
    }

    @Test
    void 清理前三天会提醒一次_但还没到期就一张都不许删() {
        // 距到期 2 天：deleted_at = 28 天前，保留期 30 天
        LocalDateTime deletedAt = LocalDateTime.now().minusDays(28);
        // 桩要照数据库的语义来：只有 cutoff 已经越过墓碑时间，这一行才算"过期"。
        // （上一版这里直接 thenReturn，于是"没到期"的那条也被当成过期删了 —— 用例自己就不诚实。）
        when(recycleBinMapper.selectExpiredProjects(any(), anyInt())).thenAnswer(inv -> {
            LocalDateTime before = inv.getArgument(0);
            return before.isAfter(deletedAt) ? List.of(project(638L, "老项目", 7L, deletedAt)) : List.of();
        });
        when(recycleBinMapper.selectExpiredSprints(any(), anyInt())).thenReturn(List.of());
        when(recycleBinMapper.selectExpiredIssues(any(), anyInt())).thenReturn(List.of());
        when(ledgerMapper.selectOne(any())).thenReturn(null);
        when(userMapper.selectById(7L)).thenReturn(owner());

        PurgeRunResult first = service.run(null, false, null, "AUTO");

        assertThat(first.getNoticed()).isEqualTo(1);
        assertThat(first.getPurged()).isZero();   // 还没到期，不许删
        verify(recycleBinService, never()).purgeAsSystem(anyString(), anyLong());

        ArgumentCaptor<Notification> n = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService).create(n.capture());
        assertThat(n.getValue().getType()).isEqualTo("RECYCLE_NOTICE");
        assertThat(n.getValue().getTitle()).contains("快被清掉了");
        assertThat(n.getValue().getContent()).contains("恢复");
    }

    @Test
    void 已经提醒过的那一条不会每次跑都再打扰一遍() {
        LocalDateTime deletedAt = LocalDateTime.now().minusDays(28);
        when(recycleBinMapper.selectExpiredProjects(any(), anyInt())).thenAnswer(inv -> {
            LocalDateTime before = inv.getArgument(0);
            return before.isAfter(deletedAt) ? List.of(project(638L, "老项目", 7L, deletedAt)) : List.of();
        });
        when(recycleBinMapper.selectExpiredSprints(any(), anyInt())).thenReturn(List.of());
        when(recycleBinMapper.selectExpiredIssues(any(), anyInt())).thenReturn(List.of());
        RecyclePurgeLedger already = new RecyclePurgeLedger();
        already.setTargetType("PROJECT");
        already.setTargetId(638L);
        already.setNoticedAt(LocalDateTime.now().minusHours(2));
        when(ledgerMapper.selectOne(any())).thenReturn(already);

        PurgeRunResult r = service.run(null, false, null, "AUTO");

        assertThat(r.getNoticed()).isZero();
        verify(notificationService, never()).create(any());
    }

    @Test
    void 清理完给负责人留一条通知_并写一条运行级审计() {
        when(recycleBinMapper.selectExpiredProjects(any(), anyInt()))
                .thenReturn(List.of(project(638L, "老项目", 7L, LocalDateTime.now().minusDays(40))));
        when(recycleBinMapper.selectExpiredSprints(any(), anyInt())).thenReturn(List.of());
        when(recycleBinMapper.selectExpiredIssues(any(), anyInt())).thenReturn(List.of());
        when(ledgerMapper.selectOne(any())).thenReturn(null);
        when(recycleBinService.purgeAsSystem("PROJECT", 638L)).thenReturn(purgeResult(2, 0, 3, 1, 5));
        when(userMapper.selectById(7L)).thenReturn(owner());
        when(userMapper.selectById(1L)).thenReturn(owner());

        service.run(null, false, 1L, "MANUAL");

        ArgumentCaptor<Notification> n = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService).create(n.capture());
        assertThat(n.getValue().getType()).isEqualTo("RECYCLE_PURGED");
        assertThat(n.getValue().getContent()).contains("不可恢复");

        ArgumentCaptor<ActivityLog> log = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityLogService).save(log.capture());
        assertThat(log.getValue().getTargetType()).isEqualTo("RECYCLE_BIN");
        assertThat(log.getValue().getAction()).isEqualTo("PURGE_RUN");
        assertThat(log.getValue().getDetail()).contains("彻底删除 1 条");
    }

    // ═══════════ 权限 ═══════════

    @Test
    void 现在清理一次只给系统管理员() {
        when(accessControlService.isSystemAdmin(5L)).thenReturn(false);

        assertThatThrownBy(() -> service.requireManualRunner(5L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("系统管理员")
                .hasMessageContaining("跨团队");
    }

    @Test
    void 系统管理员可以跑_团队管理员只能看策略() {
        when(accessControlService.isSystemAdmin(1L)).thenReturn(true);
        service.requireManualRunner(1L);   // 不抛

        when(accessControlService.isSystemAdmin(5L)).thenReturn(false);
        when(accessControlService.resolveAdminScope(5L))
                .thenReturn(AccessControlService.ADMIN_SCOPE_TEAM);
        service.requireManager(5L);        // 不抛
    }
}
