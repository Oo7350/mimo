package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mimo.support.RowCaches;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.SprintDTO.*;
import com.mimo.entity.*;
import com.mimo.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class SprintService {

    @Value("${sprint.default-days:14}")
    private int sprintDefaultDays;

    @Value("${sprint.quick-create-tasks:5}")
    private int quickCreateTasks;

    private final SprintMapper sprintMapper;
    private final IssueMapper issueMapper;
    private final BurndownSnapshotMapper snapshotMapper;
    private final ProjectMapper projectMapper;
    private final BoardColumnMapper boardColumnMapper;
    private final UserMapper userMapper;
    private final DeliveryDailySnapshotMapper deliveryDailySnapshotMapper;
    private final ActivityLogService activityLogService;

    public SprintVO create(CreateRequest request) {
        Sprint sprint = new Sprint();
        sprint.setProjectId(request.getProjectId());
        sprint.setName(request.getName());
        sprint.setGoal(request.getGoal());
        sprint.setStartDate(request.getStartDate());
        sprint.setEndDate(request.getEndDate());
        sprint.setIsActive(0);
        sprint.setStatus("PLANNING");
        sprintMapper.insert(sprint);
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
        return toVO(sprint);
    }

    public List<SprintVO> listByProject(Long projectId) {
        return sprintMapper.selectList(
                new LambdaQueryWrapper<Sprint>().eq(Sprint::getProjectId, projectId)
                        .orderByDesc(Sprint::getCreatedAt))
                .stream().map(this::toVO).collect(Collectors.toList());
    }

    public SprintVO getById(Long sprintId) {
        Sprint sprint = sprintMapper.selectById(sprintId);
        if (sprint == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);
        return toVO(sprint);
    }

    /**
     * 更新 Sprint 名称/目标/起止日期（KNOWN-009：以前建完只能启停，名字和日期都改不了）
     */
    @Transactional
    public SprintVO updateSprint(Long sprintId, UpdateRequest request) {
        Sprint sprint = sprintMapper.lockById(sprintId);
        if (sprint == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);
        if ("COMPLETED".equals(sprint.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "已结束的 Sprint 不能修改");
        }
        if (request.getStartDate().isAfter(request.getEndDate())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "开始日期不能晚于结束日期");
        }
        sprint.setName(request.getName());
        sprint.setGoal(request.getGoal());
        sprint.setStartDate(request.getStartDate());
        sprint.setEndDate(request.getEndDate());
        sprintMapper.updateById(sprint);
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
        return toVO(sprint);
    }

    // 以项目行为互斥点，即使还没有任何迭代，也能串行化普通启动和快捷启动。
    // 使用锁定读，等待其他事务提交后重新检查两种历史状态标记。
    private void requireFreeProject(Long projectId) {
        if (projectMapper.lockForSprintStart(projectId) == null) {
            throw new BusinessException(ResultCode.PROJECT_NOT_FOUND);
        }
        Sprint current = sprintMapper.lockCurrent(projectId);
        if (current != null) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "「" + current.getName() + "」正在进行，请先完成该迭代");
        }
    }

    @Transactional
    public void startSprint(Long sprintId) {
        Sprint candidate = sprintMapper.selectById(sprintId);
        if (candidate == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);
        requireFreeProject(candidate.getProjectId());
        Sprint sprint = sprintMapper.lockById(sprintId);
        if (sprint == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);
        if (!"PLANNING".equals(sprint.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT, "只有规划中的迭代可以启动");
        }
        sprint.setIsActive(1);
        sprint.setStatus("ACTIVE");
        sprintMapper.updateById(sprint);
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
        // 生成首日快照
        generateSnapshot(sprintId);
    }

    /**
     * 完成迭代（v2.22.40 重做，BUG-234）。
     *
     * <p>以前它只翻两行状态位：`is_active=0`、`status=COMPLETED`，**什么都不回报**。
     * 后果不是"少了个提示"，是那些没做完的卡**永远指着一个已结束的迭代** ——
     * 实测：完成之后两张卡的 `sprint_id` 还是那个 COMPLETED 的迭代 id，
     * 它们既不在 Backlog 也不在下一个迭代，迭代页的"未完成 N 个"、燃尽图、交付分析
     * 继续把它们算在一个已经收场的迭代上。更糟的是 `deleteSprint` 的提示语写着
     * 「完成会把未完成的卡退回 Backlog」—— **那是句假话**（完成从来不做这件事）。
     *
     * <p>现在这一步是**有回执的收场**：说清还有几个没做完、按 {@code moveTo} 决定去哪、
     * 回报真实条数、拍一张交付快照、写一条审计。四个去向：
     * 退回 Backlog / 移到下一个迭代 / 移到指定迭代 / **明确选择留在本迭代**。
     *
     * <p>两条刻意的"不做"：
     * <ol>
     *   <li>**不搬看板列**。老的 `completeSprintWithMigration` 在没给目标迭代时会把卡
     *       搬回第一列并把 status 改成 TODO —— 那是替用户改了不该改的东西；
     *       卡在哪个列是看板自己的事（v2.22.16/17 已经把列变成唯一事实）。</li>
     *   <li>**不默认留在本迭代**。默认是退回 Backlog；"留着"必须显式选（KEEP），
     *       而且结果里会回报 kept 条数 —— 静默保留等于把问题藏起来。</li>
     * </ol>
     */
    @Transactional
    public com.mimo.dto.SprintDTO.CompleteResult complete(Long sprintId,
                                                         com.mimo.dto.SprintDTO.CompleteRequest request,
                                                         Long operatorId) {
        Sprint sprint = sprintMapper.lockById(sprintId);
        if (sprint == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);
        String name = sprint.getName() == null ? ("迭代 #" + sprintId) : sprint.getName();

        // 幂等性：已经收过场的迭代再"完成"一次，静默成功是最容易骗人的那种成功
        if ("COMPLETED".equals(sprint.getStatus())) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "「" + name + "」已经完成过了，不用再收一次场");
        }

        List<Long> openIds = issueMapper.openIssueIdsOfSprint(sprintId);
        int doneCount = issueMapper.countDoneIssuesOfSprint(sprintId);

        String moveTo = request == null || request.getMoveTo() == null
                ? "BACKLOG" : request.getMoveTo().trim().toUpperCase();
        if (!List.of("BACKLOG", "NEXT", "TARGET", "KEEP").contains(moveTo)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "「" + request.getMoveTo() + "」不是合法的去向。可选：BACKLOG（退回 Backlog）/"
                            + "NEXT（移到下一个迭代）/ TARGET（移到指定迭代）/ KEEP（留在本迭代）");
        }

        Long targetSprintId = null;
        String targetSprintName = null;
        if (!openIds.isEmpty() && !"KEEP".equals(moveTo)) {
            if ("NEXT".equals(moveTo)) {
                Sprint next = sprintMapper.selectOne(new LambdaQueryWrapper<Sprint>()
                        .eq(Sprint::getProjectId, sprint.getProjectId())
                        .ne(Sprint::getId, sprintId)
                        .ne(Sprint::getStatus, "COMPLETED")
                        .ge(Sprint::getStartDate, sprint.getEndDate())
                        .orderByAsc(Sprint::getStartDate)
                        .last("LIMIT 1"));
                if (next == null) {
                    throw new BusinessException(ResultCode.CONFLICT,
                            "「" + name + "」之后还没有别的迭代可以接这 " + openIds.size()
                                    + " 个工作项。先建一个迭代，或者选择「退回 Backlog」/「留在本迭代」。");
                }
                targetSprintId = next.getId();
                targetSprintName = next.getName();
            } else if ("TARGET".equals(moveTo)) {
                if (request.getTargetSprintId() == null) {
                    throw new BusinessException(ResultCode.BAD_REQUEST, "选了「移到指定迭代」，但没说是哪一个");
                }
                Sprint target = sprintMapper.selectById(request.getTargetSprintId());
                if (target == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);
                if (Objects.equals(target.getId(), sprintId)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST, "目标迭代就是这个迭代自己");
                }
                if (!Objects.equals(target.getProjectId(), sprint.getProjectId())) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                            "「" + target.getName() + "」不是这个项目里的迭代，工作项不能跨项目搬");
                }
                if ("COMPLETED".equals(target.getStatus())) {
                    throw new BusinessException(ResultCode.CONFLICT,
                            "「" + target.getName() + "」已经完成了，不能再往里塞工作项");
                }
                targetSprintId = target.getId();
                targetSprintName = target.getName();
            }
        }

        int moved = 0;
        int kept = 0;
        if (!openIds.isEmpty()) {
            if ("KEEP".equals(moveTo)) {
                kept = openIds.size();
            } else {
                // 一条语句改完，且**只动 sprint_id**（不碰列、不碰 status）。
                // 用字符串列名而不是 LambdaUpdateWrapper：Lambda 的 .set() / .in() 会**立刻**去查
                // 实体元数据，在纯单元测试（没有 MyBatis-Plus 运行时）里会抛
                // "can not find lambda cache for this entity"，于是这个类就只能全量跑才绿
                // —— 一个"必须和别人一起跑才绿"的用例本身就是坏尺子（v2.22.39 记过同样的坑）。
                moved = issueMapper.update(null,
                        new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<Issue>()
                                .in("id", openIds)
                                .set("sprint_id", targetSprintId));
            }
        }

        sprint.setIsActive(0);
        sprint.setStatus("COMPLETED");
        sprintMapper.updateById(sprint);
        RowCaches.invalidateAll();

        // 交付快照：收场那一刻的数字要能被复算（原来只在"开始"和手动点快照时才有）
        generateSnapshot(sprintId);
        Long snapshotId = null;
        BurndownSnapshot snap = snapshotMapper.selectOne(new LambdaQueryWrapper<BurndownSnapshot>()
                .eq(BurndownSnapshot::getSprintId, sprintId)
                .eq(BurndownSnapshot::getSnapshotDate, LocalDate.now()));
        if (snap != null) snapshotId = snap.getId();

        com.mimo.dto.SprintDTO.CompleteResult result = new com.mimo.dto.SprintDTO.CompleteResult();
        result.setSprintId(sprintId);
        result.setSprintName(name);
        result.setOpenIssueCount(openIds.size());
        result.setDoneIssueCount(doneCount);
        result.setMovedIssueCount(moved);
        result.setKeptIssueCount(kept);
        result.setTargetSprintId(targetSprintId);
        result.setTargetSprintName(targetSprintName);
        result.setMovedTo("KEEP".equals(moveTo) ? "KEPT"
                : (targetSprintId == null ? "BACKLOG" : targetSprintName));
        result.setSnapshotId(snapshotId);
        log.info("完成迭代: sprint={} open={} moved={} kept={} moveTo={} operator={}",
                sprintId, openIds.size(), moved, kept, moveTo, operatorId);
        return result;
    }

    /** 点「完成」之前的预检：还有几个没做完、有没有下一个迭代能接（界面据此给选项，不给点不动的按钮）。 */
    public com.mimo.dto.SprintDTO.ClosingPreviewVO closingPreview(Long sprintId) {
        Sprint sprint = sprintMapper.selectById(sprintId);
        if (sprint == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);
        com.mimo.dto.SprintDTO.ClosingPreviewVO vo = new com.mimo.dto.SprintDTO.ClosingPreviewVO();
        vo.setSprintId(sprintId);
        vo.setSprintName(sprint.getName());
        vo.setOpenIssueCount(issueMapper.openIssueIdsOfSprint(sprintId).size());
        vo.setDoneIssueCount(issueMapper.countDoneIssuesOfSprint(sprintId));
        Sprint next = sprintMapper.selectOne(new LambdaQueryWrapper<Sprint>()
                .eq(Sprint::getProjectId, sprint.getProjectId())
                .ne(Sprint::getId, sprintId)
                .ne(Sprint::getStatus, "COMPLETED")
                .ge(Sprint::getStartDate, sprint.getEndDate())
                .orderByAsc(Sprint::getStartDate)
                .last("LIMIT 1"));
        if (next != null) {
            vo.setNextSprintId(next.getId());
            vo.setNextSprintName(next.getName());
        }
        return vo;
    }

    /** 兼容入口（v2.22.40 之前只有这一个）：等价于"未完成项退回 Backlog"。 */
    @Transactional
    public void completeSprint(Long sprintId) {
        complete(sprintId, null, null);
    }

    /**
     * 删除迭代（v2.22.36）。
     *
     * <p>以前 `sprints` 只有建 / 改 / 开始 / 完成，**没有删除** —— 名称打错、时间选错、
     * 甚至点两下「新建」多出来的那个迭代，都只能一直挂在迭代页上。这一条从"能开始"到"收不了场"，
     * 和上一轮的项目成员是同一类断点。
     *
     * <p>规则（每条都给一句能照着做的话）：
     * <ul>
     *   <li>**进行中（ACTIVE）的迭代不能直接删** —— 先点「完成」把它收掉，再删（完成会把未完成的卡退回 Backlog）；</li>
     *   <li>迭代里还有工作项时**默认拒绝**，并把数量说出来；确认 {@code force} 才继续，那些工作项退回 Backlog；</li>
     *   <li>**保留**燃尽快照与交付日快照（v2.22.41 改）：迭代现在是**软删**，恢复回来还得是原来那个迭代，
     *       而不是一个没有历史的空壳；真要抹掉它们由回收站的"彻底删除"来做；</li>
     *   <li>操作日志记一条，写明"工作项 N 个已退回 Backlog"。</li>
     * </ul>
     */
    @Transactional
    public DeleteSprintResult deleteSprint(Long sprintId, boolean force, Long operatorId) {
        Sprint sprint = sprintMapper.lockById(sprintId);
        if (sprint == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);
        String name = sprint.getName() == null ? ("迭代 #" + sprintId) : sprint.getName();

        boolean active = "ACTIVE".equals(sprint.getStatus())
                || Integer.valueOf(1).equals(sprint.getIsActive());
        if (active) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "「" + name + "」是正在进行中的迭代，不能直接删除。先点「完成」把它收掉"
                            + "（完成时可以选：退回 Backlog / 移到下个迭代 / 留在本迭代），再回来删除。");
        }

        Long issueCount = issueMapper.selectCount(new LambdaQueryWrapper<Issue>()
                .eq(Issue::getSprintId, sprintId));
        long total = issueCount == null ? 0L : issueCount;
        if (total > 0 && !force) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "「" + name + "」里还有 " + total + " 个工作项。先把它们移出去，"
                            + "或确认强制删除（这些工作项会退回 Backlog）。");
        }

        int detached = 0;
        if (total > 0) {
            // 用字符串列名而不是 LambdaUpdateWrapper：Lambda 的 .set() 会**立刻**去查实体元数据，
            // 在纯单元测试（没有 MyBatis-Plus 运行时）里会抛 "can not find lambda cache for this entity"。
            detached = issueMapper.update(null, new UpdateWrapper<Issue>()
                    .eq("sprint_id", sprintId)
                    .set("sprint_id", null));
        }

        // v2.22.41：从"硬删"改成"打墓碑"。以前这一步连燃尽快照、交付日快照一起砍，
        // 删错了没有任何退路（迭代根本没有墓碑字段，补接口也救不回来）。
        // 现在只盖章，快照留着 —— 回收站恢复回来还是原来那个迭代。
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        sprintMapper.update(null, new UpdateWrapper<Sprint>()
                .eq("id", sprintId)
                .set("deleted", 1)
                .set("deleted_at", now)
                .set("deleted_by", operatorId));
        RowCaches.invalidateAll();

        writeSprintActivity(sprint, operatorId, "DELETE",
                "删除迭代「" + name + "」（工作项 " + total + " 个，退回 Backlog " + detached
                        + " 个；可在回收站恢复）");

        return new DeleteSprintResult(name, total, detached);
    }

    private void writeSprintActivity(Sprint sprint, Long operatorId, String action, String detail) {
        try {
            User operator = operatorId == null ? null : userMapper.selectById(operatorId);
            ActivityLog log = new ActivityLog();
            log.setUserId(operatorId);
            log.setUsername(operator == null ? "系统" : operator.getUsername());
            log.setProjectId(sprint.getProjectId());
            log.setTargetType("SPRINT");
            log.setTargetId(sprint.getId());
            log.setAction(action);
            log.setDetail(detail);
            activityLogService.save(log);
        } catch (Exception e) {
            // 审计写不进去不该让"删迭代"整个回滚 —— 但它必须留痕在日志里，别静默吞掉
            log.warn("写迭代操作日志失败, sprintId={}", sprint.getId(), e);
        }
    }

    /** 删除结果：让界面能说清"退回了几个" */
    @lombok.Data
    @lombok.AllArgsConstructor
    public static class DeleteSprintResult {
        private String sprintName;
        private long issueCount;
        private int detachedIssueCount;
    }

    @Transactional
    public SprintVO createQuickSprint(Long projectId) {
        requireFreeProject(projectId);
        Sprint sprint = new Sprint();
        sprint.setProjectId(projectId);

        long count = sprintMapper.selectCount(
            new LambdaQueryWrapper<Sprint>().eq(Sprint::getProjectId, projectId));
        sprint.setName("Sprint " + (count + 1));
        sprint.setStartDate(LocalDate.now());
        sprint.setEndDate(LocalDate.now().plusDays(sprintDefaultDays));
        sprint.setIsActive(1);
        sprint.setStatus("ACTIVE");
        sprintMapper.insert(sprint);
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行

        // Find first (TODO) column
        List<BoardColumn> columns = boardColumnMapper.selectList(
            new LambdaQueryWrapper<BoardColumn>()
                .eq(BoardColumn::getProjectId, projectId)
                .orderByAsc(BoardColumn::getSortOrder)
        );

        if (!columns.isEmpty()) {
            Long todoColumnId = columns.get(0).getId();

            // Priority order: HIGHEST > HIGH > MEDIUM > LOW > LOWEST
            Map<String, Integer> priorityOrder = new LinkedHashMap<>();
            priorityOrder.put("HIGHEST", 0);
            priorityOrder.put("HIGH", 1);
            priorityOrder.put("MEDIUM", 2);
            priorityOrder.put("LOW", 3);
            priorityOrder.put("LOWEST", 4);

            List<Issue> todoIssues = issueMapper.selectList(
                new LambdaQueryWrapper<Issue>()
                    .eq(Issue::getProjectId, projectId)
                    .eq(Issue::getColumnId, todoColumnId)
                    .eq(Issue::getStatus, "TODO")
                    .isNull(Issue::getSprintId)
            );

            todoIssues.sort(Comparator.comparingInt(
                i -> priorityOrder.getOrDefault(i.getPriority(), 5)));

            int added = 0;
            for (Issue issue : todoIssues) {
                if (added >= quickCreateTasks) break;
                issue.setSprintId(sprint.getId());
                issueMapper.updateById(issue);
                RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
                added++;
            }
        }

        generateSnapshot(sprint.getId());
        return toVO(sprint);
    }

    /**
     * 老接口（v2.22.40 之前）：`/sprints/{id}/complete-migration?targetSprintId=`。
     *
     * <p>现在它是 {@link #complete} 的一层委托，行为对齐新口径 —— 尤其是**不再顺手改看板列**：
     * 以前 `targetSprintId == null` 时它会把每张卡搬回第一列并把 `status` 写成 `TODO`，
     * 等于"收个迭代"捎带手把看板也重排了，而界面上一个字都没说。
     *
     * <p>保留这个入口是因为 `frontend/src/api/sprint.ts` 早就封装了它（虽然没有任何界面调用，
     * 属于"写好了没接上"的死 API）。现在两条路走同一段代码，不会再有两套语义。
     */
    @Transactional
    public void completeSprintWithMigration(Long sprintId, Long targetSprintId) {
        com.mimo.dto.SprintDTO.CompleteRequest req = new com.mimo.dto.SprintDTO.CompleteRequest();
        if (targetSprintId == null) {
            req.setMoveTo("BACKLOG");
        } else {
            req.setMoveTo("TARGET");
            req.setTargetSprintId(targetSprintId);
        }
        complete(sprintId, req, null);
    }

    public void addIssueToSprint(Long issueId, Long sprintId) {
        Issue issue = issueMapper.selectById(issueId);
        if (issue == null) throw new BusinessException(ResultCode.NOT_FOUND);
        // v2.22.30（BUG-211）：路径里 issueId 在前、sprintId 在后，而调用方只校验了
        // "调用者对 sprint 的项目有权限"。于是管得住自己的迭代，就能改任意任务的 sprintId：
        // 那张卡从原项目的排期里消失，却出现在别人的燃尽图/速度图上（跨团队数据破坏）。
        Sprint sprint = sprintMapper.selectById(sprintId);
        if (sprint == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);
        if (!java.util.Objects.equals(issue.getProjectId(), sprint.getProjectId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "任务和迭代不在同一个项目里");
        }
        issue.setSprintId(sprintId);
        issueMapper.updateById(issue);
        RowCaches.invalidateAll(); // 行缓存：写完就清，别让同一请求里的读拿到旧行
    }

    public BurndownVO getBurndown(Long sprintId) {
        Sprint sprint = sprintMapper.selectById(sprintId);
        if (sprint == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);

        // 获取或生成快照数据
        List<BurndownSnapshot> snapshots = snapshotMapper.selectList(
                new LambdaQueryWrapper<BurndownSnapshot>().eq(BurndownSnapshot::getSprintId, sprintId)
                        .orderByAsc(BurndownSnapshot::getSnapshotDate));

        if (snapshots.isEmpty()) {
            generateSnapshot(sprintId);
            snapshots = snapshotMapper.selectList(
                    new LambdaQueryWrapper<BurndownSnapshot>().eq(BurndownSnapshot::getSprintId, sprintId)
                            .orderByAsc(BurndownSnapshot::getSnapshotDate));
        }

        long totalDays = ChronoUnit.DAYS.between(sprint.getStartDate(), sprint.getEndDate()) + 1;
        int totalPoints = snapshots.isEmpty() ? 0 : snapshots.get(0).getTotalPoints();

        List<BurndownPoint> points = new ArrayList<>();
        for (BurndownSnapshot snap : snapshots) {
            BurndownPoint pt = new BurndownPoint();
            pt.setDate(snap.getSnapshotDate().toString());
            pt.setIdealRemaining(snap.getIdealRemaining().doubleValue());
            pt.setActualRemaining(snap.getRemainingPoints().doubleValue());
            points.add(pt);
        }

        BurndownVO vo = new BurndownVO();
        vo.setSprintId(sprintId);
        vo.setSprintName(sprint.getName());
        vo.setStartDate(sprint.getStartDate());
        vo.setEndDate(sprint.getEndDate());
        vo.setTotalPoints(totalPoints);
        vo.setPoints(points);
        return vo;
    }

    public void generateSnapshot(Long sprintId) {
        Sprint sprint = sprintMapper.selectById(sprintId);
        if (sprint == null) return;

        // 统计 Sprint 中所有任务的故事点总数
        List<Issue> issues = issueMapper.selectList(
                new LambdaQueryWrapper<Issue>().eq(Issue::getSprintId, sprintId));
        int totalPoints = issues.stream().filter(i -> i.getStoryPoints() != null)
                .mapToInt(Issue::getStoryPoints).sum();
        int donePoints = issues.stream()
                .filter(i -> i.getStoryPoints() != null && "DONE".equals(i.getStatus()))
                .mapToInt(Issue::getStoryPoints).sum();
        int remaining = totalPoints - donePoints;

        LocalDate today = LocalDate.now();
        long totalDays = ChronoUnit.DAYS.between(sprint.getStartDate(), sprint.getEndDate()) + 1;
        long daysPassed = ChronoUnit.DAYS.between(sprint.getStartDate(), today) + 1;
        if (daysPassed < 1) daysPassed = 1;
        if (daysPassed > totalDays) daysPassed = totalDays;

        BigDecimal idealRemaining = BigDecimal.valueOf(totalPoints)
                .multiply(BigDecimal.valueOf(totalDays - daysPassed))
                .divide(BigDecimal.valueOf(Math.max(totalDays - 1, 1)), 2, RoundingMode.HALF_UP);
        if (idealRemaining.compareTo(BigDecimal.ZERO) < 0) idealRemaining = BigDecimal.ZERO;

        // Upsert
        BurndownSnapshot existing = snapshotMapper.selectOne(
                new LambdaQueryWrapper<BurndownSnapshot>()
                        .eq(BurndownSnapshot::getSprintId, sprintId)
                        .eq(BurndownSnapshot::getSnapshotDate, today));
        if (existing != null) {
            existing.setTotalPoints(totalPoints);
            existing.setRemainingPoints(remaining);
            existing.setCompletedPoints(donePoints);
            existing.setIdealRemaining(idealRemaining);
            snapshotMapper.updateById(existing);
        } else {
            BurndownSnapshot snap = new BurndownSnapshot();
            snap.setSprintId(sprintId);
            snap.setSnapshotDate(today);
            snap.setTotalPoints(totalPoints);
            snap.setRemainingPoints(remaining);
            snap.setCompletedPoints(donePoints);
            snap.setIdealRemaining(idealRemaining);
            snapshotMapper.insert(snap);
        }
    }

    public SprintStatsVO getSprintStats(Long sprintId) {
        Sprint sprint = RowCaches.sprint(sprintMapper, sprintId);
        if (sprint == null) throw new BusinessException(ResultCode.SPRINT_NOT_FOUND);

        List<Issue> issues = issueMapper.selectList(
                new LambdaQueryWrapper<Issue>().eq(Issue::getSprintId, sprintId));

        SprintStatsVO vo = new SprintStatsVO();
        vo.setSprintId(sprintId);
        vo.setSprintName(sprint.getName());
        vo.setTotalIssues(issues.size());
        int doneCount = (int) issues.stream().filter(i -> "DONE".equals(i.getStatus())).count();
        vo.setCompletedIssues(doneCount);
        vo.setOverallCompletionRate(issues.isEmpty() ? 0.0 :
                Math.round(doneCount * 10000.0 / issues.size()) / 100.0);

        // 超期：dueDate < today && status != DONE
        LocalDate today = LocalDate.now();
        int overdueCount = (int) issues.stream()
                .filter(i -> i.getDueDate() != null && i.getDueDate().isBefore(today) && !"DONE".equals(i.getStatus()))
                .count();
        vo.setOverallOverdueRate(issues.isEmpty() ? 0.0 :
                Math.round(overdueCount * 10000.0 / issues.size()) / 100.0);

        // Per-member stats
        Set<Long> assigneeIds = new HashSet<>();
        issues.forEach(i -> { if (i.getAssigneeId() != null) assigneeIds.add(i.getAssigneeId()); });
        Map<Long, User> userMap = assigneeIds.isEmpty() ? Collections.emptyMap() :
                userMapper.selectBatchIds(assigneeIds).stream()
                        .collect(Collectors.toMap(User::getId, u -> u));

        Map<Long, List<Issue>> byAssignee = issues.stream()
                .filter(i -> i.getAssigneeId() != null)
                .collect(Collectors.groupingBy(Issue::getAssigneeId));

        List<MemberStat> memberStats = new ArrayList<>();
        for (Map.Entry<Long, List<Issue>> entry : byAssignee.entrySet()) {
            List<Issue> userIssues = entry.getValue();
            int total = userIssues.size();
            int completed = (int) userIssues.stream().filter(i -> "DONE".equals(i.getStatus())).count();
            int overdue = (int) userIssues.stream()
                    .filter(i -> i.getDueDate() != null && i.getDueDate().isBefore(today) && !"DONE".equals(i.getStatus()))
                    .count();

            MemberStat stat = new MemberStat();
            stat.setAssigneeId(entry.getKey());
            User u = userMap.get(entry.getKey());
            stat.setUsername(u != null ? u.getUsername() : "未知");
            stat.setTotalAssigned(total);
            stat.setCompleted(completed);
            stat.setOverdue(overdue);
            stat.setCompletionRate(total == 0 ? 0.0 : Math.round(completed * 10000.0 / total) / 100.0);
            // Avg task age: 平均任务存在天数（反映任务处理效率）
            long nowMs = System.currentTimeMillis();
            double avgDays = userIssues.stream()
                    .mapToLong(i -> {
                        java.time.LocalDateTime createdAt = i.getCreatedAt();
                        if (createdAt == null) return 0;
                        return nowMs - createdAt.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
                    })
                    .average().orElse(0);
            stat.setAvgDaysInColumn(Math.round(avgDays / (1000.0 * 86400) * 10.0) / 10.0);
            memberStats.add(stat);
        }
        memberStats.sort(Comparator.comparing(MemberStat::getCompletionRate).reversed());
        vo.setMemberStats(memberStats);

        return vo;
    }

    private SprintVO toVO(Sprint sprint) {
        long total = issueMapper.selectCount(
                new LambdaQueryWrapper<Issue>().eq(Issue::getSprintId, sprint.getId()));
        long done = issueMapper.selectCount(
                new LambdaQueryWrapper<Issue>().eq(Issue::getSprintId, sprint.getId())
                        .eq(Issue::getStatus, "DONE"));
        SprintVO vo = new SprintVO();
        vo.setId(sprint.getId());
        vo.setName(sprint.getName());
        vo.setGoal(sprint.getGoal());
        vo.setStartDate(sprint.getStartDate());
        vo.setEndDate(sprint.getEndDate());
        vo.setIsActive(sprint.getIsActive() == 1);
        vo.setStatus(sprint.getStatus());
        vo.setTotalIssues((int) total);
        vo.setCompletedIssues((int) done);
        vo.setCreatedAt(sprint.getCreatedAt());
        return vo;
    }
}
