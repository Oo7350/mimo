package com.mimo.service;

import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.IssueGovernanceDTO.CreateChangeRequest;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.SprintMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SprintAdjustmentService {
    private final IssueMapper issues;
    private final SprintMapper sprints;
    private final ProjectAccessService access;
    private final IssueVersionService versions;
    private final IssueService issueService;
    private final IssueChangeRequestService changes;

    public record Adjustment(@NotNull Long issueId, @NotNull @Min(0) Integer version,
                             Long previousAssigneeId, Long assigneeId, Long targetSprintId,
                             @NotBlank @Size(max = 200) String reason) {}
    public record Receipt(String status, Long requestId) {}

    @Transactional
    public Receipt apply(Long sprintId, Adjustment plan, Long userId) {
        if ((plan.assigneeId() == null) == (plan.targetSprintId() == null)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "每次请选择改派或移期其中一项");
        }
        var issue = issues.lockForTransition(plan.issueId());
        if (issue == null) throw new BusinessException(ResultCode.ISSUE_NOT_FOUND);
        if (!access.canAccessProject(issue.getProjectId(), userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权调整此项目的工作项");
        }
        var source = sprints.lockById(sprintId);
        if (source == null || !issue.getProjectId().equals(source.getProjectId())
                || !"ACTIVE".equals(source.getStatus()) || !sprintId.equals(issue.getSprintId())
                || "DONE".equals(issue.getStatus()) || "CLOSED".equals(issue.getBugStatus())
                || "VERIFIED".equals(issue.getBugStatus())
                || !Objects.equals(issue.getAssigneeId(), plan.previousAssigneeId())
                || versions.latestVersionNo(issue.getId()) != plan.version()) {
            throw new BusinessException(ResultCode.CONFLICT, "工作项或迭代已变化，请刷新后重新预演");
        }
        if (plan.assigneeId() != null) {
            if (plan.assigneeId().equals(issue.getAssigneeId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "已是当前指派人");
            }
            issueService.reassignForSprint(issue.getId(), plan.assigneeId(), userId, plan.reason().trim());
            return new Receipt("APPLIED", null);
        }
        var target = sprints.lockById(plan.targetSprintId());
        if (target == null || !source.getProjectId().equals(target.getProjectId())
                || !"PLANNING".equals(target.getStatus()) || !target.getStartDate().isAfter(source.getEndDate())) {
            throw new BusinessException(ResultCode.CONFLICT, "请选择同项目中在本迭代结束后开始的规划中迭代");
        }
        var request = new CreateChangeRequest();
        request.setBaseVersion(versions.ensureInitialSnapshot(issue, userId).getVersionNo());
        request.setProposedChanges(Map.of("sprintId", target.getId()));
        request.setChangeReason(plan.reason().trim());
        var submitted = changes.submit(issue.getId(), request, userId);
        return new Receipt("PENDING", submitted.getId());
    }
}
