package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.UserAdminDTO.DeleteUserResult;
import com.mimo.dto.UserAdminDTO.UserAdminVO;
import com.mimo.dto.UserAdminDTO.OwnedTeam;
import com.mimo.entity.Notification;
import com.mimo.entity.Project;
import com.mimo.entity.Team;
import com.mimo.entity.TeamMember;
import com.mimo.entity.User;
import com.mimo.entity.UserEmailAccount;
import com.mimo.entity.UserLevel;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.NotificationMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.ProjectMemberMapper;
import com.mimo.mapper.TeamMapper;
import com.mimo.mapper.TeamMemberMapper;
import com.mimo.mapper.UserEmailAccountMapper;
import com.mimo.mapper.UserLevelMapper;
import com.mimo.mapper.UserMapper;
import com.mimo.entity.ActivityLog;
import com.mimo.entity.ProjectMember;
import com.mimo.mapper.ActivityLogMapper;
import com.mimo.support.RowCaches;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 账号生命周期（v2.22.38）：停用 / 恢复 / 删除。
 *
 * <p><b>为什么要有这个类</b>：这套系统里"人"以前没有下线这条路 —— `users` 有 `deleted` 列，
 * 但**没有任何接口**能把一个账号关掉。离职的人只能被移出团队，账号还在：还能登录、
 * 还能被搜索到、还能被邀请。`e2e/cleanup-residue.sql` 开头那句"没有删除用户 API"就是这条欠账。
 *
 * <p><b>三条设计原则</b>（每条都对应一个"不这么做就会撒谎"的场景）：
 * <ol>
 *   <li><b>停用 ≠ 删除</b>：停用可恢复（请假、临时冻结），删除不可恢复。
 *       两者都用，不能只做删除 —— 现实中绝大多数情况是"先停一下"。</li>
 *   <li><b>停用必须<u>立刻</u>生效</b>：`JwtAuthenticationFilter` 每个请求看一次状态，
 *       所以停完之后他手上那张 24 小时的 token 下一次请求就进不来，而不是等它自然过期。</li>
 *   <li><b>删除前先把"他身上还挂着的东西"摆出来</b>：他是团队群主 / 项目负责人时**拒绝删除**
 *       并说清是哪个（必须先转交 —— 这两处的负责人都是别人接手才能继续的事实），
 *       他手上还有活时要 `force` 确认（这些卡会变成未指派）。删完把"他的历史还在"讲明白，
 *       否则用户以为删干净了、日后查审计发现评论还在，反而像 bug。</li>
 * </ol>
 *
 * <p><b>管理范围</b>：系统管理员可管全部；团队管理员只能管**自己管理的团队里的人**。
 * 这条和"团队管理员能管这个团队的所有项目"是同一个思路 —— 权限跟着他实际能负责的范围走。
 */
@Service
@Slf4j
public class UserAdminService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_DISABLED = "DISABLED";

    private static final String NOTIFY_DISABLED = "ACCOUNT_DISABLED";
    private static final String NOTIFY_ENABLED = "ACCOUNT_ENABLED";

    private final UserMapper userMapper;
    private final TeamMapper teamMapper;
    private final TeamMemberMapper teamMemberMapper;
    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper projectMemberMapper;
    private final IssueMapper issueMapper;
    private final UserLevelMapper userLevelMapper;
    private final UserEmailAccountMapper userEmailAccountMapper;
    private final NotificationMapper notificationMapper;
    private final ActivityLogMapper activityLogMapper;
    private final NotificationService notificationService;
    private final AccessControlService accessControlService;
    /** v2.22.43：人走了，他名下的待审变更申请必须一起收尾 —— 否则它们会一直焊着别人的卡 */
    private final ChangeRequestCleanupService changeRequestCleanupService;
    private final PasswordEncoder passwordEncoder;

    public UserAdminService(UserMapper userMapper, TeamMapper teamMapper, TeamMemberMapper teamMemberMapper,
                            ProjectMapper projectMapper, ProjectMemberMapper projectMemberMapper,
                            IssueMapper issueMapper, UserLevelMapper userLevelMapper,
                            UserEmailAccountMapper userEmailAccountMapper, NotificationMapper notificationMapper,
                            ActivityLogMapper activityLogMapper, NotificationService notificationService,
                            AccessControlService accessControlService,
                            ChangeRequestCleanupService changeRequestCleanupService,
                            PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.teamMapper = teamMapper;
        this.teamMemberMapper = teamMemberMapper;
        this.projectMapper = projectMapper;
        this.projectMemberMapper = projectMemberMapper;
        this.issueMapper = issueMapper;
        this.userLevelMapper = userLevelMapper;
        this.userEmailAccountMapper = userEmailAccountMapper;
        this.notificationMapper = notificationMapper;
        this.activityLogMapper = activityLogMapper;
        this.notificationService = notificationService;
        this.accessControlService = accessControlService;
        this.changeRequestCleanupService = changeRequestCleanupService;
        this.passwordEncoder = passwordEncoder;
    }

    // ═══════════════════════════════════════════════════════════════
    // 列表
    // ═══════════════════════════════════════════════════════════════

    /**
     * 账号列表。系统管理员看全部；团队管理员只看自己管理的团队里的人（不然他能看到全公司名单）。
     */
    public IPage<UserAdminVO> list(String keyword, String status, int page, int size, Long operatorId) {
        LambdaQueryWrapper<User> qw = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String k = keyword.trim();
            qw.and(w -> w.like(User::getUsername, k).or().like(User::getEmail, k));
        }
        if (status != null && !status.isBlank()) {
            qw.eq(User::getStatus, status.trim().toUpperCase());
        }

        boolean systemAdmin = accessControlService.isSystemAdmin(operatorId);
        List<Long> visibleTeamIds = systemAdmin ? List.of() : adminTeamIds(operatorId);
        if (!systemAdmin) {
            if (visibleTeamIds.isEmpty()) {
                throw new BusinessException(ResultCode.FORBIDDEN, "只有系统管理员或团队管理员能看账号列表");
            }
            List<Long> memberIds = memberIdsOfTeams(visibleTeamIds);
            if (memberIds.isEmpty()) {
                return new Page<UserAdminVO>(page, size, 0);
            }
            qw.in(User::getId, memberIds);
        }

        qw.orderByDesc(User::getId);
        IPage<User> raw = userMapper.selectPage(new Page<>(page, size), qw);
        IPage<UserAdminVO> out = new Page<>(page, size, raw.getTotal());
        out.setRecords(raw.getRecords().stream().map(u -> toVO(u, operatorId, systemAdmin)).collect(Collectors.toList()));
        return out;
    }

    public UserAdminVO detail(Long targetId, Long operatorId) {
        User target = userMapper.selectById(targetId);
        if (target == null) throw new BusinessException(ResultCode.USER_NOT_FOUND, "这个用户不存在（可能已被删除）");
        boolean systemAdmin = accessControlService.isSystemAdmin(operatorId);
        requireManageable(targetId, operatorId, systemAdmin);
        return toVO(target, operatorId, systemAdmin);
    }

    // ═══════════════════════════════════════════════════════════════
    // 停用 / 恢复
    // ═══════════════════════════════════════════════════════════════

    @Transactional
    public UserAdminVO disable(Long targetId, String reason, Long operatorId) {
        if (targetId == null) throw new BusinessException(ResultCode.BAD_REQUEST, "要停用哪个账号？");
        if (targetId.equals(operatorId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不能停用自己的账号");
        }
        User target = requireUser(targetId);
        boolean systemAdmin = accessControlService.isSystemAdmin(operatorId);
        requireManageable(targetId, operatorId, systemAdmin);
        if (!isActive(target)) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "「" + target.getUsername() + "」已经是停用状态，不用再停一次");
        }
        requireNotLastAdmin(target);

        String why = (reason == null || reason.isBlank()) ? null : reason.trim();
        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, targetId)
                .set(User::getStatus, STATUS_DISABLED)
                .set(User::getDisabledAt, LocalDateTime.now())
                .set(User::getDisabledReason, why));
        RowCaches.invalidateAll();

        // v2.22.43：他名下的待审变更申请跟着一起作废。
        // 不这么做的话，这个人登不进来之后那些申请永远没人能撤回，而被它们锁住的卡谁都改不了。
        int voided = changeRequestCleanupService.voidPendingOfUser(targetId,
                "申请人已被停用" + (why == null ? "" : "（" + why + "）") + "，申请自动作废", operatorId);

        String detail = "停用了账号「" + target.getUsername() + "」" + (why == null ? "" : "，原因：" + why)
                + (voided > 0 ? "；并作废了他名下 " + voided + " 条待审变更申请" : "");
        writeAudit(operatorId, targetId, "DISABLE", detail);
        notify(targetId, NOTIFY_DISABLED, "你的账号已被停用",
                "管理员停用了你的账号" + (why == null ? "" : "，原因：" + why)
                        + "。你现在无法登录，联系管理员恢复后才能继续使用。" + detailOperator(operatorId));

        log.info("账号停用: target={} operator={} reason={}", targetId, operatorId, why);
        return toVO(requireUser(targetId), operatorId, systemAdmin);
    }

    @Transactional
    public UserAdminVO enable(Long targetId, Long operatorId) {
        User target = requireUser(targetId);
        boolean systemAdmin = accessControlService.isSystemAdmin(operatorId);
        requireManageable(targetId, operatorId, systemAdmin);
        if (isActive(target)) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "「" + target.getUsername() + "」本来就能登录，不用恢复");
        }

        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, targetId)
                .set(User::getStatus, STATUS_ACTIVE)
                .set(User::getDisabledAt, null)
                .set(User::getDisabledReason, null));
        RowCaches.invalidateAll();

        writeAudit(operatorId, targetId, "ENABLE", "恢复了账号「" + target.getUsername() + "」的登录权限");
        notify(targetId, NOTIFY_ENABLED, "你的账号已恢复",
                "管理员恢复了你的账号，现在可以正常登录了。" + detailOperator(operatorId));

        log.info("账号恢复: target={} operator={}", targetId, operatorId);
        return toVO(requireUser(targetId), operatorId, systemAdmin);
    }

    // ═══════════════════════════════════════════════════════════════
    // 删除
    // ═══════════════════════════════════════════════════════════════

    /**
     * 删除账号（不可恢复）。管理员操作。
     *
     * @param force 他手上还有未完成工作项时为 true 才继续（这些卡改成「未指派」）
     */
    @Transactional
    public DeleteUserResult delete(Long targetId, boolean force, Long operatorId) {
        if (targetId == null) throw new BusinessException(ResultCode.BAD_REQUEST, "要删除哪个账号？");
        if (targetId.equals(operatorId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不能删除自己的账号；要离开请用「注销我的账号」");
        }
        boolean systemAdmin = accessControlService.isSystemAdmin(operatorId);
        requireManageable(targetId, operatorId, systemAdmin);
        return doDelete(requireUser(targetId), force, operatorId);
    }

    /**
     * 自助注销：本人 + 密码确认。规则和后台删除完全一致（管理员能拦住的，本人也拦得住），
     * 否则"我能删自己，但删不掉我的团队"就成了一个只有本人才会遇到的黑洞。
     */
    @Transactional
    public DeleteUserResult deleteSelf(Long userId, String password, boolean force) {
        User me = requireUser(userId);
        if (password == null || !passwordEncoder.matches(password, me.getPassword())) {
            throw new BusinessException(ResultCode.PASSWORD_ERROR, "密码不正确，没有注销任何东西");
        }
        return doDelete(me, force, userId);
    }

    /** 删除的真正实现：停用/删除共用的前置检查都在这儿，两条入口只有"谁在操作"不同。 */
    private DeleteUserResult doDelete(User target, boolean force, Long operatorId) {
        requireNotLastAdmin(target);

        // ① 他是团队群主？—— 群主是"必须有人在"的位置，不能靠删除绕过
        List<Team> ownedTeams = teamMapper.selectList(
                new LambdaQueryWrapper<Team>().eq(Team::getOwnerId, target.getId()));
        if (!ownedTeams.isEmpty()) {
            throw new BusinessException(ResultCode.USER_OWNS_TEAM,
                    "「" + target.getUsername() + "」还是 " + ownedTeams.size() + " 个团队的群主："
                            + namesOfTeams(ownedTeams)
                            + "。请先在「团队」里把群主转交给别人，再删除账号。");
        }

        // ② 他是项目负责人？—— 同上，"转交项目"是唯一的出路
        List<Project> ownedProjects = projectMapper.selectList(
                new LambdaQueryWrapper<Project>().eq(Project::getOwnerId, target.getId()));
        if (!ownedProjects.isEmpty()) {
            throw new BusinessException(ResultCode.USER_OWNS_PROJECT,
                    "「" + target.getUsername() + "」还是 " + ownedProjects.size() + " 个项目的负责人："
                            + namesOfProjects(ownedProjects)
                            + "。请先在项目里「转交负责人」，再删除账号。");
        }

        // ③ 他手上还有没做完的活？—— 说清多少条，force 才继续
        Long openCount = issueMapper.countOpenByAssigneeGlobal(target.getId());
        long open = openCount == null ? 0 : openCount;
        if (open > 0 && !force) {
            throw new BusinessException(ResultCode.USER_HAS_OPEN_ISSUES,
                    "「" + target.getUsername() + "」手上还有 " + open + " 个未完成的工作项。"
                            + "删除后这些工作项会变成「未指派」。确定的话确认「强制删除」再来一次。");
        }

        // ④ 执行：身份关系清掉，工作项改成未指派，账号打墓碑。历史（评论/工时/聊天/审计）保留。
        int unassigned = issueMapper.clearAssigneeOfOpenIssuesGlobal(target.getId());

        int removedTeam = teamMemberMapper.delete(
                new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getUserId, target.getId()));
        int removedProject = projectMemberMapper.delete(
                new LambdaQueryWrapper<ProjectMember>().eq(ProjectMember::getUserId, target.getId()));
        userLevelMapper.delete(new LambdaQueryWrapper<UserLevel>().eq(UserLevel::getUserId, target.getId()));
        userEmailAccountMapper.delete(
                new LambdaQueryWrapper<UserEmailAccount>().eq(UserEmailAccount::getUserId, target.getId()));
        notificationMapper.delete(new LambdaQueryWrapper<Notification>().eq(Notification::getUserId, target.getId()));
        // RBAC 授权（user_roles）也一起清：不清的话这个 id 日后被复用就会继承别人的权限
        clearRbacRoles(target.getId());

        // v2.22.43：删号之前先收尾（打完墓碑这个人就查不出来了，他那些申请再也没人收）
        int voided = changeRequestCleanupService.voidPendingOfUser(target.getId(),
                "申请人账号已被删除，申请自动作废", operatorId);

        userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, target.getId())
                .set(User::getDeleted, 1)
                .set(User::getDeletedAt, LocalDateTime.now()));

        RowCaches.invalidateAll();

        String detail = "删除了账号「" + target.getUsername() + "」：未完成工作项 " + unassigned
                + " 个改为未指派，清掉团队关系 " + removedTeam + " 条、项目关系 " + removedProject + " 条"
                + (voided > 0 ? "；并作废了他名下 " + voided + " 条待审变更申请" : "");
        writeAudit(operatorId, target.getId(), "DELETE", detail);
        log.info("账号删除: target={} operator={} unassigned={} teams={} projects={}",
                target.getId(), operatorId, unassigned, removedTeam, removedProject);

        DeleteUserResult result = new DeleteUserResult();
        result.setUserId(target.getId());
        result.setUsername(target.getUsername());
        result.setUnassignedIssueCount(unassigned);
        result.setRemovedTeamCount(removedTeam);
        result.setRemovedProjectCount(removedProject);
        result.setKeptHistory(List.of("评论", "工时记录", "聊天消息", "审计日志", "已完成工作项的指派人"));
        return result;
    }

    /** RBAC 授权清理（user_roles 用原生 SQL 删，免得为了一个 DELETE 再引一个 mapper） */
    private void clearRbacRoles(Long userId) {
        try {
            userMapper.deleteUserRoles(userId);
        } catch (Exception e) {
            // 表不存在（纯 mimo-app 环境）不该让删除失败：账号已经删了，权限行清不掉也只是残留
            log.warn("清理 user_roles 失败（忽略）: {}", e.getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 离职交接（v2.22.39）
    // ═══════════════════════════════════════════════════════════════

    /**
     * 把 {@code fromUserId} 名下的活交给 {@code toUserId}。
     *
     * <p>为什么这是必需的一步，而不是锦上添花：停用/删除只是"关掉登录门"，
     * 他手上那堆未完成工作项不会自己长脚。上一轮给的兜底是"改成未指派" ——
     * 那等于把一堆卡丢掉，项目负责人得一张一张手动认领。现实里的离职是"**交接给谁**"，
     * 所以这一轮把这句话做成一个动作：一次转完，并且**保证接手人看得见**（不在项目里就先加进去）。
     *
     * <p>三条约束（都是为了"交接完真的有人能动"）：
     * <ol>
     *   <li>接手人必须存在且账号 {@code ACTIVE} —— 交给一个同样进不来的人，等于没交接。</li>
     *   <li>接手人不在那些项目里时，**自动加进项目成员**并通知他（v2.22.37 起"能不能进项目"看成员表，
     *       不加进去他连卡都看不到）。</li>
     *   <li>可选把项目成员/团队身份也交过去；但**不交"群主/负责人"** —— 那是需要单独转交的事，
     *       顺手带过去会让原负责人以为自己还留着权力。</li>
     * </ol>
     */
    @Transactional
    public com.mimo.dto.UserAdminDTO.HandoverResult handover(Long fromUserId, Long toUserId,
                                                             boolean moveIssues, boolean moveMemberships,
                                                             Long operatorId) {
        if (fromUserId == null || toUserId == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "要交接给谁？请选择接手人");
        }
        if (fromUserId.equals(toUserId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不能把活交接给自己");
        }
        User from = requireUser(fromUserId);
        User to = requireUser(toUserId);
        boolean systemAdmin = accessControlService.isSystemAdmin(operatorId);
        requireManageable(fromUserId, operatorId, systemAdmin);

        User next = to;
        if (next.getStatus() != null && !STATUS_ACTIVE.equals(next.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "「" + next.getUsername() + "」的账号已被停用，不能接手工作项。请先恢复他的账号，或换一个人");
        }

        int movedIssues = 0;
        int addedProjects = 0;
        List<String> projectNames = new ArrayList<>();

        if (moveIssues) {
            List<Long> projectIds = issueMapper.openProjectIdsOfAssignee(fromUserId);
            for (Long projectId : projectIds) {
                Project project = projectMapper.selectById(projectId);
                if (project == null) continue;
                // 接手人必须在这个项目里，否则他看不到这些活 —— 交接就变成了"换了个看不见的人"
                boolean member = projectMemberMapper.exists(new LambdaQueryWrapper<ProjectMember>()
                        .eq(ProjectMember::getProjectId, projectId)
                        .eq(ProjectMember::getUserId, toUserId));
                if (!member) {
                    ProjectMember pm = new ProjectMember();
                    pm.setProjectId(projectId);
                    pm.setUserId(toUserId);
                    pm.setRole("ROLE_MEMBER");
                    pm.setJoinedAt(LocalDateTime.now());
                    projectMemberMapper.insert(pm);
                    addedProjects++;
                    notify(toUserId, "PROJECT_MEMBER_ADDED", "你被加入了项目「" + project.getName() + "」",
                            "因为「" + from.getUsername() + "」的工作要交接给你，你现在可以在「项目成员」里看到这个项目。");
                }
                if (projectNames.size() < 3) projectNames.add(project.getName());
            }
            if (!projectIds.isEmpty()) {
                movedIssues = issueMapper.reassignOpenIssuesGlobal(fromUserId, toUserId);
            }
        }

        int movedProjectMembers = 0;
        int movedTeamMembers = 0;
        if (moveMemberships) {
            for (ProjectMember pm : projectMemberMapper.selectList(
                    new LambdaQueryWrapper<ProjectMember>().eq(ProjectMember::getUserId, fromUserId))) {
                boolean has = projectMemberMapper.exists(new LambdaQueryWrapper<ProjectMember>()
                        .eq(ProjectMember::getProjectId, pm.getProjectId())
                        .eq(ProjectMember::getUserId, toUserId));
                if (!has) {
                    ProjectMember copy = new ProjectMember();
                    copy.setProjectId(pm.getProjectId());
                    copy.setUserId(toUserId);
                    copy.setRole("ROLE_MEMBER");
                    copy.setJoinedAt(LocalDateTime.now());
                    projectMemberMapper.insert(copy);
                    movedProjectMembers++;
                }
            }
            for (TeamMember tm : teamMemberMapper.selectList(
                    new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getUserId, fromUserId))) {
                boolean has = teamMemberMapper.exists(new LambdaQueryWrapper<TeamMember>()
                        .eq(TeamMember::getTeamId, tm.getTeamId())
                        .eq(TeamMember::getUserId, toUserId));
                if (!has) {
                    TeamMember copy = new TeamMember();
                    copy.setTeamId(tm.getTeamId());
                    copy.setUserId(toUserId);
                    copy.setRole("ROLE_MEMBER");
                    copy.setJoinedAt(LocalDateTime.now());
                    teamMemberMapper.insert(copy);
                    movedTeamMembers++;
                }
            }
        }

        String detail = "把「" + from.getUsername() + "」的工作交接给「" + to.getUsername() + "」："
                + "工作项 " + movedIssues + " 个，补进项目 " + addedProjects + " 个，"
                + "项目关系 " + movedProjectMembers + " 条、团队关系 " + movedTeamMembers + " 条";
        writeAudit(operatorId, fromUserId, "HANDOVER", detail);

        notify(fromUserId, "HANDOVER_GIVEN", "你的工作已经交接给「" + to.getUsername() + "」",
                movedIssues > 0
                        ? "你名下 " + movedIssues + " 个未完成工作项已经转给「" + to.getUsername() + "」，你不用再处理它们。"
                        : "没有需要交接的未完成工作项。" + detail);
        notify(toUserId, "HANDOVER_RECEIVED", "「" + from.getUsername() + "」的工作交接给你了",
                movedIssues > 0
                        ? "你名下新增 " + movedIssues + " 个未完成工作项"
                          + (projectNames.isEmpty() ? "" : "（来自项目：" + String.join("、", projectNames) + "）") + "。"
                        : "这次交接没有带来新的工作项。");

        com.mimo.dto.UserAdminDTO.HandoverResult result = new com.mimo.dto.UserAdminDTO.HandoverResult();
        result.setFromUserId(fromUserId);
        result.setToUserId(toUserId);
        result.setFromUsername(from.getUsername());
        result.setToUsername(to.getUsername());
        result.setMovedIssueCount(movedIssues);
        result.setAddedProjectCount(addedProjects);
        result.setMovedProjectMemberCount(movedProjectMembers);
        result.setMovedTeamMemberCount(movedTeamMembers);
        result.setProjectNames(projectNames);
        log.info("离职交接: from={} to={} issues={} addedProjects={} pm={} tm={} operator={}",
                fromUserId, toUserId, movedIssues, addedProjects, movedProjectMembers, movedTeamMembers, operatorId);
        return result;
    }

    // ═══════════════════════════════════════════════════════════════
    // 规则与工具
    // ═══════════════════════════════════════════════════════════════

    private User requireUser(Long targetId) {
        User target = userMapper.selectById(targetId);
        if (target != null) return target;
        // selectById 会被 @TableLogic 过滤：分成"已删除"和"压根没有"两句话，别都糊成"用户不存在"
        if (userMapper.countDeletedById(targetId) > 0) {
            throw new BusinessException(ResultCode.USER_DELETED, "这个账号已经被删除了");
        }
        throw new BusinessException(ResultCode.USER_NOT_FOUND, "这个用户不存在");
    }

    /** 能不能管这个人：系统管理员管全部；团队管理员管自己管理团队里的人。 */
    private void requireManageable(Long targetId, Long operatorId, boolean operatorIsSystemAdmin) {
        if (operatorIsSystemAdmin) return;
        // 权限不能倒挂（v2.22.38 实测出来的）：团队管理员和系统管理员可能在同一个团队里，
        // 只按"同团队"放行的话，团队管理员就能停用**系统管理员** —— 一个比他自己权限大的人。
        // 这种倒挂一旦发生，被停用的管理员连"谁停的"都查不下去。系统管理员的账号只归系统管理员管。
        if (accessControlService.isSystemAdmin(targetId)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "系统管理员只能由系统管理员停用或删除，团队管理员管不到这一层");
        }
        List<Long> myAdminTeams = adminTeamIds(operatorId);
        if (myAdminTeams.isEmpty()) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有系统管理员或团队管理员能管理账号");
        }
        boolean shared = teamMemberMapper.exists(new LambdaQueryWrapper<TeamMember>()
                .eq(TeamMember::getUserId, targetId)
                .in(TeamMember::getTeamId, myAdminTeams));
        if (!shared) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "「这个账号」不在你管理的团队里，你管不到它（只有系统管理员能管全部账号）");
        }
    }

    /**
     * 最后一个可用的系统管理员不能停用/删除。
     *
     * <p>不拦的话会出现"我把最后一个管理员停用了"——之后**没有任何人能改回来**（包括他自己），
     * 只能直接改数据库。这是那种"一旦发生就只能靠手工救"的状态，必须在入口拦住。
     */
    private void requireNotLastAdmin(User target) {
        if (!accessControlService.isSystemAdmin(target.getId())) return;
        List<User> actives = userMapper.selectList(
                new LambdaQueryWrapper<User>().eq(User::getStatus, STATUS_ACTIVE));
        long others = actives.stream()
                .filter(u -> !u.getId().equals(target.getId()))
                .filter(u -> accessControlService.isSystemAdmin(u.getId()))
                .count();
        if (others == 0) {
            throw new BusinessException(ResultCode.USER_LAST_ADMIN,
                    "「" + target.getUsername() + "」是最后一个还能用的系统管理员，"
                            + "停用或删除之后就没人能管理这个系统了。请先给另一个人系统管理员权限。");
        }
    }

    private List<Long> adminTeamIds(Long userId) {
        List<TeamMember> rows = teamMemberMapper.selectList(
                new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getUserId, userId));
        List<Long> adminTeams = new ArrayList<>();
        for (TeamMember tm : rows) {
            if (accessControlService.isTeamAdmin(userId, tm.getTeamId())) {
                adminTeams.add(tm.getTeamId());
            }
        }
        return adminTeams;
    }

    private List<Long> memberIdsOfTeams(List<Long> teamIds) {
        if (teamIds.isEmpty()) return List.of();
        return teamMemberMapper.selectList(
                        new LambdaQueryWrapper<TeamMember>().in(TeamMember::getTeamId, teamIds))
                .stream().map(TeamMember::getUserId).distinct().collect(Collectors.toList());
    }

    private static boolean isActive(User u) {
        return u.getStatus() == null || STATUS_ACTIVE.equalsIgnoreCase(u.getStatus());
    }

    private String namesOfTeams(List<Team> teams) {
        return teams.stream().limit(3).map(Team::getName).collect(Collectors.joining("、"))
                + (teams.size() > 3 ? " 等" : "");
    }

    private String namesOfProjects(List<Project> projects) {
        return projects.stream().limit(3).map(Project::getName).collect(Collectors.joining("、"))
                + (projects.size() > 3 ? " 等" : "");
    }

    private String detailOperator(Long operatorId) {
        User op = operatorId == null ? null : userMapper.selectById(operatorId);
        return op == null ? "" : "（操作人：" + op.getUsername() + "）";
    }

    private void writeAudit(Long operatorId, Long targetUserId, String action, String detail) {
        User operator = operatorId == null ? null : userMapper.selectById(operatorId);
        ActivityLog log = new ActivityLog();
        log.setUserId(operatorId);
        log.setUsername(operator == null ? "系统" : operator.getUsername());
        log.setTargetType("USER");
        log.setTargetId(targetUserId);
        log.setAction(action);
        log.setDetail(detail);
        activityLogMapper.insert(log);
    }

    private void notify(Long userId, String type, String title, String content) {
        if (userId == null) return;
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setRelatedId(userId);
        n.setRelatedType("USER");
        n.setIsRead(0);
        notificationService.create(n);
    }

    private UserAdminVO toVO(User u, Long operatorId, boolean operatorIsSystemAdmin) {
        UserAdminVO vo = new UserAdminVO();
        vo.setId(u.getId());
        vo.setUsername(u.getUsername());
        vo.setEmail(u.getEmail());
        vo.setAvatar(u.getAvatar());
        vo.setRole(u.getRole());
        vo.setStatus(isActive(u) ? STATUS_ACTIVE : STATUS_DISABLED);
        vo.setDisabledAt(u.getDisabledAt() == null ? null : u.getDisabledAt().toString());
        vo.setDisabledReason(u.getDisabledReason());
        vo.setCreatedAt(u.getCreatedAt() == null ? null : u.getCreatedAt().toString());
        vo.setSystemAdmin(accessControlService.isSystemAdmin(u.getId()));

        vo.setTeamCount((int) teamMemberMapper.selectCount(
                new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getUserId, u.getId())).longValue());
        vo.setProjectCount((int) projectMemberMapper.selectCount(
                new LambdaQueryWrapper<ProjectMember>().eq(ProjectMember::getUserId, u.getId())).longValue());
        Long open = issueMapper.countOpenByAssigneeGlobal(u.getId());
        vo.setOpenIssueCount(open == null ? 0 : open);
        LambdaQueryWrapper<Team> owned = new LambdaQueryWrapper<Team>().eq(Team::getOwnerId, u.getId());
        if (operatorIsSystemAdmin) {
            List<OwnedTeam> teams = teamMapper.selectList(owned.select(Team::getId, Team::getName)
                    .orderByAsc(Team::getId)).stream()
                    .map(team -> new OwnedTeam(team.getId(), team.getName())).collect(Collectors.toList());
            vo.setOwnedTeamCount(teams.size());
            vo.setOwnedTeams(teams);
        } else {
            vo.setOwnedTeamCount(teamMapper.selectCount(owned).intValue());
        }
        vo.setOwnedProjectCount((int) projectMapper.selectCount(
                new LambdaQueryWrapper<Project>().eq(Project::getOwnerId, u.getId())).longValue());

        boolean manageable;
        if (operatorIsSystemAdmin) {
            manageable = true;
        } else if (operatorId == null || operatorId.equals(u.getId())) {
            manageable = false;
        } else {
            List<Long> myAdminTeams = adminTeamIds(operatorId);
            manageable = !myAdminTeams.isEmpty() && teamMemberMapper.exists(
                    new LambdaQueryWrapper<TeamMember>()
                            .eq(TeamMember::getUserId, u.getId())
                            .in(TeamMember::getTeamId, myAdminTeams));
        }
        vo.setManageable(manageable);
        return vo;
    }
}
