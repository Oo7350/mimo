package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mimo.support.RowCaches;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.ProjectDTO.*;
import com.mimo.entity.*;
import com.mimo.mapper.*;
import com.mimo.entity.ActivityLog;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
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
     * 获取用户可见的项目列表(所在团队的所有项目)
     */
    public List<ProjectVO> listByUser(Long userId) {
        // 1. 查询用户所在的所有团队
        List<Long> teamIds = teamMemberMapper.selectList(
                new LambdaQueryWrapper<TeamMember>().eq(TeamMember::getUserId, userId))
                .stream().map(TeamMember::getTeamId).collect(Collectors.toList());

        if (teamIds.isEmpty()) return List.of();

        // 2. 查询这些团队下的所有项目（负责人/团队名走一次批量，别每个项目查两遍）
        return toVOs(projectMapper.selectList(
                new LambdaQueryWrapper<Project>()
                        .in(Project::getTeamId, teamIds)));
    }

    @Transactional
    public void addMember(Long projectId, Long userId) {
        if (!projectMemberMapper.exists(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, projectId).eq(ProjectMember::getUserId, userId))) {
            ProjectMember pm = new ProjectMember();
            pm.setProjectId(projectId);
            pm.setUserId(userId);
            pm.setRole("ROLE_MEMBER");
            projectMemberMapper.insert(pm);
        }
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
        log.setDetail("删除项目: " + project.getName() + " (" + project.getKey() + ")");
        activityLogService.save(log);
        // 级联删除关联数据
        boardColumnMapper.delete(new LambdaQueryWrapper<BoardColumn>().eq(BoardColumn::getProjectId, projectId));
        issueMapper.delete(new LambdaQueryWrapper<Issue>().eq(Issue::getProjectId, projectId));
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
        projectMemberMapper.delete(new LambdaQueryWrapper<ProjectMember>().eq(ProjectMember::getProjectId, projectId));
        reportMapper.delete(new LambdaQueryWrapper<Report>().eq(Report::getProjectId, projectId));
        sprintMapper.delete(new LambdaQueryWrapper<Sprint>().eq(Sprint::getProjectId, projectId));
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
        // 删除项目
        projectMapper.deleteById(projectId);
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
