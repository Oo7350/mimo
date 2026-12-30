package com.mimo.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.mimo.common.BusinessException;
import com.mimo.dto.RecycleBinDTO;
import com.mimo.entity.Issue;
import com.mimo.entity.BoardColumn;
import com.mimo.entity.Project;
import com.mimo.entity.Sprint;
import com.mimo.entity.Team;
import com.mimo.entity.User;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.RecycleBinMapper;
import com.mimo.mapper.TeamMapper;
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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 回收站（v2.22.41）。
 *
 * <p>这一组用例守的是**"删除可以撤销"**这条承诺，以及它旁边的三件事：
 * 恢复要连带还原现场、彻底删除要按后果收权限、说出来的数字/原因不能是编的。
 */
@ExtendWith(MockitoExtension.class)
class RecycleBinServiceTest {

    @Mock private RecycleBinMapper recycleBinMapper;
    @Mock private ProjectMapper projectMapper;
    @Mock private TeamMapper teamMapper;
    @Mock private UserMapper userMapper;
    @Mock private AccessControlService accessControlService;
    @Mock private ActivityLogService activityLogService;
    @Mock private NotificationService notificationService;
    @Mock private AttachmentService attachmentService;
    @Mock private com.mimo.mapper.NotificationMapper notificationMapper;
    @Mock private com.mimo.mapper.RecyclePurgeLedgerMapper ledgerMapper;

    private RecycleBinService service;

    @BeforeEach
    void setUp() {
        service = new RecycleBinService(recycleBinMapper, projectMapper, teamMapper, userMapper,
                accessControlService, activityLogService, notificationService,
                attachmentService, notificationMapper, ledgerMapper);
        ReflectionTestUtils.setField(service, "retentionDays", 30);
    }

    private Project project(Long id, String name, String key, Long teamId, Long ownerId) {
        Project p = new Project();
        p.setId(id);
        p.setName(name);
        p.setKey(key);
        p.setTeamId(teamId);
        p.setOwnerId(ownerId);
        return p;
    }

    private Project deletedProject(Long id, LocalDateTime at, Long by) {
        Project p = project(id, "老项目", "OLD" + id, 101L, 7L);
        p.setDeleted(1);
        p.setDeletedAt(at);
        p.setDeletedBy(by);
        return p;
    }

    private Sprint sprint(Long id, Long projectId, String name) {
        Sprint s = new Sprint();
        s.setId(id);
        s.setProjectId(projectId);
        s.setName(name);
        s.setStatus("PLANNING");
        s.setIsActive(0);
        return s;
    }

    private BoardColumn column(Long id, boolean terminal) {
        BoardColumn column = new BoardColumn();
        column.setId(id);
        column.setName(terminal ? "交付" : "待办");
        column.setIsTerminal(terminal ? 1 : 0);
        return column;
    }

    private Issue issue(Long id, Long projectId, String key, String title) {
        Issue i = new Issue();
        i.setId(id);
        i.setProjectId(projectId);
        i.setIssueKey(key);
        i.setTitle(title);
        return i;
    }

    // ═════════════════ 列表 ═════════════════

    // ═══════════ 彻底删除 / 恢复的"连带关系"（v2.22.45 / BUG-245~246）═══════════

    private Issue deletedIssue(Long id, String title) {
        Issue i = new Issue();
        i.setId(id);
        i.setTitle(title);
        i.setIssueKey("DD-" + id);
        i.setProjectId(806L);
        i.setDeleted(1);
        i.setDeletedAt(LocalDateTime.now());
        return i;
    }

    @Test
    void 彻底删除一张卡会连磁盘文件一起清_并把个数报出来() {
        when(recycleBinMapper.selectDeletedIssue(13362L)).thenReturn(deletedIssue(13362L, "带附件的卡"));
        // 项目负责人（自己项目的东西）
        when(projectMapper.selectById(806L)).thenReturn(project(806L, "老项目", "OLD806", 101L, 7L));
        when(accessControlService.isSystemAdmin(7L)).thenReturn(true);
        when(attachmentService.deleteFilesByIssues(List.of(13362L))).thenReturn(2);

        RecycleBinDTO.PurgeResult r = service.purge("ISSUE", 13362L, 7L);

        assertThat(r.getRemovedFiles()).isEqualTo(2);
        verify(attachmentService).deleteFilesByIssues(List.of(13362L));
        verify(recycleBinMapper).hardDeleteIssue(13362L);
    }

    @Test
    void 彻底删除一张卡会把指向它的通知一起清_并记进从属记录() {
        when(recycleBinMapper.selectDeletedIssue(13362L)).thenReturn(deletedIssue(13362L, "有通知的卡"));
        when(projectMapper.selectById(806L)).thenReturn(project(806L, "老项目", "OLD806", 101L, 7L));
        when(accessControlService.isSystemAdmin(7L)).thenReturn(true);
        when(notificationMapper.delete(any())).thenReturn(3);

        RecycleBinDTO.PurgeResult r = service.purge("ISSUE", 13362L, 7L);

        assertThat(r.getRemovedRelated()).isEqualTo(3);
        verify(notificationMapper).delete(any());
    }

    @Test
    void 彻底删除项目时先取出项目下的卡_再按它们清磁盘文件() {
        when(recycleBinMapper.selectDeletedProject(638L)).thenReturn(deletedProject(638L, LocalDateTime.now(), 1L));
        when(accessControlService.isSystemAdmin(1L)).thenReturn(true);
        when(recycleBinMapper.issueIdsOfProject(638L)).thenReturn(List.of(11L, 12L));
        when(attachmentService.deleteFilesByIssues(List.of(11L, 12L))).thenReturn(5);

        RecycleBinDTO.PurgeResult r = service.purge("PROJECT", 638L, 1L);

        assertThat(r.getRemovedFiles()).isEqualTo(5);
        verify(attachmentService).deleteFilesByIssues(List.of(11L, 12L));
    }

    @Test
    void 手动彻底删除也要在台账里留一行_并且记下删了几个文件() {
        when(recycleBinMapper.selectDeletedIssue(13362L)).thenReturn(deletedIssue(13362L, "手动删的卡"));
        when(projectMapper.selectById(806L)).thenReturn(project(806L, "老项目", "OLD806", 101L, 7L));
        when(accessControlService.isSystemAdmin(7L)).thenReturn(true);
        when(attachmentService.deleteFilesByIssues(List.of(13362L))).thenReturn(4);

        service.purge("ISSUE", 13362L, 7L);

        ArgumentCaptor<com.mimo.entity.RecyclePurgeLedger> captor =
                ArgumentCaptor.forClass(com.mimo.entity.RecyclePurgeLedger.class);
        verify(ledgerMapper).insert(captor.capture());
        com.mimo.entity.RecyclePurgeLedger row = captor.getValue();
        assertThat(row.getPurgedAt()).isNotNull();
        assertThat(row.getTriggerType()).isEqualTo("MANUAL");
        assertThat(row.getRemovedFiles()).isEqualTo(4);
        assertThat(row.getTargetId()).isEqualTo(13362L);
        // 手动删的没有提前提醒，得在台账里说清，不能让它看起来像"提醒过"
        assertThat(row.getNoticeReason()).contains("手动");
    }

    @Test
    void 恢复一张卡会说清连同多少条记录一起回来() {
        when(recycleBinMapper.selectDeletedIssue(13362L)).thenReturn(deletedIssue(13362L, "有历史的卡"));
        when(projectMapper.selectById(806L)).thenReturn(project(806L, "老项目", "OLD806", 101L, 7L));
        when(recycleBinMapper.relatedRecordsOfIssue(13362L)).thenReturn(17);
        when(recycleBinMapper.restoreColumns(806L, true)).thenReturn(List.of(column(1L, false)));
        when(recycleBinMapper.restoreIssueRow(any(Issue.class))).thenReturn(1);

        RecycleBinDTO.RestoreResult r = service.restore("ISSUE", 13362L, 7L);

        assertThat(r.getRestoredRelated()).isEqualTo(17);
        // 数出来的必须是恢复**之前**的现场（恢复只是清墓碑，行一直都在）
        verify(recycleBinMapper).relatedRecordsOfIssue(13362L);
    }

    @Test
    void 删掉的项目不是消失了_它在回收站里等着() {
        when(accessControlService.isSystemAdmin(1L)).thenReturn(true);
        when(recycleBinMapper.countDeletedProjects(true, 1L, List.of(), null)).thenReturn(1L);
        when(recycleBinMapper.selectDeletedProjects(eq(true), eq(1L), eq(List.of()), isNull(), eq(20), eq(0)))
                .thenReturn(List.of(deletedProject(638L, LocalDateTime.now().minusDays(5), 1L)));
        when(teamMapper.selectById(101L)).thenReturn(team(101L, "产品团队"));
        when(userMapper.selectById(1L)).thenReturn(admin());

        IPage<RecycleBinDTO.RecycleItemVO> page = service.list("PROJECT", null, 1, 20, 1L);

        assertThat(page.getTotal()).isEqualTo(1);
        RecycleBinDTO.RecycleItemVO vo = page.getRecords().get(0);
        assertThat(vo.getType()).isEqualTo("PROJECT");
        assertThat(vo.getName()).isEqualTo("老项目");
        assertThat(vo.getTeamName()).isEqualTo("产品团队");
        // 谁删的、还剩几天 —— 这两件事以前根本说不出来（项目上没有这两个字段）
        assertThat(vo.getDeletedByName()).isEqualTo("admin");
        assertThat(vo.getRetentionDays()).isEqualTo(30);
        assertThat(vo.getDaysLeft()).isBetween(24L, 25L);
        assertThat(vo.isRestorable()).isTrue();
    }

    @Test
    void 删除人已注销时显示未知_不编名字() {
        when(accessControlService.isSystemAdmin(1L)).thenReturn(true);
        when(recycleBinMapper.countDeletedProjects(anyBoolean(), anyLong(), any(), any())).thenReturn(1L);
        when(recycleBinMapper.selectDeletedProjects(anyBoolean(), anyLong(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of(deletedProject(638L, null, 42L)));
        when(userMapper.selectById(42L)).thenReturn(null);

        RecycleBinDTO.RecycleItemVO vo = service.list("PROJECT", null, 1, 20, 1L).getRecords().get(0);

        assertThat(vo.getDeletedByName()).isEqualTo("未知");
        // 老墓碑没有删除时间：算不出倒计时，就按"刚删"给满保留期，别报一个负数
        assertThat(vo.getDaysLeft()).isEqualTo(30);
    }

    @Test
    void 团队管理员看回收站只看自己管的团队() {
        when(accessControlService.isSystemAdmin(9L)).thenReturn(false);
        when(teamMapper.selectList(any())).thenReturn(List.of(team(101L, "我的团队"), team(102L, "别人的团队")));
        when(accessControlService.isTeamAdmin(9L, 101L)).thenReturn(true);
        when(accessControlService.isTeamAdmin(9L, 102L)).thenReturn(false);
        when(recycleBinMapper.countDeletedProjects(anyBoolean(), anyLong(), any(), any())).thenReturn(0L);
        when(recycleBinMapper.selectDeletedProjects(anyBoolean(), anyLong(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of());

        service.list("PROJECT", "老", 1, 20, 9L);

        // 范围里只有 101；102 不该出现在参数里（否则就是拿别人的回收站给我看）
        verify(recycleBinMapper).selectDeletedProjects(eq(false), eq(9L), eq(List.of(101L)), eq("老"), eq(20), eq(0));
    }

    @Test
    void 类型写错就告诉他可选哪三种() {
        assertThatThrownBy(() -> service.list("WIKI", null, 1, 20, 1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("PROJECT")
                .hasMessageContaining("SPRINT")
                .hasMessageContaining("ISSUE");
        verify(recycleBinMapper, never()).countDeletedProjects(anyBoolean(), anyLong(), any(), any());
    }

    // ═════════════════ 恢复 ═════════════════

    @Test
    void 恢复项目会把那次删除带走的工作项和迭代一起还原() {
        LocalDateTime at = LocalDateTime.of(2026, 12, 1, 10, 0, 0);
        Project p = deletedProject(638L, at, 1L);
        when(recycleBinMapper.selectDeletedProject(638L)).thenReturn(p);
        when(recycleBinMapper.countLiveProjectWithKey("OLD638", 638L)).thenReturn(0L);
        when(recycleBinMapper.restoreProjectRow(638L)).thenReturn(1);
        when(recycleBinMapper.restoreIssuesStamped(638L, 1L, at)).thenReturn(12);
        when(recycleBinMapper.restoreSprintsStamped(638L, 1L, at)).thenReturn(3);
        when(recycleBinMapper.restoreLegacyIssues(638L)).thenReturn(0);
        when(recycleBinMapper.restoreLegacySprints(638L)).thenReturn(1);
        when(accessControlService.isSystemAdmin(1L)).thenReturn(true);
        when(userMapper.selectById(1L)).thenReturn(admin());

        RecycleBinDTO.RestoreResult r = service.restore("PROJECT", 638L, 1L);

        assertThat(r.getType()).isEqualTo("PROJECT");
        assertThat(r.getRestoredIssues()).isEqualTo(12);
        // 12 条按时间戳精确还原 + 1 条老墓碑兜底 = 13
        assertThat(r.getRestoredSprints()).isEqualTo(4);
        // 关键点：只还原"那一次删除盖了同一个章"的行，不是把项目名下所有被删的卡都复活
        verify(recycleBinMapper).restoreIssuesStamped(638L, 1L, at);
    }

    @Test
    void 恢复项目时key被活着的项目占着就说清楚_而不是让它撞号() {
        when(recycleBinMapper.selectDeletedProject(638L))
                .thenReturn(deletedProject(638L, LocalDateTime.now(), 1L));
        when(recycleBinMapper.countLiveProjectWithKey("OLD638", 638L)).thenReturn(1L);
        when(accessControlService.isSystemAdmin(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.restore("PROJECT", 638L, 1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("同样的 key")
                .hasMessageContaining("OLD638");

        verify(recycleBinMapper, never()).restoreProjectRow(anyLong());
    }

    @Test
    void 项目还在回收站里时先恢复项目_再谈它的迭代() {
        when(recycleBinMapper.selectDeletedSprint(788L))
                .thenReturn(sprintDeleted(788L, 638L, "Sprint 7", LocalDateTime.now(), 1L));
        when(projectMapper.selectById(638L)).thenReturn(null);   // 项目被 @TableLogic 挡住了

        assertThatThrownBy(() -> service.restore("SPRINT", 788L, 1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("先恢复项目");
    }

    @Test
    void 恢复一张卡时它的项目不见了也指路回去() {
        when(recycleBinMapper.selectDeletedIssue(13362L))
                .thenReturn(issueDeleted(13362L, 638L));
        when(projectMapper.selectById(638L)).thenReturn(null);

        assertThatThrownBy(() -> service.restore("ISSUE", 13362L, 1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("先恢复项目");
    }

    @Test
    void 墓碑已经不在了_说清可能被彻底删了() {
        when(recycleBinMapper.selectDeletedProject(638L)).thenReturn(null);

        assertThatThrownBy(() -> service.restore("PROJECT", 638L, 1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("彻底删除");
    }

    @Test
    void 不是管理员也不是负责人_不许恢复别人的东西() {
        when(recycleBinMapper.selectDeletedIssue(13362L))
                .thenReturn(issueDeleted(13362L, 638L));
        when(projectMapper.selectById(638L)).thenReturn(project(638L, "别人的项目", "ZZ", 101L, 7L));
        when(accessControlService.isSystemAdmin(5L)).thenReturn(false);
        when(accessControlService.isTeamAdmin(5L, 101L)).thenReturn(false);

        assertThatThrownBy(() -> service.restore("ISSUE", 13362L, 5L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("负责人");

        verify(recycleBinMapper, never()).restoreIssueRow(any(Issue.class));
    }

    @Test
    void 已完成卡只给终态列且已彻底删除的迭代不可恢复() {
        Issue issue = deletedIssue(10L, "已交付");
        issue.setColumnId(9L);
        issue.setSprintId(7L);
        issue.setStatus("DONE");
        when(recycleBinMapper.selectDeletedIssue(10L)).thenReturn(issue);
        when(projectMapper.selectById(806L)).thenReturn(project(806L, "项目", "P", 101L, 7L));
        when(recycleBinMapper.restoreColumns(806L, false)).thenReturn(List.of(column(1L, false), column(2L, true)));
        var options = service.restoreOptions(10L, 7L);
        assertThat(options.columns()).containsExactly(new RecycleBinDTO.ColumnOption(2L, "交付"));
        assertThat(options.sprintMissing()).isTrue();
        assertThat(options.canRestoreSprint()).isFalse();
    }

    @Test
    void 原迭代已恢复时拒绝旧预览的退回请求() {
        Issue issue = deletedIssue(10L, "保留迭代");
        issue.setColumnId(1L);
        issue.setSprintId(7L);
        when(recycleBinMapper.selectDeletedIssue(10L)).thenReturn(issue);
        when(projectMapper.selectById(806L)).thenReturn(project(806L, "项目", "P", 101L, 7L));
        when(recycleBinMapper.restoreColumns(806L, true)).thenReturn(List.of(column(1L, false)));
        when(recycleBinMapper.restoreSprintTarget(806L, 7L, true)).thenReturn(sprint(7L, 806L, "原迭代"));
        assertThatThrownBy(() -> service.restore("ISSUE", 10L, 7L, null, "BACKLOG"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("原位置");
        verify(recycleBinMapper, never()).restoreIssueRow(any());
    }

    @Test
    void 恢复预览与写操作要求同一权限() {
        when(recycleBinMapper.selectDeletedIssue(10L)).thenReturn(deletedIssue(10L, "私有项目"));
        when(projectMapper.selectById(806L)).thenReturn(project(806L, "项目", "P", 101L, 7L));
        assertThatThrownBy(() -> service.restoreOptions(10L, 5L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("负责人");
        verify(recycleBinMapper, never()).restoreColumns(anyLong(), anyBoolean());
    }

    @Test
    void 项目负责人可以恢复自己项目的东西() {
        when(recycleBinMapper.selectDeletedIssue(13362L)).thenReturn(issueDeleted(13362L, 638L));
        when(projectMapper.selectById(638L)).thenReturn(project(638L, "我的项目", "MINE", 101L, 7L));
        when(accessControlService.isSystemAdmin(7L)).thenReturn(false);
        when(recycleBinMapper.restoreColumns(638L, true)).thenReturn(List.of(column(1L, false)));
        when(recycleBinMapper.restoreIssueRow(any(Issue.class))).thenReturn(1);
        when(userMapper.selectById(7L)).thenReturn(admin());

        RecycleBinDTO.RestoreResult r = service.restore("ISSUE", 13362L, 7L);

        assertThat(r.getName()).isEqualTo("卡标题");
        verify(recycleBinMapper).restoreIssueRow(any(Issue.class));
    }

    // ═════════════════ 彻底删除 ═════════════════

    @Test
    void 负责人也不能彻底删除_因为数据会真的没了() {
        when(recycleBinMapper.selectDeletedProject(638L))
                .thenReturn(deletedProject(638L, LocalDateTime.now(), 1L));
        when(accessControlService.isSystemAdmin(7L)).thenReturn(false);
        when(accessControlService.isTeamAdmin(7L, 101L)).thenReturn(false);

        assertThatThrownBy(() -> service.purge("PROJECT", 638L, 7L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("彻底删除");

        verify(recycleBinMapper, never()).hardDeleteProject(anyLong());
    }

    @Test
    void 彻底删除项目会逐项说清删了多少() {
        when(recycleBinMapper.selectDeletedProject(638L))
                .thenReturn(deletedProject(638L, LocalDateTime.now(), 1L));
        when(accessControlService.isSystemAdmin(1L)).thenReturn(true);
        when(recycleBinMapper.hardDeleteIssuesOfProject(638L)).thenReturn(14);
        when(recycleBinMapper.hardDeleteSprintsOfProject(638L)).thenReturn(3);
        when(recycleBinMapper.hardDeleteColumns(638L)).thenReturn(4);
        when(recycleBinMapper.hardDeleteMembers(638L)).thenReturn(2);
        when(recycleBinMapper.hardDeleteIssueChildren(anyString(), eq(638L))).thenReturn(5);
        when(recycleBinMapper.hardDeleteProjectChildren(anyString(), eq(638L))).thenReturn(1);
        when(userMapper.selectById(1L)).thenReturn(admin());

        RecycleBinDTO.PurgeResult r = service.purge("PROJECT", 638L, 1L);

        assertThat(r.getRemovedIssues()).isEqualTo(14);
        assertThat(r.getRemovedSprints()).isEqualTo(3);
        assertThat(r.getRemovedColumns()).isEqualTo(4);
        assertThat(r.getRemovedMembers()).isEqualTo(2);
        // 7 张按 issue_id 的从属表 × 5 条 = 35，再加项目级从属表 9 × 1 = 9
        assertThat(r.getRemovedRelated()).isEqualTo(35 + 9);
        verify(recycleBinMapper).hardDeleteProject(638L);
        // 彻底删除必须真的落到 DELETE 上（"软删改软删"最尴尬的情况是点了没删）
        verify(recycleBinMapper).hardDeleteColumns(638L);
    }

    // ═════════════════ 小工具 ═════════════════

    private Team team(Long id, String name) {
        Team t = new Team();
        t.setId(id);
        t.setName(name);
        return t;
    }

    private User admin() {
        User u = new User();
        u.setId(1L);
        u.setUsername("admin");
        return u;
    }

    private Sprint sprintDeleted(Long id, Long projectId, String name, LocalDateTime at, Long by) {
        Sprint s = sprint(id, projectId, name);
        s.setDeleted(1);
        s.setDeletedAt(at);
        s.setDeletedBy(by);
        return s;
    }

    private Issue issueDeleted(Long id, Long projectId) {
        Issue i = issue(id, projectId, "MIMO-12", "卡标题");
        i.setDeleted(1);
        i.setDeletedAt(LocalDateTime.now().minusDays(1));
        i.setDeletedBy(1L);
        return i;
    }
}
