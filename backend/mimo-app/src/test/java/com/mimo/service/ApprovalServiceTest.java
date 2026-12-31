package com.mimo.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.entity.ApprovalRequest;
import com.mimo.entity.User;
import com.mimo.mapper.ApprovalRequestMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.TeamMapper;
import com.mimo.mapper.TeamMemberMapper;
import com.mimo.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * KNOWN-006 回归：审批通过后执行失败以前被 {@code e.printStackTrace()} 吞掉——
 * 审批显示「已通过」，项目却没建出来，也没有任何痕迹可查、无法重试。
 * 现在执行结果必须落到 exec_status / exec_error / exec_attempts 上，并可重试。
 */
@ExtendWith(MockitoExtension.class)
class ApprovalServiceTest {

    @Mock private ApprovalRequestMapper approvalRequestMapper;
    @Mock private TeamMemberMapper teamMemberMapper;
    @Mock private UserMapper userMapper;
    @Mock private TeamMapper teamMapper;
    @Mock private ProjectMapper projectMapper;
    @Mock private ApprovalExecutionService approvalExecutionService;
    @Mock private NotificationService notificationService;
    @Mock private RoleService roleService;

    private ApprovalService service() {
        return new ApprovalService(approvalRequestMapper, teamMemberMapper, userMapper,
                teamMapper, projectMapper, approvalExecutionService, notificationService,
                new AccessControlService(roleService, userMapper, teamMemberMapper));
    }

    private ApprovalRequest request(String status) {
        ApprovalRequest r = new ApprovalRequest();
        r.setId(1L);
        r.setTeamId(2L);
        r.setRequesterId(3L);
        r.setTitle("新建项目：Mimo");
        r.setTargetType("PROJECT_CREATE");
        r.setDataJson("{\"name\":\"Mimo\",\"key\":\"MIMO\"}");
        r.setStatus(status);
        return r;
    }

    private User admin(long id) {
        User u = new User();
        u.setId(id);
        u.setUsername("admin");
        u.setRole("ROLE_ADMIN");
        return u;
    }

    @Test
    void approveShouldRecordFailureWhenExecutionFails() {
        ApprovalRequest req = request("PENDING");
        when(approvalRequestMapper.lockForDecision(1L)).thenReturn(req);
        when(userMapper.selectById(9L)).thenReturn(admin(9L));
        doThrow(new BusinessException(ResultCode.CONFLICT, "项目Key已存在"))
                .when(approvalExecutionService).execute(any());

        assertThat(service().approve(1L, 9L)).isEqualTo("FAILED");

        // 审批本身确实通过了
        assertThat(req.getStatus()).isEqualTo("APPROVED");
        // 但执行失败必须留痕，而不是被吞掉
        assertThat(req.getExecStatus()).isEqualTo("FAILED");
        assertThat(req.getExecError()).contains("项目Key已存在");
        assertThat(req.getExecAttempts()).isEqualTo(1);
        assertThat(req.getLastExecAt()).isNotNull();
        // 首次通过 + 执行结果各写一次
        verify(approvalRequestMapper, times(2)).updateById(req);
    }

    @Test
    void approveShouldMarkSuccessWhenExecutionWorks() {
        ApprovalRequest req = request("PENDING");
        when(approvalRequestMapper.lockForDecision(1L)).thenReturn(req);
        when(userMapper.selectById(9L)).thenReturn(admin(9L));

        assertThat(service().approve(1L, 9L)).isEqualTo("SUCCESS");

        assertThat(req.getStatus()).isEqualTo("APPROVED");
        assertThat(req.getExecStatus()).isEqualTo("SUCCESS");
        assertThat(req.getExecError()).isNull();
        assertThat(req.getExecAttempts()).isEqualTo(1);
    }

    @Test
    void retryShouldExecuteFailedApproval() {
        ApprovalRequest req = request("APPROVED");
        req.setExecStatus("FAILED");
        req.setExecError("数据库连接超时");
        req.setExecAttempts(1);
        when(approvalRequestMapper.lockForDecision(1L)).thenReturn(req);
        when(userMapper.selectById(9L)).thenReturn(admin(9L));

        String status = service().retryExecution(1L, 9L);

        assertThat(status).isEqualTo("SUCCESS");
        assertThat(req.getExecStatus()).isEqualTo("SUCCESS");
        assertThat(req.getExecError()).isNull();
        assertThat(req.getExecAttempts()).isEqualTo(2);
    }

    @Test
    void retryShouldKeepFailureWhenItFailsAgain() {
        ApprovalRequest req = request("APPROVED");
        req.setExecStatus("FAILED");
        req.setExecAttempts(1);
        when(approvalRequestMapper.lockForDecision(1L)).thenReturn(req);
        when(userMapper.selectById(9L)).thenReturn(admin(9L));
        doThrow(new BusinessException(ResultCode.CONFLICT, "项目Key已存在"))
                .when(approvalExecutionService).execute(any());

        String status = service().retryExecution(1L, 9L);

        assertThat(status).isEqualTo("FAILED");
        assertThat(req.getExecError()).contains("项目Key已存在");
        assertThat(req.getExecAttempts()).isEqualTo(2);
    }

    @Test
    void retryShouldRejectAlreadySucceededApproval() {
        ApprovalRequest req = request("APPROVED");
        req.setExecStatus("SUCCESS");
        when(approvalRequestMapper.lockForDecision(1L)).thenReturn(req);
        when(userMapper.selectById(9L)).thenReturn(admin(9L));

        assertThatThrownBy(() -> service().retryExecution(1L, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("无需重试");
    }

    @Test
    void retryShouldRejectNonAdmin() {
        ApprovalRequest req = request("APPROVED");
        req.setExecStatus("FAILED");
        when(approvalRequestMapper.lockForDecision(1L)).thenReturn(req);
        User member = new User();
        member.setId(9L);
        member.setRole("ROLE_MEMBER");
        when(userMapper.selectById(9L)).thenReturn(member);
        when(teamMemberMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service().retryExecution(1L, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("只有管理员");

        verify(approvalExecutionService, never()).execute(any());
    }

    // ═══════════ v2.22.46：「我的申请」真分页 + 页签计数（BUG-250） ═══════════

    @Test
    void 我的审批申请第2页从第11条开始() {
        Page<ApprovalRequest> empty = new Page<>(2, 10);
        empty.setTotal(25);
        when(approvalRequestMapper.selectPage(any(), any())).thenReturn(empty);

        var page = service().listMyRequests(3L, 2, 10);

        assertThat(page.getCurrent()).isEqualTo(2);
        assertThat(page.getSize()).isEqualTo(10);
        assertThat(page.getTotal()).isEqualTo(25);
        assertThat(page.getPages()).isEqualTo(3);
        assertThat(page.getRecords()).isEmpty();

        // 页码/页大小真的传给了分页插件（以前这两个参数收下就丢，永远吐全量）
        ArgumentCaptor<Page<ApprovalRequest>> captor = ArgumentCaptor.forClass(Page.class);
        verify(approvalRequestMapper).selectPage(captor.capture(), any());
        assertThat(captor.getValue().getCurrent()).isEqualTo(2);
        assertThat(captor.getValue().getSize()).isEqualTo(10);
    }

    @Test
    void 我的审批申请页码越界给空页但总数照给() {
        Page<ApprovalRequest> empty = new Page<>(9, 10);
        empty.setTotal(25);
        when(approvalRequestMapper.selectPage(any(), any())).thenReturn(empty);

        var page = service().listMyRequests(3L, 9, 10);

        assertThat(page.getRecords()).isEmpty();
        // 不能因为"这页没有"就说"你没提过"—— 界面还要能翻回去
        assertThat(page.getTotal()).isEqualTo(25);
    }

    @Test
    void 各状态各几条一次算清() {
        when(approvalRequestMapper.countByStatusForRequester(3L)).thenReturn(List.of(
                Map.of("status", "PENDING", "total", 2L),
                Map.of("status", "APPROVED", "total", 5L),
                Map.of("status", "REJECTED", "total", 1L),
                Map.of("status", "EXPIRED", "total", 3L)));

        var counts = service().countsMy(3L);

        assertThat(counts.getPending()).isEqualTo(2);
        assertThat(counts.getApproved()).isEqualTo(5);
        assertThat(counts.getRejected()).isEqualTo(1);
        // 11 = 2+5+1+3：未知状态只进"全部"，不编格子也不能消失
        assertThat(counts.getAll()).isEqualTo(11);
        verify(approvalRequestMapper, never()).selectList(any());
    }
}
