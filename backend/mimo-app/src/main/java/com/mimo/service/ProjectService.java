package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.mimo.support.RowCaches;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.ProjectDTO.*;
import com.mimo.dto.ProjectDTO;
import com.mimo.entity.Notification;
import com.mimo.entity.*;
import com.mimo.mapper.*;
import com.mimo.entity.ActivityLog;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProjectService {

    /** 默认看板列配置: 列名|颜色，逗号分隔 */
    @Value("${board.default-columns:待办|#909399,进行中|#409EFF,已完成|#67C23A}")
    private String defaultColumnConfig;

    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper projectMemberMapper;
    private final TeamMemberMapper teamMemberMapper;
    private final BoardColumnMapper boardColumnMapper;
    private final UserMapper userMapper;
    private final TeamMapper teamMapper;
    private final ActivityLogMapper activityLogMapper;
    private final ActivityLogService activityLogService;
    private final IssueMapper issueMapper;
    private final ReportMapper reportMapper;
    private final SprintMapper sprintMapper;
    private final WorkflowService workflowService;
    private final NotificationService notificationService;
    /**
     * 团队范围的管理判定走 AccessControlService 而不是 TeamService：
     * TeamService 已经依赖 ProjectService，再反过来注入就成环了（Spring 启动直接拒绝）。
     * `teamService.isTeamAdmin` 本来就是转发给它的，口径不变。
     */
    private final AccessControlService accessControlService;

    @Transactional
    public ProjectVO create(CreateRequest request, Long ownerId) {
        // v2.22.30（BUG-212）：唯一性判断以前用 exists()，它带 `deleted = 0`；而
        // `projects.uk_project_key` 是索引层面的唯一，**不看 deleted 标记**。于是"删掉项目、
        // 再用同一个 Key 建一个"这条路：检查说没有，插入却撞唯一键 → DuplicateKeyException
        // 不属于 ConcurrencyFailureException，落到 handleOther → 用户拿到 500「服务器内部错误」。
        // 实测（本地）：建 RK3565 → 删掉 → 同 Key 再建 = http 500。
        // 修法用 ProjectMapper#selectAllKeysIncludingDeleted（这个方法是当初为同一个坑写的），
        // 顺便把"先小写检查、后大写入库"的顺序反过来 —— 否则大小写敏感的排序规则下仍会漏判。
        String key = request.getKey() == null ? null : request.getKey().trim().toUpperCase();
        if (key == null || key.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "项目Key不能为空");
        }
        if (projectMapper.selectAllKeysIncludingDeleted().stream().anyMatch(key::equals)) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "项目Key「" + key + "」已被占用（已删除的项目同样占着这个 Key）");
        }
        Project project = new Project();
        project.setName(request.getName());
        project.setKey(key);
        project.setDescription(request.getDescription());
        project.setTemplate(request.getTemplate());
        project.setTeamId(request.getTeamId());
        project.setOwnerId(ownerId);
        try {
            projectMapper.insert(project);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // 上面那次检查到 insert 之间有人抢先了（同一 Key 并发建）—— 还是给可读的 409，
            // 不要 500。唯一键冲突是"正常的并发结果"，不是服务器错误。
            throw new BusinessException(ResultCode.CONFLICT, "项目Key「" + key + "」刚刚被别的请求占用了");
        }
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行

        // 创建者加入项目(作为项目管理员)
        ProjectMember pm = new ProjectMember();
        pm.setProjectId(project.getId());
        pm.setUserId(ownerId);
        pm.setRole("ROLE_ADMIN");
        projectMemberMapper.insert(pm);

        // 自动将团队成员加入项目
        List<TeamMember> teamMembers = teamMemberMapper.selectList(
                new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getTeamId, request.getTeamId()));
        for (TeamMember tm : teamMembers) {
            if (!tm.getUserId().equals(ownerId)) {  // 避免重复插入
                if (!projectMemberMapper.exists(new LambdaQueryWrapper<ProjectMember>()
                        .eq(ProjectMember::getProjectId, project.getId())
                        .eq(ProjectMember::getUserId, tm.getUserId()))) {
                    ProjectMember tpm = new ProjectMember();
                    tpm.setProjectId(project.getId());
                    tpm.setUserId(tm.getUserId());
                    tpm.setRole(tm.getRole());  // 继承团队角色
                    projectMemberMapper.insert(tpm);
                }
            }
        }

        // 创建默认看板列
        createDefaultColumns(project.getId(), request.getTemplate());

        // 预先建出这个项目的编号序列行（v2.22.14，BUG-178）：不建的话"第一张卡"是并发取号，
        // 一群请求会挤在同一个还不存在的唯一键上互等成死锁；建了之后取号只是同一行串行 UPDATE。
        issueMapper.initIssueSeq(project.getId(), project.getKey() + "-");

        // 按看板列自动生成默认工作流（STORY/TASK/BUG），无需用户手工配置
        workflowService.ensureDefaultWorkflows(project.getId(), ownerId);

        return toVO(project);
    }

    private void createDefaultColumns(Long projectId, String template) {
        String[][] defaultCols = java.util.Arrays.stream(defaultColumnConfig.split(","))
                .map(s -> s.split("\\|"))
                .filter(arr -> arr.length == 2)
                .toArray(String[][]::new);
        for (int i = 0; i < defaultCols.length; i++) {
            BoardColumn col = new BoardColumn();
            col.setProjectId(projectId);
            col.setName(defaultCols[i][0]);
            col.setColor(defaultCols[i][1]);
            col.setSortOrder(i);
            // v2.22.40（BUG-235）：这里**从来不写 is_terminal**，于是模板建出来的每一列
            // 在库里都是 NULL。看板读的时候有 `BoardColumnRules` 按列名兜底，界面看着正常；
            // 但任何"直接按字段判定"的地方（统计、交接、收场）就会得到相反结论 ——
            // 实测：模板项目里「已完成」那一列的卡，被交接逻辑当成"还没做完的活"转给了别人。
            // 兜底是给老数据用的，新数据必须在写入时就把话说清楚。
            col.setIsTerminal(com.mimo.util.BoardColumnRules.isTerminalName(defaultCols[i][0]) ? 1 : 0);
            boardColumnMapper.insert(col);
        }
    }

    public ProjectVO getById(Long projectId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        return toVO(project);
    }

    /**
     * 更新项目名称/描述（KNOWN-009：以前只能建和删，改名必须删库重建，历史任务全丢）
     *
     * <p>刻意不支持改 Key：任务编号 {@code issue_key} 的前缀就是项目 Key，
     * 改了会让所有历史任务编号失效。
     */
    @Transactional
    public ProjectVO update(Long projectId, UpdateRequest request, Long operatorId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);

        String oldName = project.getName();
        project.setName(request.getName());
        project.setDescription(request.getDescription());
        projectMapper.updateById(project);
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行

        User operator = userMapper.selectById(operatorId);
        ActivityLog log = new ActivityLog();
        log.setUserId(operatorId);
        log.setUsername(operator != null ? operator.getUsername() : "未知");
        log.setProjectId(projectId);
        log.setTargetType("PROJECT");
        log.setTargetId(projectId);
        log.setAction("UPDATE");
        log.setDetail("更新项目: " + oldName + " -> " + project.getName());
        activityLogService.save(log);

        return toVO(project);
    }

    public List<ProjectVO> listByTeam(Long teamId) {
        return toVOs(projectMapper.selectList(
                new LambdaQueryWrapper<Project>().eq(Project::getTeamId, teamId)));
    }

    /**
     * 获取用户可见的项目列表。
     *
     * <p><b>v2.22.37 改口径</b>：以前是"我所在团队的全部项目"，而"能不能进这个项目"从这一版起
     * 由 `project_members` 决定 —— 两者必须一致，否则被移出项目的人在项目列表里**还看得见它**，
     * 点进去却 403（界面在撒谎）。所以先按团队取候选，再逐条用
     * {@code 系统管理员 / 项目负责人 / 团队管理员 / 项目成员} 过滤。
     *
     * @see com.mimo.service.ProjectAccessService#requireProject
     */
    public List<ProjectVO> listByUser(Long userId) {
        // 1. 候选：我所在团队的项目（一次查完，别按项目逐个查）
        List<Long> teamIds = teamMemberMapper.selectList(
                new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getUserId, userId))
                .stream().map(TeamMember::getTeamId).collect(Collectors.toList());

        if (teamIds.isEmpty()) return List.of();

        List<Project> candidates = projectMapper.selectList(
                new LambdaQueryWrapper<Project>().in(Project::getTeamId, teamIds));
        if (candidates.isEmpty()) return List.of();

        // 2. 过滤：我在哪些项目里（一次查询拿到全部 project_members，不逐个项目查）
        boolean systemAdmin = accessControlService.isSystemAdmin(userId);
        Set<Long> memberOf = projectMemberMapper.selectList(
                        new LambdaQueryWrapper<ProjectMember>().eq(ProjectMember::getUserId, userId))
                .stream().map(ProjectMember::getProjectId).collect(Collectors.toSet());

        // 3. 团队管理员要能看见本团队全部项目（他要管），逐个团队判定由请求级缓存兜住
        List<Project> visible = candidates.stream()
                .filter(p -> systemAdmin
                        || userId.equals(p.getOwnerId())
                        || memberOf.contains(p.getId())
                        || accessControlService.isTeamAdmin(userId, p.getTeamId()))
                .collect(Collectors.toList());

        return toVOs(visible);
    }

    /**
     * 转交项目负责人（v2.22.38）。
     *
     * <p>为什么这一轮必须补它：删除账号时"他还是项目负责人"是**拒绝删除**的理由之一，
     * 而系统里原本**没有**转交项目的接口 —— 那就等于把一个账号永久钉死在"删不掉"状态。
     * 一条规则如果要拒绝，就必须同时给出出路，否则就是刁难。
     *
     * <p>三个约束：
     * <ol>
     *   <li>只有能管这个项目的人（系统管理员 / 现任负责人 / 团队管理员）能转；
     *       团队管理员要能兜住"负责人已经离职"这种局面。</li>
     *   <li>接手的人**必须已经在这个项目里**（v2.22.37 起"能不能进项目"看的是项目成员表，
     *       转给一个不在表里的人，会得到一个连项目都打不开的负责人）。</li>
     *   <li>新负责人一律成为项目管理员（`ROLE_ADMIN`），旧负责人降为普通成员 ——
     *       负责人不能"被删掉"，但可以主动交出去。</li>
     * </ol>
     */
    @Transactional
    public ProjectVO transferOwner(Long projectId, Long newOwnerId, Long operatorId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        if (newOwnerId == null) throw new BusinessException(ResultCode.BAD_REQUEST, "要转交给谁？请选择接手人");
        if (!accessControlService.isSystemAdmin(operatorId)
                && !operatorId.equals(project.getOwnerId())
                && !accessControlService.isTeamAdmin(operatorId, project.getTeamId())) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "只有系统管理员、现任项目负责人或团队管理员能转交项目");
        }
        if (newOwnerId.equals(project.getOwnerId())) {
            throw new BusinessException(ResultCode.CONFLICT, "他已经是这个项目的负责人了");
        }
        User next = userMapper.selectById(newOwnerId);
        if (next == null) throw new BusinessException(ResultCode.USER_NOT_FOUND, "接手的人不存在（可能已被删除）");
        if (next.getStatus() != null && !"ACTIVE".equals(next.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "「" + next.getUsername() + "」的账号已被停用，不能接手项目");
        }
        boolean member = projectMemberMapper.exists(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId).eq(ProjectMember::getUserId, newOwnerId));
        if (!member) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "「" + next.getUsername() + "」还不是这个项目的成员，先把人加进项目再转交");
        }

        Long oldOwnerId = project.getOwnerId();
        project.setOwnerId(newOwnerId);
        projectMapper.updateById(project);

        // 新负责人 → 项目管理员；旧负责人 → 普通成员（人还在项目里，只是不再负责）
        projectMemberMapper.update(null, new LambdaUpdateWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId)
                .eq(ProjectMember::getUserId, newOwnerId)
                .set(ProjectMember::getRole, "ROLE_ADMIN"));
        if (oldOwnerId != null) {
            projectMemberMapper.update(null, new LambdaUpdateWrapper<ProjectMember>()
                    .eq(ProjectMember::getProjectId, projectId)
                    .eq(ProjectMember::getUserId, oldOwnerId)
                    .set(ProjectMember::getRole, "ROLE_MEMBER"));
        }
        RowCaches.invalidateAll();

        User operator = userMapper.selectById(operatorId);
        ActivityLog log = new ActivityLog();
        log.setUserId(operatorId);
        log.setUsername(operator == null ? "系统" : operator.getUsername());
        log.setProjectId(projectId);
        log.setTargetType("PROJECT");
        log.setTargetId(projectId);
        log.setAction("TRANSFER_OWNER");
        log.setDetail("把项目负责人转交给「" + next.getUsername() + "」");
        activityLogService.save(log);

        notifyMember(newOwnerId, project, "PROJECT_OWNER_TRANSFERRED",
                "你现在是项目「" + project.getName() + "」的负责人",
                "项目负责人已经转交给你，你可以管理这个项目的成员和设置。");
        if (oldOwnerId != null && !oldOwnerId.equals(newOwnerId)) {
            notifyMember(oldOwnerId, project, "PROJECT_OWNER_TRANSFERRED",
                    "项目「" + project.getName() + "」的负责人已经转交",
                    "你不再是这个项目的负责人，但仍然留在项目里。");
        }

        return toVO(project);
    }

    @Transactional
    public void addMember(Long projectId, Long userId) {
        addMember(projectId, userId, null, null);
    }

    /**
     * 加一个项目成员（v2.22.35）：带角色、留审计、给当事人发通知。
     *
     * <p>以前这里只有"插一行"：加完对方完全不知道（没有通知），操作日志里也没有痕迹，
     * 事后想查"谁把他加进来的"只能靠猜。现在三件事一起做。
     *
     * @param role     ROLE_ADMIN / ROLE_MEMBER，空则按成员
     * @param operator 操作人（可空，系统内部调用时没有）
     */
    @Transactional
    public MemberVO addMember(Long projectId, Long userId, String role, Long operatorId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        if (userId == null) throw new BusinessException(ResultCode.BAD_REQUEST, "成员ID不能为空");
        User target = userMapper.selectById(userId);
        if (target == null) throw new BusinessException(ResultCode.NOT_FOUND, "这个用户不存在");

        boolean exists = projectMemberMapper.exists(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId).eq(ProjectMember::getUserId, userId));
        if (exists) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "「" + target.getUsername() + "」已经在这个项目里了");
        }

        String finalRole = normalizeRole(role);
        ProjectMember pm = new ProjectMember();
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(finalRole);
        projectMemberMapper.insert(pm);

        writeMemberActivity(project, operatorId, "ADD",
                "把「" + target.getUsername() + "」加入了项目" + (finalRole.equals("ROLE_ADMIN") ? "（项目管理员）" : ""));
        notifyMember(userId, project, "PROJECT_MEMBER_ADDED",
                "你被加进了项目「" + project.getName() + "」",
                finalRole.equals("ROLE_ADMIN")
                        ? "你现在是这个项目的项目管理员，可以管理成员和项目信息。"
                        : "你现在可以在这个项目里领取和处理工作项。");

        return toMemberVO(project, pm, target);
    }

    /** 项目成员列表（v2.22.35）：带"手上还有几个没做完"，移除前必须先看见这个数。 */
    public List<MemberVO> listMembers(Long projectId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);

        List<ProjectMember> members = projectMemberMapper.selectList(
                new LambdaQueryWrapper<ProjectMember>().eq(ProjectMember::getProjectId, projectId));
        if (members.isEmpty()) return List.of();

        List<Long> userIds = members.stream().map(ProjectMember::getUserId).collect(Collectors.toList());
        Map<Long, User> users = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        // 未完成工作项数量：一次 group by 拿全，别每人查一遍
        Map<Long, Long> openCounts = new HashMap<>();
        List<Map<String, Object>> rows = issueMapper.countOpenByAssignees(projectId);
        for (Map<String, Object> row : rows) {
            Object uid = row.get("user_id") != null ? row.get("user_id") : row.get("userId");
            Object cnt = row.get("cnt") != null ? row.get("cnt") : row.get("count");
            if (uid instanceof Number && cnt instanceof Number) {
                openCounts.put(((Number) uid).longValue(), ((Number) cnt).longValue());
            }
        }

        List<MemberVO> result = new ArrayList<>();
        for (ProjectMember pm : members) {
            User u = users.get(pm.getUserId());
            if (u == null) continue; // 账号已删
            MemberVO vo = toMemberVO(project, pm, u);
            vo.setOpenIssueCount(openCounts.getOrDefault(pm.getUserId(), 0L));
            result.add(vo);
        }
        // 负责人永远排第一，其余按加入时间
        result.sort((a, b) -> {
            if (a.isOwner() != b.isOwner()) return a.isOwner() ? -1 : 1;
            if (a.getJoinedAt() == null || b.getJoinedAt() == null) return 0;
            return a.getJoinedAt().compareTo(b.getJoinedAt());
        });
        return result;
    }

    /**
     * 把某人从项目里移除（v2.22.35）。
     *
     * <p>规则（每条都有明确文案，不让用户猜）：
     * <ul>
     *   <li>项目负责人不能移除 —— 请先转交项目；</li>
     *   <li>他手上还有未完成的工作项时**默认拒绝**，并告诉你有几个；</li>
     *   <li>确认 `force` 才继续：那些工作项会变成「未指派」，操作日志里记清楚改派了几条；</li>
     *   <li>移除后给他发一条通知，说明他不在这个项目里了。</li>
     * </ul>
     *
     * <p>注意口径：移除的是**项目协作名单**。他如果还是团队成员，仍然能看这个项目 ——
     * 这条差别写在界面文案里，不做成"悄悄锁门"。
     */
    @Transactional
    public RemoveResult removeMember(Long projectId, Long userId, boolean force, Long operatorId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);

        ProjectMember pm = projectMemberMapper.selectOne(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId)
                .eq(ProjectMember::getUserId, userId)
                .last("LIMIT 1"));
        if (pm == null) throw new BusinessException(ResultCode.NOT_FOUND, "这个成员不在当前项目里");

        User target = userMapper.selectById(userId);
        String name = target == null ? "该成员" : target.getUsername();

        if (Objects.equals(project.getOwnerId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "「" + name + "」是这个项目的负责人，不能直接移除。请先把项目转交给别人（项目信息 → 负责人）。");
        }

        long open = countOpenIssues(projectId, userId);
        if (open > 0 && !force) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "「" + name + "」手上还有 " + open + " 个未完成的工作项。请先改派给别人，"
                            + "或确认强制移除（这些工作项会变成「未指派」）。");
        }

        int unassigned = 0;
        if (open > 0) {
            unassigned = issueMapper.clearAssigneeOfOpenIssues(projectId, userId);
        }

        projectMemberMapper.deleteById(pm.getId());
        writeMemberActivity(project, operatorId, "REMOVE",
                "把「" + name + "」移出了项目（未完成工作项 " + open + " 个，已改派为未指派 " + unassigned + " 个）");
        notifyMember(userId, project, "PROJECT_MEMBER_REMOVED",
                "你被移出了项目「" + project.getName() + "」",
                unassigned > 0
                        ? "你在项目里的 " + unassigned + " 个未完成工作项已改派为「未指派」。"
                        : "你在项目里已经没有未完成的工作项。");

        return new RemoveResult(open, unassigned);
    }

    /** 改项目成员的角色（v2.22.35）。负责人不能被降级 —— 那等于绕过"转交项目"这条路。 */
    @Transactional
    public MemberVO updateMemberRole(Long projectId, Long userId, String role, Long operatorId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);

        ProjectMember pm = projectMemberMapper.selectOne(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId)
                .eq(ProjectMember::getUserId, userId)
                .last("LIMIT 1"));
        if (pm == null) throw new BusinessException(ResultCode.NOT_FOUND, "这个成员不在当前项目里");

        User target = userMapper.selectById(userId);
        String name = target == null ? "该成员" : target.getUsername();
        String finalRole = normalizeRole(role);

        if (Objects.equals(project.getOwnerId(), userId) && finalRole.equals("ROLE_MEMBER")) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "「" + name + "」是这个项目的负责人，不能降级为成员。要换负责人请走「转交项目」。");
        }
        if (finalRole.equals(pm.getRole())) {
            return toMemberVO(project, pm, target); // 没变化，不搞一堆无意义的通知
        }

        pm.setRole(finalRole);
        projectMemberMapper.updateById(pm);
        boolean admin = finalRole.equals("ROLE_ADMIN");
        writeMemberActivity(project, operatorId, admin ? "SET_ADMIN" : "UNSET_ADMIN",
                "把「" + name + "」设为" + (admin ? "项目管理员" : "普通成员"));
        notifyMember(userId, project, "PROJECT_MEMBER_ROLE",
                "你在项目「" + project.getName() + "」里的角色变了",
                admin ? "你现在是项目管理员，可以管理成员和项目信息。" : "你现在是普通成员。");
        return toMemberVO(project, pm, target);
    }

    private String normalizeRole(String role) {
        if (role == null || role.isBlank()) return "ROLE_MEMBER";
        String r = role.trim().toUpperCase();
        if (r.equals("ADMIN") || r.equals("ROLE_ADMIN")) return "ROLE_ADMIN";
        if (r.equals("MEMBER") || r.equals("ROLE_MEMBER")) return "ROLE_MEMBER";
        throw new BusinessException(ResultCode.BAD_REQUEST, "角色只能是管理员（ADMIN）或成员（MEMBER）");
    }

    private MemberVO toMemberVO(Project project, ProjectMember pm, User user) {
        MemberVO vo = new MemberVO();
        vo.setUserId(pm.getUserId());
        vo.setUsername(user == null ? "已删除的用户" : user.getUsername());
        vo.setRole(pm.getRole());
        vo.setJoinedAt(pm.getJoinedAt());
        vo.setOwner(Objects.equals(project.getOwnerId(), pm.getUserId()));
        vo.setTeamAdmin(teamServiceIsTeamAdmin(project, pm.getUserId()));
        return vo;
    }

    private boolean teamServiceIsTeamAdmin(Project project, Long userId) {
        if (project.getTeamId() == null || userId == null) return false;
        TeamMember tm = teamMemberMapper.selectOne(new LambdaQueryWrapper<TeamMember>()
                .eq(TeamMember::getTeamId, project.getTeamId())
                .eq(TeamMember::getUserId, userId)
                .last("LIMIT 1"));
        return tm != null && "ROLE_ADMIN".equals(tm.getRole());
    }

    private long countOpenIssues(Long projectId, Long userId) {
        Long n = issueMapper.countOpenByAssignee(projectId, userId);
        return n == null ? 0L : n;
    }

    private void writeMemberActivity(Project project, Long operatorId, String action, String detail) {
        User operator = operatorId == null ? null : userMapper.selectById(operatorId);
        ActivityLog log = new ActivityLog();
        log.setUserId(operatorId);
        log.setUsername(operator == null ? "系统" : operator.getUsername());
        log.setProjectId(project.getId());
        log.setTargetType("PROJECT_MEMBER");
        log.setTargetId(project.getId());
        log.setAction(action);
        log.setDetail(detail);
        activityLogService.save(log);
    }

    private void notifyMember(Long userId, Project project, String type, String title, String content) {
        if (userId == null) return;
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setRelatedId(project.getId());
        n.setRelatedType("PROJECT");
        n.setIsRead(0);
        notificationService.create(n);
    }

    /** 移除成员的结果：让调用方/界面能说清"改派了几条" */
    @lombok.Data
    @lombok.AllArgsConstructor
    public static class RemoveResult {
        private long openIssueCount;
        private int unassignedCount;
    }

    /**
     * 删除项目：级联删除看板列、任务、成员关系、报告等
     */
    @Transactional
    public void deleteProject(Long projectId, Long operatorId) {
        Project project = projectMapper.selectById(projectId);
        if (project == null) throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        // 审计日志
        User operator = userMapper.selectById(operatorId);
        ActivityLog log = new ActivityLog();
        log.setUserId(operatorId);
        log.setUsername(operator != null ? operator.getUsername() : "未知");
        log.setProjectId(projectId);
        log.setTargetType("PROJECT");
        log.setTargetId(projectId);
        log.setAction("DELETE");
        log.setDetail("删除项目: " + project.getName() + " (" + project.getKey() + ")（可在回收站恢复）");
        activityLogService.save(log);

        // v2.22.41 重做：以前这里是"软删项目 + **硬删**看板列/成员/报告/迭代 + 软删工作项"。
        // 实测删完一个项目之后数库：board_columns = 0、sprints = 0、project_members = 0 ——
        // 也就是说"恢复"这件事在数据层面**已经不成立**了，补个接口也只能恢复出一个空壳。
        // 现在改成成套软删：只打墓碑，一行子表都不砍；给名下工作项和迭代盖**同一个时间戳
        // + 同一个操作人**，回收站恢复时按这两个值精确还原"那次删除一起带走的"。
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        issueMapper.update(null, new UpdateWrapper<Issue>()
                .eq("project_id", projectId)
                .eq("deleted", 0)
                .set("deleted", 1)
                .set("deleted_at", now)
                .set("deleted_by", operatorId));
        sprintMapper.update(null, new UpdateWrapper<Sprint>()
                .eq("project_id", projectId)
                .eq("deleted", 0)
                .set("deleted", 1)
                .set("deleted_at", now)
                .set("deleted_by", operatorId));
        projectMapper.update(null, new UpdateWrapper<Project>()
                .eq("id", projectId)
                .set("deleted", 1)
                .set("deleted_at", now)
                .set("deleted_by", operatorId));
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
    }

    private ProjectVO toVO(Project project) {
        return toVOs(List.of(project)).get(0);
    }

    /**
     * 一次把列表里的「负责人名字」和「团队名字」批量取回来再拼 VO。
     *
     * <p>v2.22.10 之前是 `stream().map(this::toVO)`，而 `toVO` 每个项目各查一次用户、一次团队：
     * 7 个项目 = 14 条 `SELECT ... WHERE id=?`，量出来的 `/projects/my` 是 17 次查询 / 请求、
     * 我的工作台 33 次。列表越长越糟，而这两个字段本来就该两条 `IN` 查完。</p>
     */
    private List<ProjectVO> toVOs(List<Project> projects) {
        if (projects.isEmpty()) return List.of();

        Set<Long> ownerIds = projects.stream()
                .map(Project::getOwnerId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> teamIds = projects.stream()
                .map(Project::getTeamId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, User> owners = ownerIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(ownerIds).stream()
                        .collect(Collectors.toMap(User::getId, user -> user));
        Map<Long, Team> teams = teamIds.isEmpty() ? Map.of()
                : teamMapper.selectBatchIds(teamIds).stream()
                        .collect(Collectors.toMap(Team::getId, team -> team));

        List<ProjectVO> result = new ArrayList<>(projects.size());
        for (Project project : projects) {
            User owner = project.getOwnerId() == null ? null : owners.get(project.getOwnerId());
            Team team = project.getTeamId() == null ? null : teams.get(project.getTeamId());
            ProjectVO vo = new ProjectVO();
            vo.setId(project.getId());
            vo.setName(project.getName());
            vo.setKey(project.getKey());
            vo.setDescription(project.getDescription());
            vo.setTemplate(project.getTemplate());
            vo.setTeamId(project.getTeamId());
            vo.setTeamName(team != null ? team.getName() : "");
            vo.setOwnerId(project.getOwnerId());
            vo.setOwnerName(owner != null ? owner.getUsername() : "");
            vo.setCreatedAt(project.getCreatedAt());
            result.add(vo);
        }
        return result;
    }
}
