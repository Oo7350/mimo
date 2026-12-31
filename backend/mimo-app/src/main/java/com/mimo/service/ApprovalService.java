package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.ApprovalCountsVO;
import com.mimo.dto.ApprovalRequestDTO;
import com.mimo.dto.ApprovalRequestVO;
import com.mimo.entity.*;
import com.mimo.mapper.ApprovalRequestMapper;
import com.mimo.mapper.TeamMemberMapper;
import com.mimo.mapper.UserMapper;
import com.mimo.mapper.TeamMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.NotificationMapper;
import com.mimo.entity.Notification;
import com.mimo.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@Slf4j
@RequiredArgsConstructor
public class ApprovalService {

    private final ApprovalRequestMapper approvalRequestMapper;
    private final TeamMemberMapper teamMemberMapper;
    private final UserMapper userMapper;
    private final TeamMapper teamMapper;
    private final ProjectMapper projectMapper;
    private final ApprovalExecutionService approvalExecutionService;
    private final NotificationService notificationService;
    private final AccessControlService accessControlService;

    public IPage<ApprovalRequestVO> history(Long actor, int page, int size, String filter, Long id) {
        LambdaQueryWrapper<ApprovalRequest> query = new LambdaQueryWrapper<>();
        if (!accessControlService.isSystemAdmin(actor)) {
            List<Long> teams = teamMemberMapper.selectList(new LambdaQueryWrapper<TeamMember>()
                    .eq(TeamMember::getUserId, actor)).stream()
                    .map(TeamMember::getTeamId).distinct().filter(t -> isAdmin(actor, t)).toList();
            if (teams.isEmpty()) throw new BusinessException(ResultCode.FORBIDDEN, "仅管理员可查看审批历史");
            query.in(ApprovalRequest::getTeamId, teams);
        }
        switch (filter) {
            case "ALL" -> query.ne(ApprovalRequest::getStatus, "PENDING");
            case "FAILED" -> query.eq(ApprovalRequest::getStatus, "APPROVED")
                    .eq(ApprovalRequest::getExecStatus, "FAILED");
            case "APPROVED", "REJECTED", "EXPIRED", "WITHDRAWN" -> query.eq(ApprovalRequest::getStatus, filter);
            default -> throw new BusinessException(ResultCode.BAD_REQUEST, "未知历史筛选条件");
        }
        query.eq(id != null, ApprovalRequest::getId, id)
                .orderByDesc(ApprovalRequest::getUpdatedAt, ApprovalRequest::getId);
        IPage<ApprovalRequest> rows = approvalRequestMapper.selectPage(new Page<>(page, size), query);
        Page<ApprovalRequestVO> out = new Page<>(page, size, rows.getTotal());
        out.setRecords(toVOList(rows.getRecords()));
        return out;
    }

    /**
     * 创建审批请求
     */
    @Transactional
    public ApprovalRequestVO create(ApprovalRequestDTO dto, Long requesterId) {
        // 验证用户是该团队成员
        TeamMember member = teamMemberMapper.selectOne(new LambdaQueryWrapper<TeamMember>()
                .eq(TeamMember::getTeamId, dto.getTeamId())
                .eq(TeamMember::getUserId, requesterId));
        if (member == null) {
            throw new BusinessException(ResultCode.FORBIDDEN, "您不是该团队成员");
        }

        // v2.22.30（BUG-211）：审批单里的 teamId 和 dataJson.projectId 以前互不校验。
        // 于是可以在**自己**的团队里提一条「删除项目 <别人团队项目的 id>」：审批人看到的是一条
        // 本团队的普通申请，点"通过"就真把别人团队的项目删了（含它的看板列与全部任务）。
        // 这是典型的混淆代理 —— 审批人没做错任何事，错在这张单子没人核对归属。
        if ("ISSUE_CLAIM".equalsIgnoreCase(dto.getTargetType())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "请从工作项发起认领");
        }
        requireTargetBelongsToTeam(dto);

        ApprovalRequest request = new ApprovalRequest();
        request.setTeamId(dto.getTeamId());
        request.setProjectId(dto.getProjectId());
        request.setRequesterId(requesterId);
        request.setTargetType(dto.getTargetType());
        request.setTitle(dto.getTitle());
        request.setDescription(dto.getDescription());
        request.setDataJson(dto.getDataJson());
        request.setStatus("PENDING");
        approvalRequestMapper.insert(request);

        return toVO(request);
    }

    /**
     * 审批单里的目标对象必须属于这张单子的团队（v2.22.30 / BUG-211）。
     *
     * <p>只认 dataJson 里的 {@code projectId}（会带它的是删项目/改项目/加成员这类）。
     * 没有这个字段就放行 —— 认领任务、建项目这类本来就不带项目归属。
     */
    private void requireTargetBelongsToTeam(ApprovalRequestDTO dto) {
        if (dto.getDataJson() == null || dto.getDataJson().isEmpty()) return;
        Long projectId;
        try {
            com.fasterxml.jackson.databind.JsonNode node =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(dto.getDataJson());
            if (node == null || !node.hasNonNull("projectId")) return;
            projectId = node.get("projectId").asLong();
        } catch (Exception e) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "审批数据格式不正确");
        }
        if ("PROJECT_DELETE".equals(dto.getTargetType())) dto.setProjectId(projectId);
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        if (!java.util.Objects.equals(project.getTeamId(), dto.getTeamId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "这个项目不属于该团队，无法发起审批");
        }
    }

    /**
     * 获取所有待审批列表(仅系统admin)
     */
    public List<ApprovalRequestVO> listAllPending() {
        List<ApprovalRequest> requests = approvalRequestMapper.selectList(
                        new LambdaQueryWrapper<ApprovalRequest>()
                                .eq(ApprovalRequest::getStatus, "PENDING")
                                .orderByDesc(ApprovalRequest::getCreatedAt));
        return toVOList(requests);
    }

    /**
     * 获取团队待审批列表(管理员可见)
     */
    public List<ApprovalRequestVO> listPendingByTeam(Long teamId) {
        List<ApprovalRequest> requests = approvalRequestMapper.selectList(
                        new LambdaQueryWrapper<ApprovalRequest>()
                                .eq(ApprovalRequest::getTeamId, teamId)
                                .eq(ApprovalRequest::getStatus, "PENDING")
                                .orderByDesc(ApprovalRequest::getCreatedAt));
        return toVOList(requests);
    }

    /**
     * 获取我提过的审批申请（v2.22.46 起真分页）。
     *
     * <p>BUG-250：这个接口以前把 {@code page}/{@code size} 收下就丢 —— 实测
     * {@code /approvals/my?page=2&size=2} 照样吐 25 条。一个人的申请只会越来越多
     * （离职、换团队、历史项目），全量吐一遍既慢又让界面只能整页渲染。
     *
     * @param page 从 1 开始
     * @param size 每页条数（上限由控制器校验）
     */
    public IPage<ApprovalRequestVO> listMyRequests(Long userId, int page, int size) {
        Page<ApprovalRequestVO> out = new Page<>(page, size);
        if (userId == null) {
            out.setTotal(0);
            out.setRecords(List.of());
            return out;
        }
        IPage<ApprovalRequest> rows = approvalRequestMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<ApprovalRequest>()
                        .eq(ApprovalRequest::getRequesterId, userId)
                        .orderByDesc(ApprovalRequest::getCreatedAt)
                        .orderByDesc(ApprovalRequest::getId));
        out.setTotal(rows.getTotal());
        out.setRecords(toVOList(rows.getRecords()));
        return out;
    }

    /**
     * 「我的审批申请」各状态各几条（v2.22.46）。
     *
     * <p>分页之后页签上的数字不能再是列表长度 —— 那回答的是"这一页有几条"。
     */
    public ApprovalCountsVO countsMy(Long userId) {
        ApprovalCountsVO vo = new ApprovalCountsVO();
        if (userId == null) return vo;
        for (Map<String, Object> row : approvalRequestMapper.countByStatusForRequester(userId)) {
            String st = row.get("status") == null ? "" : String.valueOf(row.get("status"));
            long n = row.get("total") == null ? 0L : ((Number) row.get("total")).longValue();
            vo.setAll(vo.getAll() + n);
            switch (st) {
                case "PENDING": vo.setPending(n); break;
                case "APPROVED": vo.setApproved(n); break;
                case "REJECTED": vo.setRejected(n); break;
                default: break; // 历史脏状态：只计进 all
            }
        }
        return vo;
    }

    /**
     * 批量转VO，避免N+1查询
     */
    private List<ApprovalRequestVO> toVOList(List<ApprovalRequest> requests) {
        if (requests.isEmpty()) return List.of();
        // 批量预加载
        Set<Long> teamIds = requests.stream().map(ApprovalRequest::getTeamId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> projectIds = requests.stream().map(ApprovalRequest::getProjectId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> requesterIds = requests.stream().map(ApprovalRequest::getRequesterId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> approverIds = requests.stream().map(ApprovalRequest::getApproverId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, Team> teamMap = teamIds.isEmpty() ? Collections.emptyMap() :
                teamMapper.selectBatchIds(teamIds).stream().collect(Collectors.toMap(Team::getId, t -> t));
        Map<Long, Project> projectMap = projectIds.isEmpty() ? Collections.emptyMap() :
                projectMapper.selectBatchIds(projectIds).stream().collect(Collectors.toMap(Project::getId, p -> p));

        Set<Long> allUserIds = new HashSet<>(); allUserIds.addAll(requesterIds); allUserIds.addAll(approverIds);
        Map<Long, User> userMap = allUserIds.isEmpty() ? Collections.emptyMap() :
                userMapper.selectBatchIds(allUserIds).stream().collect(Collectors.toMap(User::getId, u -> u));

        return requests.stream().map(r -> toVO(r, teamMap, projectMap, userMap)).collect(Collectors.toList());
    }

    /**
     * 审批通过
     */
    @Transactional
    public String approve(Long requestId, Long approverId) {
        ApprovalRequest request = approvalRequestMapper.lockForDecision(requestId);
        if (request == null) throw new BusinessException(ResultCode.NOT_FOUND, "审批请求不存在");
        if (!"PENDING".equals(request.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "该请求已被处理");
        }

        // 验证审批人是团队管理员或系统admin
        if (!isAdmin(approverId, request.getTeamId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有管理员可以审批");
        }

        request.setStatus("APPROVED");
        request.setApproverId(approverId);
        request.setApprovedAt(LocalDateTime.now());
        approvalRequestMapper.updateById(request);

        // 执行实际操作：失败不再静默吞掉，执行结果记在 exec_status 上并可重试（KNOWN-006）
        runApprovedAction(request);
        sendApprovalNotification(request, "APPROVED", null);
        return request.getExecStatus();
    }

    /**
     * 审批拒绝
     */
    @Transactional
    public void reject(Long requestId, Long approverId, String reason) {
        ApprovalRequest request = approvalRequestMapper.lockForDecision(requestId);
        if (request == null) throw new BusinessException(ResultCode.NOT_FOUND, "审批请求不存在");
        if (!"PENDING".equals(request.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "该请求已被处理");
        }

        // 验证审批人是团队管理员或系统admin
        if (!isAdmin(approverId, request.getTeamId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有管理员可以审批");
        }

        request.setStatus("REJECTED");
        request.setApproverId(approverId);
        request.setApprovedAt(LocalDateTime.now());
        request.setRejectReason(reason);
        approvalRequestMapper.updateById(request);

        // 通知申请人审批被拒绝
        sendApprovalNotification(request, "REJECTED", reason);
    }

    /**
     * 撤回审批请求（仅请求者可操作）
     */
    @Transactional
    public void withdraw(Long requestId, Long requesterId) {
        ApprovalRequest request = approvalRequestMapper.lockForDecision(requestId);
        if (request == null) throw new BusinessException(ResultCode.NOT_FOUND, "审批请求不存在");
        
        // 验证是请求者本人
        if (!request.getRequesterId().equals(requesterId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只能撤回自己的审批请求");
        }
        
        if (!"PENDING".equals(request.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "只能撤回待处理的请求");
        }
        
        request.setStatus("WITHDRAWN");
        request.setRejectReason("用户主动撤回");
        approvalRequestMapper.updateById(request);
    }

    /**
     * 清理超时的审批请求（超过指定天数未处理自动拒绝）
     */
    @Transactional
    public int cleanupExpiredRequests(int expireDays) {
        LocalDateTime expireTime = LocalDateTime.now().minusDays(expireDays);
        
        List<ApprovalRequest> expiredRequests = approvalRequestMapper.selectList(
                new LambdaQueryWrapper<ApprovalRequest>()
                        .eq(ApprovalRequest::getStatus, "PENDING")
                        .lt(ApprovalRequest::getCreatedAt, expireTime));
        
        int count = 0;
        for (ApprovalRequest candidate : expiredRequests) {
            ApprovalRequest request = approvalRequestMapper.lockForDecision(candidate.getId());
            if (request == null || !"PENDING".equals(request.getStatus())) continue;
            request.setStatus("EXPIRED");
            request.setRejectReason("超时自动拒绝（" + expireDays + "天未处理）");
            approvalRequestMapper.updateById(request);
            count++;
        }
        
        return count;
    }

    /**
     * 检查是否为管理员(系统admin 或 团队admin)
     *
     * <p>判定口径统一在 {@link AccessControlService}，见计划书 §七「新旧权限判断并存」。
     */
    private boolean isAdmin(Long userId, Long teamId) {
        return accessControlService.isTeamAdmin(userId, teamId);
    }

    /**
     * 重试执行（审批已通过但动作没执行成功时使用）。
     *
     * <p>KNOWN-006：审批通过后执行失败以前没有任何痕迹，用户只能看到「已通过」却拿不到东西。
     * 现在执行结果落在 exec_status / exec_error / exec_attempts 上，失败可由此入口补执行。
     *
     * @return 本次执行后的 execStatus（SUCCESS / FAILED）
     */
    @Transactional
    public String retryExecution(Long requestId, Long operatorId) {
        ApprovalRequest request = approvalRequestMapper.lockForDecision(requestId);
        if (request == null) throw new BusinessException(ResultCode.NOT_FOUND, "审批请求不存在");
        if (!isAdmin(operatorId, request.getTeamId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有管理员可以重试执行");
        }
        if (!"APPROVED".equals(request.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "只有已通过的审批才能重试执行");
        }
        if ("SUCCESS".equals(request.getExecStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该审批已执行成功，无需重试");
        }
        runApprovedAction(request);
        return request.getExecStatus();
    }

    /**
     * 执行审批通过后的实际操作，并把执行结果写回审批记录。
     *
     * <p>执行本身跑在独立事务里（{@link ApprovalExecutionService#execute}）：
     * 失败只回滚执行自己，审批状态保留，失败原因落在 exec_error 上。
     */
    private void runApprovedAction(ApprovalRequest request) {
        request.setExecAttempts((request.getExecAttempts() == null ? 0 : request.getExecAttempts()) + 1);
        request.setLastExecAt(LocalDateTime.now());
        try {
            approvalExecutionService.execute(request);
            request.setExecStatus("SUCCESS");
            request.setExecError(null);
        } catch (Exception e) {
            request.setExecStatus("FAILED");
            request.setExecError(buildExecError(e));
            log.error("审批通过后执行失败，可通过重试接口补执行: approvalId={}, targetType={}, attempts={}",
                    request.getId(), request.getTargetType(), request.getExecAttempts(), e);
        }
        approvalRequestMapper.updateById(request);
    }

    /** 失败原因截断到 500 字（列宽），避免长堆栈把记录撑爆 */
    private String buildExecError(Exception e) {
        String msg = e.getMessage();
        if (msg == null || msg.isBlank()) {
            msg = e.getClass().getSimpleName();
        }
        return msg.length() > 500 ? msg.substring(0, 500) : msg;
    }

    private ApprovalRequestVO toVO(ApprovalRequest entity) {
        return toVO(entity,
                entity.getTeamId() != null ? Map.of(entity.getTeamId(), teamMapper.selectById(entity.getTeamId())) : Collections.emptyMap(),
                entity.getProjectId() != null ? Map.of(entity.getProjectId(), projectMapper.selectById(entity.getProjectId())) : Collections.emptyMap(),
                Stream.of(entity.getRequesterId(), entity.getApproverId()).filter(Objects::nonNull)
                        .collect(Collectors.toList()).isEmpty() ? Collections.emptyMap() :
                        userMapper.selectBatchIds(Stream.of(entity.getRequesterId(), entity.getApproverId()).filter(Objects::nonNull).collect(Collectors.toList()))
                                .stream().collect(Collectors.toMap(User::getId, u -> u))
        );
    }

    private ApprovalRequestVO toVO(ApprovalRequest entity, Map<Long, Team> teamMap, Map<Long, Project> projectMap, Map<Long, User> userMap) {
        ApprovalRequestVO vo = new ApprovalRequestVO();
        vo.setId(entity.getId());
        vo.setTeamId(entity.getTeamId());
        vo.setProjectId(entity.getProjectId());
        vo.setRequesterId(entity.getRequesterId());
        vo.setTargetType(entity.getTargetType());
        vo.setTitle(entity.getTitle());
        vo.setDescription(entity.getDescription());
        vo.setDataJson(entity.getDataJson());
        vo.setStatus(entity.getStatus());
        vo.setApproverId(entity.getApproverId());
        vo.setApprovedAt(entity.getApprovedAt());
        vo.setRejectReason(entity.getRejectReason());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        // KNOWN-006：审批结果和执行结果分开暴露，前端能看出「通过了但没执行成功」
        vo.setExecStatus(entity.getExecStatus());
        vo.setExecError(entity.getExecError());
        vo.setExecAttempts(entity.getExecAttempts());
        vo.setLastExecAt(entity.getLastExecAt());

        // 填充关联名称
        if (entity.getTeamId() != null) {
            Team team = teamMap.get(entity.getTeamId());
            if (team != null) vo.setTeamName(team.getName());
        }
        if (entity.getProjectId() != null) {
            Project project = projectMap.get(entity.getProjectId());
            if (project != null) vo.setProjectName(project.getName());
        }
        if (entity.getRequesterId() != null) {
            User user = userMap.get(entity.getRequesterId());
            if (user != null) vo.setRequesterUsername(user.getUsername());
        }
        if (entity.getApproverId() != null) {
            User user = userMap.get(entity.getApproverId());
            if (user != null) vo.setApproverUsername(user.getUsername());
        }
        return vo;
    }

    /**
     * 发送审批结果通知给申请人
     */
    private void sendApprovalNotification(ApprovalRequest request, String status, String reason) {
        try {
            Notification notification = new Notification();
            notification.setUserId(request.getRequesterId());
            notification.setType("APPROVAL_" + status);

            boolean approved = "APPROVED".equals(status);
            notification.setTitle(approved ? "审批已通过" : "审批被拒绝");
            StringBuilder content = new StringBuilder();
            content.append("您的审批请求「").append(request.getTitle()).append("」");
            content.append(approved ? "已被管理员通过" : "被管理员拒绝");
            if (approved && "FAILED".equals(request.getExecStatus())) {
                content.append("，但操作未执行成功，请联系管理员核查");
            }
            if (!approved && reason != null && !reason.isEmpty()) {
                content.append("，原因：").append(reason);
            }
            notification.setContent(content.toString());
            notification.setRelatedId(request.getId());
            notification.setRelatedType("APPROVAL_REQUEST");
            notification.setIsRead(0);

            notificationService.create(notification);
        } catch (Exception e) {
            log.warn("发送审批通知失败: {}", e.getMessage());
        }
    }
}
