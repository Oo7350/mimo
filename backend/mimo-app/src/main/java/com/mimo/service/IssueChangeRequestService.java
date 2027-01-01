package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mimo.support.RowCaches;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.IssueGovernanceDTO.ChangeRequestVO;
import com.mimo.dto.IssueGovernanceDTO.MyRequestCountsVO;
import com.mimo.dto.IssueGovernanceDTO.FieldDrift;
import com.mimo.dto.IssueGovernanceDTO.ResubmitDraftVO;
import com.mimo.dto.IssueGovernanceDTO.CreateChangeRequest;
import com.mimo.dto.IssueGovernanceDTO.FieldDiff;
import com.mimo.dto.IssueGovernanceDTO.ImpactVO;
import com.mimo.entity.ActivityLog;
import com.mimo.entity.Issue;
import com.mimo.entity.IssueChangeRequest;
import com.mimo.entity.Notification;
import com.mimo.entity.Project;
import com.mimo.entity.User;
import com.mimo.mapper.ActivityLogMapper;
import com.mimo.mapper.IssueChangeRequestMapper;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class IssueChangeRequestService {

    private static final Set<String> ALLOWED_CHANGE_FIELDS = Set.of(
            "title", "description", "priority", "dueDate", "storyPoints", "sprintId",
            "planStartDate", "planEndDate", "dependencies", "userRole", "userGoal",
            "businessValue", "acceptanceCriteria", "epic", "severity", "stepsToRepro",
            "environment", "expectedResult", "actualResult", "foundVersion", "fixedVersion"
    );

    private final IssueChangeRequestMapper issueChangeRequestMapper;
    private final ProjectAccessService projectAccessService;
    private final IssueMapper issueMapper;
    private final ProjectMapper projectMapper;
    private final UserMapper userMapper;
    private final ActivityLogMapper activityLogMapper;
    private final ActivityLogService activityLogService;
    private final NotificationService notificationService;
    private final IssueVersionService issueVersionService;
    private final IssueService issueService;
    private final TeamService teamService;
    private final IssueImpactService issueImpactService;
    private final ObjectMapper objectMapper;
    private final AccessControlService accessControlService;
    /** v2.22.43：作废与离职联动（同一份"谁该管"的判定，避免两处各写一遍） */
    private final ChangeRequestCleanupService changeRequestCleanupService;
    private final WebSocketService webSocketService;

    @Transactional
    public ChangeRequestVO submit(Long issueId, CreateChangeRequest request, Long applicantId) {
        Issue issue = lockIssue(issueId);
        assertProjectMember(issue, applicantId);
        issueVersionService.ensureInitialSnapshot(issue, applicantId);
        int currentVersion = issueVersionService.latestVersionNo(issueId);

        if (!Objects.equals(request.getBaseVersion(), currentVersion)) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "工作项当前版本为 v" + currentVersion + "，请刷新后重新提交");
        }
        if (issueChangeRequestMapper.exists(new LambdaQueryWrapper<IssueChangeRequest>()
                .eq(IssueChangeRequest::getIssueId, issueId)
                .eq(IssueChangeRequest::getStatus, "PENDING"))) {
            throw new BusinessException(ResultCode.CONFLICT, "该工作项已有待处理的变更申请");
        }
        if (request.getProposedChanges() == null || request.getProposedChanges().isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "没有需要提交的字段变更");
        }

        Map<String, Object> proposed = new LinkedHashMap<>(request.getProposedChanges());
        List<String> invalidFields = proposed.keySet().stream()
                .filter(field -> !ALLOWED_CHANGE_FIELDS.contains(field))
                .toList();
        if (!invalidFields.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "以下字段不允许通过变更申请修改: " + String.join(", ", invalidFields));
        }

        var baseline = issueVersionService.snapshot(issueId, currentVersion);
        if (proposed.containsKey("sprintId") && !Objects.equals(baseline.path("sprintId").asText(null),
                Objects.toString(issue.getSprintId(), null))) {
            currentVersion = issueVersionService.recordCurrent(issue, applicantId, "MIGRATION",
                    "补记当前迭代归属").getVersionNo();
            baseline = issueVersionService.snapshot(issueId, currentVersion);
        }
        List<FieldDiff> diffs = issueVersionService.diffWithProposed(baseline, proposed);
        if (diffs.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "提交内容与当前版本一致");
        }

        IssueChangeRequest entity = new IssueChangeRequest();
        entity.setIssueId(issueId);
        entity.setBaseVersion(currentVersion);
        entity.setProposedChanges(writeJson(proposed));
        entity.setChangeReason(request.getChangeReason());
        entity.setStatus("PENDING");
        entity.setApplicantId(applicantId);
        issueChangeRequestMapper.insert(entity);

        // v2.22.43：提交之后必须有人知道。
        // 以前这里什么都不发 —— 审批人只有主动去「审批」页才看得到，而申请人以为"提交了就有人在管"。
        notifyReviewers(issue, entity, applicantId);
        webSocketService.issueChanged(issue.getProjectId(), issue.getId(), "CHANGE_UPDATED");
        return toVO(entity, issue, applicantId);
    }

    /**
     * 通知"现在该管这条申请"的人（项目负责人 / 报告人 / 团队管理员），去掉申请人自己。
     *
     * <p>一个人都没有的时候不是"静默成功"：这条申请会在列表里带着
     * {@code reviewerHint} 明说"没有别人能审了，需要管理员介入" —— 申请人至少知道要去找谁。
     */
    private void notifyReviewers(Issue issue, IssueChangeRequest request, Long applicantId) {
        String applicant = changeRequestCleanupService.nameOf(applicantId);
        String changed = describeChanges(request);
        for (Long uid : changeRequestCleanupService.reviewerCandidates(issue)) {
            if (Objects.equals(uid, applicantId)) continue;
            Notification n = new Notification();
            n.setUserId(uid);
            n.setType("ISSUE_CHANGE_REQUESTED");
            n.setTitle("「" + issue.getIssueKey() + "」有变更申请等你审");
            n.setContent(applicant + " 申请修改：" + changed
                    + (request.getChangeReason() == null || request.getChangeReason().isBlank()
                        ? "" : "。理由：" + request.getChangeReason()));
            n.setRelatedId(issue.getId());
            n.setRelatedType("ISSUE");
            n.setIsRead(0);
            notificationService.create(n);
        }
    }

    /** 把"改了哪些字段、从什么改成什么"压成一句人话 */
    private String describeChanges(IssueChangeRequest request) {
        Map<String, Object> proposed = readMap(request.getProposedChanges());
        if (proposed.isEmpty()) return "（没有字段变更）";
        return proposed.entrySet().stream()
                .limit(3)
                .map(e -> e.getKey() + " → " + e.getValue())
                .collect(java.util.stream.Collectors.joining("、"))
                + (proposed.size() > 3 ? " 等 " + proposed.size() + " 项" : "");
    }

    public List<ChangeRequestVO> listByIssue(Long issueId, Long userId) {
        Issue issue = requireIssue(issueId);
        assertProjectMember(issue, userId);
        return issueChangeRequestMapper.selectList(new LambdaQueryWrapper<IssueChangeRequest>()
                        .eq(IssueChangeRequest::getIssueId, issueId)
                        .orderByDesc(IssueChangeRequest::getCreatedAt))
                .stream().map(row -> toVO(row, issue, userId)).toList();
    }

    public List<ChangeRequestVO> listPendingForUser(Long userId) {
        List<IssueChangeRequest> pending = issueChangeRequestMapper.selectList(
                new LambdaQueryWrapper<IssueChangeRequest>()
                        .eq(IssueChangeRequest::getStatus, "PENDING")
                        .orderByDesc(IssueChangeRequest::getCreatedAt));
        List<ChangeRequestVO> result = new ArrayList<>();
        for (IssueChangeRequest row : pending) {
            Issue issue = issueMapper.selectById(row.getIssueId());
            if (issue == null) continue;
            if (isAdmin(issue, userId) || Objects.equals(issue.getReporterId(), userId)) {
                result.add(toVO(row, issue, userId));
            }
        }
        return result;
    }

    /**
     * 「我提交的变更申请」+ 状态筛选 + 分页（v2.22.36 建入口 / v2.22.43 加筛选 / v2.22.46 加分页）。
     *
     * <p>以前这条数据只挂在**单张工作项**的「版本与变更」页签里：用户提交完申请之后，
     * 只要不记得是哪张卡，就再也找不到自己的申请进度。审批申请那边早就有
     * {@code GET /approvals/my}，变更申请这一半一直没有 —— 于是闭环断在这里。
     *
     * <p><b>v2.22.46（BUG-250）</b>：接口虽然一直收 {@code page}/{@code size}，但**两个都没被用过**
     * （实测 {@code ?page=2&size=2} 照样吐 25 条 / 13 KB，每次 0.5~1.1s）。现在真的分页：
     * total 与当前页用**同一句 SQL 的同一套 JOIN**（"卡还活着"这个条件在里面），
     * 所以不会出现"第 2 页只剩 3 条、而 total 按没过滤的数算"。
     *
     * @param status PENDING / APPROVED / REJECTED / WITHDRAWN / VOIDED；空 = 全部
     * @param page   从 1 开始（越界时给空页，但 total 照给 —— 别假装"你没有申请"）
     * @param size   每页条数（上限由控制器校验）
     */
    public IPage<ChangeRequestVO> listMine(Long userId, String status, int page, int size) {
        Page<ChangeRequestVO> out = new Page<>(page, size);
        if (userId == null) {
            out.setTotal(0);
            out.setRecords(List.of());
            return out;
        }
        String st = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        long total = issueChangeRequestMapper.countMine(userId, st);
        out.setTotal(total);
        long offset = (long) (page - 1) * size;
        if (total == 0 || offset >= total) {
            out.setRecords(List.of());
            return out;
        }
        List<IssueChangeRequest> rows = issueChangeRequestMapper.pageMine(userId, st, offset, size);
        out.setRecords(toVOs(rows, userId));
        return out;
    }

    /**
     * 「我的申请」各状态各几条（v2.22.46）。
     *
     * <p>为什么要有：分页之后界面上的页签数字原来是**列表长度** —— 一页 20 条就写 20，
     * 那不是"我提过几条"，是"这一页有几条"。数字只能说真话，所以由后端一次 GROUP BY 算清。
     */
    public MyRequestCountsVO countsMine(Long userId) {
        MyRequestCountsVO vo = new MyRequestCountsVO();
        if (userId == null) return vo;
        for (Map<String, Object> row : issueChangeRequestMapper.countMineByStatus(userId)) {
            String st = row.get("status") == null ? "" : String.valueOf(row.get("status"));
            long n = row.get("total") == null ? 0L : ((Number) row.get("total")).longValue();
            vo.setAll(vo.getAll() + n);
            switch (st) {
                case "PENDING": vo.setPending(n); break;
                case "APPROVED": vo.setApproved(n); break;
                case "REJECTED": vo.setRejected(n); break;
                case "WITHDRAWN": vo.setWithdrawn(n); break;
                case "VOIDED": vo.setVoided(n); break;
                default: break; // 历史脏状态：只计进 all，不编个格子出来
            }
        }
        return vo;
    }

    /** 一页申请转 VO：工作项**一次批量取**，不再一行一次 selectById（v2.22.46）。 */
    private List<ChangeRequestVO> toVOs(List<IssueChangeRequest> rows, Long me) {
        if (rows == null || rows.isEmpty()) return List.of();
        Set<Long> issueIds = rows.stream().map(IssueChangeRequest::getIssueId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Issue> issues = issueIds.isEmpty() ? Map.of()
                : issueMapper.selectBatchIds(issueIds).stream()
                        .collect(Collectors.toMap(Issue::getId, i -> i, (a, b) -> a));
        List<ChangeRequestVO> result = new ArrayList<>();
        for (IssueChangeRequest row : rows) {
            Issue issue = issues.get(row.getIssueId());
            // 工作项已删（含刚好在这次查询之后被删）：申请没有落点了，不出现在列表里。
            // count 的 SQL 已经过滤掉它们，所以这里"少一条"只会是极小概率的并发删除。
            if (issue == null) continue;
            result.add(toVO(row, issue, me));
        }
        return result;
    }

    public ImpactVO impact(Long requestId, Long userId) {
        IssueChangeRequest request = issueChangeRequestMapper.selectById(requestId);
        if (request == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "变更申请不存在");
        }
        Issue issue = requireIssue(request.getIssueId());
        assertProjectMember(issue, userId);
        return issueImpactService.analyze(request, issue);
    }

    @Transactional
    public ChangeRequestVO approve(Long requestId, Long reviewerId, String note) {
        IssueChangeRequest request = requirePending(requestId);
        if (Objects.equals(request.getApplicantId(), reviewerId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "不能审批自己提交的变更申请");
        }
        Issue issue = lockIssue(request.getIssueId());
        assertReviewer(issue, reviewerId);

        int currentVersion = issueVersionService.latestVersionNo(issue.getId());
        if (!Objects.equals(request.getBaseVersion(), currentVersion)) {
            throw new BusinessException(ResultCode.CONFLICT,
                    "变更申请基于 v" + request.getBaseVersion() + "，当前已是 v" + currentVersion
                            + "，请驳回后重新提交");
        }

        Map<String, Object> proposed = readMap(request.getProposedChanges());
        if (proposed.containsKey("sprintId")) {
            // 迭代收尾可能批量移走卡片而不生成工作项版本，额外核对申请时的来源。
            var base = issueVersionService.snapshot(issue.getId(), currentVersion);
            if (base == null || !Objects.equals(base.path("sprintId").asText(null),
                    Objects.toString(issue.getSprintId(), null))) {
                throw new BusinessException(ResultCode.CONFLICT, "工作项排期已变化，请驳回后重新申请");
            }
        }
        issueService.applyApprovedChange(issue.getId(), proposed, reviewerId, request.getChangeReason());

        request.setStatus("APPROVED");
        request.setReviewerId(reviewerId);
        request.setReviewNote(note);
        request.setReviewedAt(LocalDateTime.now());
        issueChangeRequestMapper.updateById(request);

        writeActivity(issue, reviewerId, "CHANGE_APPROVED",
                "通过了 " + issue.getIssueKey() + " 的变更申请");
        notifyApplicant(request, issue, true, note);
        return toVO(request, requireIssue(issue.getId()), reviewerId);
    }

    @Transactional
    public ChangeRequestVO reject(Long requestId, Long reviewerId, String note) {
        if (note == null || note.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "驳回时必须填写原因");
        }
        IssueChangeRequest request = requirePending(requestId);
        if (Objects.equals(request.getApplicantId(), reviewerId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "不能审批自己提交的变更申请");
        }
        Issue issue = requireIssue(request.getIssueId());
        assertReviewer(issue, reviewerId);

        request.setStatus("REJECTED");
        request.setReviewerId(reviewerId);
        request.setReviewNote(note);
        request.setReviewedAt(LocalDateTime.now());
        issueChangeRequestMapper.updateById(request);

        writeActivity(issue, reviewerId, "CHANGE_REJECTED",
                "驳回了 " + issue.getIssueKey() + " 的变更申请: " + note);
        notifyApplicant(request, issue, false, note);
        webSocketService.issueChanged(issue.getProjectId(), issue.getId(), "CHANGE_UPDATED");
        return toVO(request, issue, reviewerId);
    }

    @Transactional
    public void withdraw(Long requestId, Long applicantId) {
        IssueChangeRequest request = requirePending(requestId);
        if (!Objects.equals(request.getApplicantId(), applicantId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只能撤回自己提交的变更申请");
        }
        request.setStatus("WITHDRAWN");
        request.setReviewNote("申请人主动撤回");
        request.setReviewedAt(LocalDateTime.now());
        issueChangeRequestMapper.updateById(request);
        Issue issue = issueMapper.selectById(request.getIssueId());
        if (issue != null) webSocketService.issueChanged(issue.getProjectId(), issue.getId(), "CHANGE_UPDATED");
    }

    /**
     * 作废一条待审的变更申请（v2.22.43）。
     *
     * <p>补的是这样一条路：申请人自己提的申请，他自己不能审（免得自审自批），
     * 但他**离职了 / 停用了 / 就是不动**，那条 PENDING 就会一直卡着这张卡 ——
     * 谁都不能再提变更（实测 409「该工作项已有待处理的变更申请」），
     * 而管理员唯一的出路是"替他批了"（等于在他不在场时把变更应用到卡上）或"替他驳了"。
     * 「作废」是中性的第三条路：不通过、不驳回、不留判断，只把卡解开。
     *
     * <p>谁能作废：管得着这个项目的人（系统管理员 / 项目负责人 / 团队管理员）。
     * 申请人自己不能作废（那叫撤回，走 {@link #withdraw}）。
     */
    @Transactional
    public ChangeRequestVO voidRequest(Long requestId, Long operatorId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "作废要写清原因，否则申请人不知道发生了什么");
        }
        IssueChangeRequest request = requirePending(requestId);
        if (Objects.equals(request.getApplicantId(), operatorId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "这是你自己提的申请 —— 用「撤回」，不用「作废」");
        }
        Issue issue = requireIssue(request.getIssueId());
        if (!isAdmin(issue, operatorId)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "只有系统管理员、项目负责人或团队管理员能作废别人的变更申请");
        }
        changeRequestCleanupService.markVoided(request, issue, reason.trim(), operatorId, "MANUAL");
        webSocketService.issueChanged(issue.getProjectId(), issue.getId(), "CHANGE_UPDATED");
        return toVO(request, issue, operatorId);
    }

    /**
     * 「基于这条重提」的草稿（v2.22.44）。
     *
     * <p>修前实测：一条申请被驳回之后，列表里 {@code canApprove/canWithdraw/canVoid} 全是 false、
     * {@code reviewerHint} 是 null —— 界面上一片空白，连"重提"这个动作都不存在（探过三个可能的草稿端点，
     * 全是 404）。想再提一次只能自己记住当初要改哪几项，再回那张卡手打一遍；而这期间别人可能已经
     * 改过同样的字段，于是重提不是重复劳动，就是拿一份过时的心智提交上去。
     *
     * <p>草稿说三件事：**原样带回**要改的字段、**逐项说清现在是什么值**（被人改过没有）、
     * 以及**能不能提**（已经有别的待审申请 / 要改的都已经生效 → 不给点不动的按钮，直接说原因）。
     */
    public ResubmitDraftVO resubmitDraft(Long requestId, Long me) {
        IssueChangeRequest request = issueChangeRequestMapper.selectById(requestId);
        if (request == null) {
            // 实测：删卡片时 `IssueService#delete` 会把这张卡的变更申请一起物理删掉，
            // 连它进了回收站都救不回来 —— 所以这里只能如实说"没了"，别让人以为是"暂时拿不到"。
            throw new BusinessException(ResultCode.NOT_FOUND,
                    "这条变更申请已经不存在了 —— 如果它对应的那张工作项被删过，申请会跟着一起删掉。"
                            + "要接着改就直接在那张卡上重新提一条。");
        }
        if ("PENDING".equals(request.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "这条申请还在等审批，不用重提 —— 等它处理完再说");
        }
        if ("APPROVED".equals(request.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "这条申请已经通过了，不需要重提");
        }
        Issue issue = issueMapper.selectById(request.getIssueId());
        if (issue == null) {
            throw new BusinessException(ResultCode.NOT_FOUND,
                    "这张工作项已经被删除了，没法基于它重提；如果是误删，先去「回收站」把那张卡恢复");
        }
        assertProjectMember(issue, me);

        int currentVersion = issueVersionService.latestVersionNo(issue.getId());
        Map<String, Object> proposed = readMap(request.getProposedChanges());
        Map<String, Object> atBase = snapshotMap(request.getIssueId(), request.getBaseVersion());
        Map<String, Object> atNow = snapshotMap(issue.getId(), currentVersion);

        Map<String, Object> resubmitFields = new LinkedHashMap<>();
        List<FieldDrift> fields = new ArrayList<>();
        int drifted = 0;
        for (Map.Entry<String, Object> entry : proposed.entrySet()) {
            String field = entry.getKey();
            Object want = entry.getValue();
            Object now = atNow.get(field);
            Object base = atBase.get(field);
            FieldDrift drift = new FieldDrift();
            drift.setField(field);
            drift.setProposed(want);
            drift.setAtBase(base);
            drift.setAtNow(now);
            String status;
            if (sameValue(now, want)) {
                // 已经是要的值了：再提一次只会被 submit 判成"提交内容与当前版本一致"
                status = "ALREADY_APPLIED";
            } else if (atBase.isEmpty()) {
                // 当初那个版本的行查不到了（被清理）：不能替用户断言"没人动过"
                status = "BASELINE_UNKNOWN";
                resubmitFields.put(field, want);
            } else if (!sameValue(now, base)) {
                status = "DRIFTED";
                resubmitFields.put(field, want);
                drifted++;
            } else {
                status = "UNCHANGED";
                resubmitFields.put(field, want);
            }
            drift.setStatus(status);
            fields.add(drift);
        }

        boolean pendingExists = issueChangeRequestMapper.exists(new LambdaQueryWrapper<IssueChangeRequest>()
                .eq(IssueChangeRequest::getIssueId, issue.getId())
                .eq(IssueChangeRequest::getStatus, "PENDING"));

        ResubmitDraftVO vo = new ResubmitDraftVO();
        vo.setRequestId(request.getId());
        vo.setIssueId(issue.getId());
        vo.setIssueKey(issue.getIssueKey());
        vo.setIssueTitle(issue.getTitle());
        Project project = RowCaches.project(projectMapper, issue.getProjectId());
        vo.setProjectName(project == null ? null : project.getName());
        vo.setOriginalStatus(request.getStatus());
        vo.setOriginalBaseVersion(request.getBaseVersion());
        vo.setBaseVersion(currentVersion);
        vo.setChangeReason(request.getChangeReason());
        vo.setPreviousReviewNote(request.getReviewNote());
        vo.setProposedChanges(proposed);
        vo.setResubmitFields(resubmitFields);
        vo.setFields(fields);

        if (pendingExists) {
            vo.setCanResubmit(false);
            vo.setWhy("这张卡现在又有一条待审批的变更申请 —— 等那条处理完再提，免得两条互相打架");
        } else if (resubmitFields.isEmpty()) {
            vo.setCanResubmit(false);
            vo.setWhy("这条申请要改的字段现在已经是那个值了 —— 不用再提，直接看这张卡就行");
        } else {
            vo.setCanResubmit(true);
            if (drifted > 0) {
                vo.setWhy("其中 " + drifted + " 项在你提交之后已经被人改过 —— 下面写的是**现在**的值，提交前核对一眼");
            } else if (atBase.isEmpty()) {
                vo.setWhy("这条申请当时基于的版本已经查不到了，看不出这期间有没有人改过 —— 提交前请核对一眼");
            }
        }
        return vo;
    }

    /** 取某个版本的快照成 Map；版本行不在（被清理）时返回空 Map，由调用方决定怎么说 */
    private Map<String, Object> snapshotMap(Long issueId, Integer versionNo) {
        if (versionNo == null) return Collections.emptyMap();
        JsonNode node = issueVersionService.snapshot(issueId, versionNo);
        if (node == null || node.isNull()) return Collections.emptyMap();
        Map<String, Object> map = objectMapper.convertValue(node, new TypeReference<Map<String, Object>>() {});
        map.values().removeIf(Objects::isNull);
        return map;
    }

    /** 值比一比：JSON 那侧可能是数字也可能是字符串，别让 "3" 和 3 被当成"变了" */
    private boolean sameValue(Object a, Object b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        return String.valueOf(a).equals(String.valueOf(b));
    }

    // 在读取版本或待审列表之前锁住工作项，避免等待期间沿用旧版本。
    private Issue lockIssue(Long issueId) {
        Issue issue = issueMapper.lockForTransition(issueId);
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        return issue;
    }

    private IssueChangeRequest requirePending(Long requestId) {
        IssueChangeRequest request = issueChangeRequestMapper.lockById(requestId);
        if (request == null) throw new BusinessException(ResultCode.NOT_FOUND, "变更申请不存在");
        if (!"PENDING".equals(request.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该变更申请已处理");
        }
        return request;
    }

    private Issue requireIssue(Long issueId) {
        Issue issue = issueMapper.selectById(issueId);
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        return issue;
    }

    private void assertProjectMember(Issue issue, Long userId) {
        // 与"读"同一个口径：系统管理员 / 团队成员 / 团队管理员都能操作（BUG-115）
        projectAccessService.requireProject(issue.getProjectId(), userId);
    }

    private void assertReviewer(Issue issue, Long userId) {
        assertProjectMember(issue, userId);
        if (!isAdmin(issue, userId) && !Objects.equals(issue.getReporterId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有项目管理员或报告人可以审批变更");
        }
    }

    private boolean isAdmin(Issue issue, Long userId) {
        if (accessControlService.isSystemAdmin(userId)) return true;
        Project project = RowCaches.project(projectMapper, issue.getProjectId());
        return project != null && (Objects.equals(project.getOwnerId(), userId)
                || teamService.isTeamAdmin(project.getTeamId(), userId));
    }

    private ChangeRequestVO toVO(IssueChangeRequest request, Issue issue, Long me) {
        ChangeRequestVO vo = new ChangeRequestVO();
        vo.setId(request.getId());
        vo.setIssueId(request.getIssueId());
        vo.setIssueKey(issue.getIssueKey());
        vo.setIssueTitle(issue.getTitle());
        // v2.22.36：列表是跨项目的，得让人看出这条申请属于哪个项目
        vo.setProjectId(issue.getProjectId());
        if (issue.getProjectId() != null) {
            Project project = projectMapper.selectById(issue.getProjectId());
            vo.setProjectName(project == null ? "" : project.getName());
        }
        vo.setBaseVersion(request.getBaseVersion());
        vo.setCurrentVersion(issueVersionService.latestVersionNo(issue.getId()));
        vo.setVersionConflict(!Objects.equals(vo.getBaseVersion(), vo.getCurrentVersion()));
        vo.setProposedChanges(readMap(request.getProposedChanges()));
        vo.setDiffs(issueVersionService.diffWithProposed(
                issueVersionService.snapshot(issue.getId(), request.getBaseVersion()),
                vo.getProposedChanges()));
        vo.setChangeReason(request.getChangeReason());
        vo.setStatus(request.getStatus());
        vo.setApplicantId(request.getApplicantId());
        vo.setApplicantName(username(request.getApplicantId()));
        vo.setReviewerId(request.getReviewerId());
        vo.setReviewerName(username(request.getReviewerId()));
        vo.setReviewNote(request.getReviewNote());
        vo.setReviewedAt(request.getReviewedAt());
        vo.setCreatedAt(request.getCreatedAt());

        // v2.22.43：这条申请"我现在能做什么"由这里算一次，界面照抄（界面不再重复实现权限规则）
        boolean pending = "PENDING".equals(request.getStatus());
        boolean mine = Objects.equals(request.getApplicantId(), me);
        boolean approver = pending && me != null && !mine && (isAdmin(issue, me)
                || Objects.equals(issue.getReporterId(), me));
        vo.setCanApprove(approver);
        vo.setCanWithdraw(pending && mine);
        vo.setCanVoid(pending && me != null && !mine && isAdmin(issue, me));
        vo.setApplicantActive(changeRequestCleanupService.isActiveUser(request.getApplicantId()));
        vo.setReviewerHint(pending ? reviewerHint(issue, request) : null);
        return vo;
    }

    /**
     * 这条申请现在谁会管 —— 说清楚"会收到通知的人是谁"，没人能审时就明说没人。
     *
     * <p>不写这句话的后果是：申请人看着"待处理"干等，其实根本没有别的人能审。
     */
    private String reviewerHint(Issue issue, IssueChangeRequest request) {
        List<String> names = new ArrayList<>();
        for (Long uid : changeRequestCleanupService.reviewerCandidates(issue)) {
            if (Objects.equals(uid, request.getApplicantId())) continue;
            String name = changeRequestCleanupService.nameOf(uid);
            if (!names.contains(name)) names.add(name);
        }
        if (names.isEmpty()) {
            return "这条申请现在没有别人能审：报告人和项目负责人都是申请人本人，团队里也没有其他管理员。"
                    + "要么让管理员作废它，要么把项目负责人换成别人。";
        }
        return "会收到通知的审批人：" + String.join("、", names.subList(0, Math.min(3, names.size())))
                + (names.size() > 3 ? " 等 " + names.size() + " 人" : "");
    }

    private String username(Long userId) {
        if (userId == null) return null;
        User user = userMapper.selectById(userId);
        return user == null ? "未知用户" : user.getUsername();
    }

    private void notifyApplicant(IssueChangeRequest request, Issue issue, boolean approved, String note) {
        Notification notification = new Notification();
        notification.setUserId(request.getApplicantId());
        notification.setType(approved ? "ISSUE_CHANGE_APPROVED" : "ISSUE_CHANGE_REJECTED");
        notification.setTitle(approved ? "工作项变更已通过" : "工作项变更被驳回");
        notification.setContent((approved ? "变更已应用到 " : "变更未应用，") + issue.getIssueKey()
                + (note == null || note.isBlank() ? "" : "，说明：" + note));
        notification.setRelatedId(issue.getId());
        notification.setRelatedType("ISSUE");
        notification.setIsRead(0);
        notificationService.create(notification);
    }

    private void writeActivity(Issue issue, Long userId, String action, String detail) {
        User user = userMapper.selectById(userId);
        ActivityLog log = new ActivityLog();
        log.setUserId(userId);
        log.setUsername(user == null ? "未知用户" : user.getUsername());
        log.setProjectId(issue.getProjectId());
        log.setTargetType("ISSUE");
        log.setTargetId(issue.getId());
        log.setAction(action);
        log.setDetail(detail);
        activityLogService.save(log);
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "变更数据序列化失败");
        }
    }

    private Map<String, Object> readMap(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }
}
