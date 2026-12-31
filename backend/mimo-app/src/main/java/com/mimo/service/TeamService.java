package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.TeamDTO.*;
import com.mimo.dto.TeamPresenceVO;
import com.mimo.entity.Notification;
import com.mimo.entity.Project;
import com.mimo.entity.ProjectMember;
import com.mimo.entity.Team;
import com.mimo.entity.TeamMember;
import com.mimo.entity.User;
import com.mimo.entity.UserLevel;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.ProjectMemberMapper;
import com.mimo.mapper.TeamMapper;
import com.mimo.mapper.TeamMemberMapper;
import com.mimo.mapper.UserMapper;
import com.mimo.mapper.ActivityLogMapper;
import com.mimo.mapper.UserLevelMapper;
import com.mimo.entity.ActivityLog;
import com.mimo.support.RequestScopedCache;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TeamService {

    private final TeamMapper teamMapper;
    private final TeamMemberMapper teamMemberMapper;
    private final UserMapper userMapper;
    private final ActivityLogMapper activityLogMapper;
    private final ActivityLogService activityLogService;
    private final NotificationService notificationService;
    private final UserLevelMapper userLevelMapper;
    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper projectMemberMapper;
    private final ProjectService projectService;
    private final AccessControlService accessControlService;
    private final PresenceService presenceService;
    private final WebSocketService webSocketService;

    public TeamVO create(CreateRequest request, Long ownerId) {
        if (teamMapper.exists(new LambdaQueryWrapper<Team>().eq(Team::getName, request.getName()))) {
            throw new BusinessException(ResultCode.TEAM_NAME_EXISTS);
        }
        Team team = new Team();
        team.setName(request.getName());
        team.setDescription(request.getDescription());
        team.setOwnerId(ownerId);
        teamMapper.insert(team);
        // 创建者自动成为团队管理员（群主）
        TeamMember member = new TeamMember();
        member.setTeamId(team.getId());
        member.setUserId(ownerId);
        member.setRole("ROLE_ADMIN");
        teamMemberMapper.insert(member);
        RequestScopedCache.invalidate(RequestScopedCache.Namespace.PERMISSION);
        return toVO(team);
    }

    public TeamVO getById(Long teamId, Long viewerId) {
        Team team = teamMapper.selectById(teamId);
        if (team == null) throw new BusinessException(ResultCode.TEAM_NOT_FOUND);
        TeamVO result = toVO(team);
        result.setCanManageOwner(canActAsOwner(team, viewerId));
        return result;
    }

    /**
     * 更新团队名称/描述（KNOWN-009：以前建完就改不了，只能删了重建）
     */
    @Transactional
    public TeamVO updateTeam(Long teamId, UpdateRequest request, Long operatorId) {
        Team team = lockTeam(teamId);
        if (!isTeamAdmin(teamId, operatorId)) {
            throw new BusinessException(ResultCode.NOT_TEAM_ADMIN);
        }
        String newName = request.getName();
        if (newName != null && !newName.isBlank() && !newName.equals(team.getName())) {
            if (teamMapper.exists(new LambdaQueryWrapper<Team>().eq(Team::getName, newName))) {
                throw new BusinessException(ResultCode.TEAM_NAME_EXISTS);
            }
            team.setName(newName.trim());
        }
        // 传空字符串表示「清空描述」，传 null 表示「不改」
        if (request.getDescription() != null) {
            team.setDescription(request.getDescription());
        }
        teamMapper.updateById(team);
        return toVO(team);
    }

    public List<TeamVO> listByUser(Long userId) {
        List<Long> teamIds = teamMemberMapper.selectList(
                        new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getUserId, userId))
                .stream().map(TeamMember::getTeamId).collect(Collectors.toList());
        if (teamIds.isEmpty()) return List.of();
        return teamMapper.selectBatchIds(teamIds).stream().map(this::toVO).collect(Collectors.toList());
    }

    /**
     * 团队在线情况：真实 WebSocket 在线人数 + 成员总数。
     *
     * 计数口径见 PresenceService：按 userId 去重；存储可能是 Redis（跨实例共享）
     * 也可能是进程内（只算本实例）。**界面上必须把这层区别写出来**，
     * 否则多实例部署时"1 人在线"会被读成"其他人都下线了"（KNOWN-002）。
     */
    public TeamPresenceVO getPresence(Long teamId) {
        List<TeamMember> members = teamMemberMapper.selectList(
                new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getTeamId, teamId));
        List<Long> userIds = members.stream()
                .map(TeamMember::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        TeamPresenceVO vo = new TeamPresenceVO();
        vo.setTeamId(teamId);
        vo.setTotalMembers(userIds.size());
        vo.setOnlineUserIds(new ArrayList<>(presenceService.filterOnline(userIds)));
        vo.setOnlineCount(vo.getOnlineUserIds().size());
        boolean shared = presenceService.sharedAcrossInstances();
        vo.setPresenceStore(presenceService.storeName());
        vo.setPresenceShared(shared);
        vo.setPresenceNote(shared
                ? "在线状态由 Redis 共享，多实例部署下同样准确"
                : "在线状态只统计本实例，多实例部署时其他人的在线情况可能看不到");
        return vo;
    }

    @Transactional
    public void inviteMember(InviteRequest request, Long operatorId) {
        Team team = teamMapper.selectById(request.getTeamId());
        if (team == null) throw new BusinessException(ResultCode.TEAM_NOT_FOUND);
        // 检查操作者是否为管理员（系统admin 或 团队admin）
        if (!isTeamAdmin(request.getTeamId(), operatorId)) {
            throw new BusinessException(ResultCode.NOT_TEAM_ADMIN);
        }
        if (teamMemberMapper.exists(new LambdaQueryWrapper<TeamMember>()
                .eq(TeamMember::getTeamId, request.getTeamId()).eq(TeamMember::getUserId, request.getUserId()))) {
            throw new BusinessException(ResultCode.ALREADY_IN_TEAM);
        }

        String role = request.getRole() != null ? request.getRole() : "ROLE_MEMBER";

        TeamMember member = new TeamMember();
        member.setTeamId(request.getTeamId());
        member.setUserId(request.getUserId());
        member.setRole(role);
        teamMemberMapper.insert(member);
        // v2.22.30（BUG-214）：只插 team_members 是不够的 —— 首页仪表盘（DashboardService）
        // 用的是 project_members 算"我能看到哪些项目"，而 /projects/my 与看板走 team_members。
        // 两套口径不同步的结果：新成员打开首页看到"全部为 0、加入或创建团队开始第一个项目"，
        // 但项目列表和看板都进得去（实测：/projects/my 有 2 个项目，/dashboard 全 0）。
        // 建项目时 ProjectService 会把团队成员回填进 project_members，邀请这条路以前漏了。
        for (Project project : projectMapper.selectList(
                new LambdaQueryWrapper<Project>().eq(Project::getTeamId, request.getTeamId()))) {
            if (!projectMemberMapper.exists(new LambdaQueryWrapper<ProjectMember>()
                    .eq(ProjectMember::getProjectId, project.getId())
                    .eq(ProjectMember::getUserId, request.getUserId()))) {
                ProjectMember pm = new ProjectMember();
                pm.setProjectId(project.getId());
                pm.setUserId(request.getUserId());
                pm.setRole(role);
                projectMemberMapper.insert(pm);
            }
        }
        RequestScopedCache.invalidate(RequestScopedCache.Namespace.PERMISSION);
    }

    public List<MemberVO> listMembers(Long teamId) {
        List<TeamMember> members = teamMemberMapper.selectList(
                new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getTeamId, teamId));
        // 批量加载用户
        List<Long> userIds = members.stream().map(TeamMember::getUserId).collect(Collectors.toList());
        Map<Long, User> userMap = userIds.isEmpty() ? Collections.emptyMap() :
                userMapper.selectBatchIds(userIds).stream().collect(Collectors.toMap(User::getId, u -> u));
        return members.stream().map(m -> {
            User user = userMap.get(m.getUserId());
            MemberVO vo = new MemberVO();
            vo.setUserId(m.getUserId());
            vo.setUsername(user != null ? user.getUsername() : "");
            vo.setEmail(user != null ? user.getEmail() : "");
            vo.setAvatar(user != null ? user.getAvatar() : null);
            vo.setRole(m.getRole());
            vo.setJoinedAt(m.getJoinedAt());
            return vo;
        }).collect(Collectors.toList());
    }

    @Transactional
    public void removeMember(Long teamId, Long userId, Long operatorId) {
        Team team = lockTeam(teamId);
        if (!isTeamAdmin(teamId, operatorId)) {
            throw new BusinessException(ResultCode.NOT_TEAM_ADMIN);
        }
        if (userId.equals(team.getOwnerId())) {
            throw new BusinessException(ResultCode.CONFLICT, "请先转让群主，再移除原群主");
        }
        // 不能移除自己
        if (userId.equals(operatorId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不能移除自己，请使用退出团队功能");
        }
        teamMemberMapper.delete(new LambdaQueryWrapper<TeamMember>()
                .eq(TeamMember::getTeamId, teamId).eq(TeamMember::getUserId, userId));
        // v2.22.30（BUG-214）：反向也要同步。以前被移除的人仍留在 project_members 里，
        // 首页仪表盘继续把他的旧项目算进去，点进去却是 403 —— 界面在撒谎。
        for (Project project : projectMapper.selectList(
                new LambdaQueryWrapper<Project>().eq(Project::getTeamId, teamId))) {
            projectMemberMapper.delete(new LambdaQueryWrapper<ProjectMember>()
                    .eq(ProjectMember::getProjectId, project.getId())
                    .eq(ProjectMember::getUserId, userId));
        }
    }

    // 交接、成员退出与团队更新按同一行串行执行，避免用旧群主信息覆盖新结果。
    private Team lockTeam(Long teamId) {
        Team team = teamMapper.lockById(teamId);
        if (team == null) throw new BusinessException(ResultCode.TEAM_NOT_FOUND);
        return team;
    }

    /**
     * 能不能以"群主身份"对这个团队动手（v2.22.38）。
     *
     * <p>以前这里一律写 `team.getOwnerId().equals(operatorId)`，结果是：群主离职/被停用之后，
     * **系统管理员也修不了这个团队** —— 删不掉、转不出去、连管理员都设不了。
     * 而"删账号"这条新规则恰好要求"先转交团队"，两边的门一合，团队和账号就一起被钉死。
     * 系统管理员本来就是兜底角色（项目那边早就是"永远放行"），这里对齐。
     */
    private boolean canActAsOwner(Team team, Long operatorId) {
        if (operatorId == null) return false;
        if (accessControlService.isSystemAdmin(operatorId)) return true;
        return operatorId.equals(team.getOwnerId());
    }

    /**
     * 删除团队：团队所有者或系统管理员可操作，级联删除成员关系
     */
    @Transactional
    public void deleteTeam(Long teamId, Long operatorId) {
        Team team = lockTeam(teamId);
        if (!canActAsOwner(team, operatorId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有群主或系统管理员可以删除团队");
        }
        // 审计日志
        User operator = userMapper.selectById(operatorId);
        ActivityLog log = new ActivityLog();
        log.setUserId(operatorId);
        log.setUsername(operator != null ? operator.getUsername() : "未知");
        log.setTargetType("TEAM");
        log.setTargetId(teamId);
        log.setAction("DELETE");
        log.setDetail("删除团队: " + team.getName());
        activityLogService.save(log);
        // 先删除团队下的所有项目（连带看板列/任务/成员关系/报告/Sprint）。
        // 以前只删团队，项目会变成「没有团队的项目」：用户的项目列表按团队过滤，
        // 这些项目从此谁都看不到，也删不掉，成了孤儿数据（KNOWN-005）。
        List<Project> projects = projectMapper.selectList(
                new LambdaQueryWrapper<Project>().eq(Project::getTeamId, teamId));
        for (Project project : projects) {
            projectService.deleteProject(project.getId(), operatorId);
        }
        // 删除团队成员
        teamMemberMapper.delete(new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getTeamId, teamId));
        // 删除团队
        teamMapper.deleteById(teamId);
    }

    /**
     * 获取当前用户在团队中的角色
     */
    public String getUserRoleInTeam(Long teamId, Long userId) {
        TeamMember member = teamMemberMapper.selectOne(new LambdaQueryWrapper<TeamMember>()
                .eq(TeamMember::getTeamId, teamId)
                .eq(TeamMember::getUserId, userId));
        if (member == null) return null;
        return member.getRole();
    }

    /**
     * 检查用户是否为团队管理员（包括系统admin）
     *
     * <p>统一走 {@link AccessControlService}：旧字段 + RBAC 两套口径的收敛点在那边，
     * 这里不再自己拼 {@code ROLE_ADMIN} 判断。
     */
    public boolean isTeamAdmin(Long teamId, Long userId) {
        return accessControlService.isTeamAdmin(userId, teamId);
    }

    /**
     * 判断用户是否为团队成员（含管理员）
     */
    public boolean isTeamMember(Long teamId, Long userId) {
        return teamMemberMapper.selectOne(new LambdaQueryWrapper<TeamMember>()
                .eq(TeamMember::getTeamId, teamId)
                .eq(TeamMember::getUserId, userId)) != null;
    }

    private void notifyTeamOwnerChange(Team team, Long userId, String otherName) {
        boolean isNew = team.getOwnerId() != null && team.getOwnerId().equals(userId);
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType("TEAM_OWNER_TRANSFERRED");
        n.setTitle(isNew
                ? "你现在是团队「" + team.getName() + "」的群主"
                : "团队「" + team.getName() + "」的群主已经转交");
        n.setContent(isNew
                ? "群主身份已转交给你，你可以设置管理员、转交群主、删除团队。"
                : "群主已经转交给「" + otherName + "」，你仍然是团队成员。");
        n.setRelatedId(team.getId());
        n.setRelatedType("TEAM");
        n.setIsRead(0);
        notificationService.create(n);
    }

    public boolean isTeamOwner(Long teamId, Long userId) {
        Team team = teamMapper.selectById(teamId);
        return team != null && team.getOwnerId().equals(userId);
    }

    /**
     * 退出团队（非群主可用）
     */
    @Transactional
    public void leaveTeam(Long teamId, Long userId) {
        // 群主不能退出，只能转让或解散
        if (userId.equals(lockTeam(teamId).getOwnerId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "群主不能退出团队，请先转让群主或解散团队");
        }
        
        TeamMember member = teamMemberMapper.selectOne(new LambdaQueryWrapper<TeamMember>()
                .eq(TeamMember::getTeamId, teamId).eq(TeamMember::getUserId, userId));
        if (member == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "您不在该团队中");
        }
        
        teamMemberMapper.deleteById(member.getId());
    }

    /**
     * 转让群主（当前群主或系统管理员可用）
     */
    @Transactional
    public void transferOwner(Long teamId, Long operatorId, Long newOwnerId, Long expectedOwnerId) {
        Team team = lockTeam(teamId);
        Long previousId = team.getOwnerId();
        if (!canActAsOwner(team, operatorId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有群主或系统管理员可以转让群主身份");
        }
        if (newOwnerId == null) throw new BusinessException(ResultCode.BAD_REQUEST, "要转交给谁？");
        if (expectedOwnerId != null && !expectedOwnerId.equals(previousId)) {
            throw new BusinessException(ResultCode.CONFLICT, "群主已变更，请核对当前群主后重试");
        }
        if (newOwnerId.equals(previousId)) {
            throw new BusinessException(ResultCode.CONFLICT, "该成员已经是群主");
        }
        User next = userMapper.selectById(newOwnerId);
        if (next == null) throw new BusinessException(ResultCode.USER_NOT_FOUND, "接手的人不存在（可能已被删除）");
        if (next.getStatus() != null && !"ACTIVE".equals(next.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "「" + next.getUsername() + "」的账号已被停用，不能接手团队");
        }
        
        // 验证新群主是团队成员
        TeamMember newOwnerMember = teamMemberMapper.selectOne(new LambdaQueryWrapper<TeamMember>()
                .eq(TeamMember::getTeamId, teamId).eq(TeamMember::getUserId, newOwnerId));
        if (newOwnerMember == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "新群主必须是团队成员");
        }
        
        // 更新团队的ownerId
        team.setOwnerId(newOwnerId);
        teamMapper.updateById(team);
        
        // 留痕 + 让两边都知道（v2.22.38）：以前转交群主是"悄悄发生"的 ——
        // 当事人只会在某次请求里突然失去权限，没有任何一句话解释。
        User operator = userMapper.selectById(operatorId);
        ActivityLog log = new ActivityLog();
        log.setUserId(operatorId);
        log.setUsername(operator != null ? operator.getUsername() : "系统");
        log.setTargetType("TEAM");
        log.setTargetId(teamId);
        log.setAction("TRANSFER_OWNER");
        log.setDetail("原群主 ID " + previousId + "，转交给「" + next.getUsername() + "」");
        activityLogService.save(log);
        // 新群主设为管理员（如果还不是的话）
        if (!"ROLE_ADMIN".equals(newOwnerMember.getRole())) {
            newOwnerMember.setRole("ROLE_ADMIN");
            teamMemberMapper.updateById(newOwnerMember);
            RequestScopedCache.invalidate(RequestScopedCache.Namespace.PERMISSION);
        }
        notifyTeamOwnerChange(team, newOwnerId, next.getUsername());
        if (previousId != null) notifyTeamOwnerChange(team, previousId, next.getUsername());
        webSocketService.teamOwnerChanged(teamId);
    }

    /**
     * 设置成员角色（群主或系统管理员可用）
     */
    @Transactional
    public void setMemberRole(Long teamId, Long targetUserId, Long operatorId, String newRole) {
        Team team = lockTeam(teamId);
        if (!canActAsOwner(team, operatorId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有群主或系统管理员可以设置管理员");
        }
        
        if (targetUserId.equals(team.getOwnerId())) {
            throw new BusinessException(ResultCode.CONFLICT, "请先转让群主，再修改原群主的角色");
        }
        // 不能修改自己的角色
        if (targetUserId.equals(operatorId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不能修改自己的角色");
        }
        
        // 验证目标成员存在
        TeamMember member = teamMemberMapper.selectOne(new LambdaQueryWrapper<TeamMember>()
                .eq(TeamMember::getTeamId, teamId).eq(TeamMember::getUserId, targetUserId));
        if (member == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "该用户不是团队成员");
        }
        
        member.setRole(newRole);
        teamMemberMapper.updateById(member);
        RequestScopedCache.invalidate(RequestScopedCache.Namespace.PERMISSION);
    }

    private TeamVO toVO(Team team) {
        User owner = userMapper.selectById(team.getOwnerId());
        long count = teamMemberMapper.selectCount(
                new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getTeamId, team.getId()));
        TeamVO vo = new TeamVO();
        vo.setId(team.getId());
        vo.setName(team.getName());
        vo.setDescription(team.getDescription());
        vo.setOwnerId(team.getOwnerId());
        vo.setOwnerName(owner != null ? owner.getUsername() : "");
        vo.setMemberCount((int) count);
        vo.setCreatedAt(team.getCreatedAt());
        return vo;
    }
}
