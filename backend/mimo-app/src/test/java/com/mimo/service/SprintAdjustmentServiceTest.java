package com.mimo.service;

import com.mimo.common.BusinessException;
import com.mimo.dto.IssueGovernanceDTO.ChangeRequestVO;
import com.mimo.entity.Issue;
import com.mimo.entity.IssueVersion;
import com.mimo.entity.Sprint;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.SprintMapper;
import com.mimo.service.SprintAdjustmentService.Adjustment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SprintAdjustmentServiceTest {
    @Mock IssueMapper issues;
    @Mock SprintMapper sprints;
    @Mock ProjectAccessService access;
    @Mock IssueVersionService versions;
    @Mock IssueService issueService;
    @Mock IssueChangeRequestService changes;
    @InjectMocks SprintAdjustmentService service;
    private final Issue issue = new Issue();
    private final Sprint source = new Sprint();
    private final Adjustment assign = new Adjustment(1L, 3, 7L, 8L, null, "分担");
    private final Adjustment move = new Adjustment(1L, 3, 7L, null, 5L, "下期处理");

    @BeforeEach
    void setup() {
        issue.setId(1L);
        issue.setProjectId(2L);
        issue.setAssigneeId(7L);
        issue.setSprintId(4L);
        source.setProjectId(2L);
        source.setStatus("ACTIVE");
        source.setEndDate(LocalDate.now());
        when(issues.lockForTransition(1L)).thenReturn(issue);
    }

    private void allowed() {
        when(access.canAccessProject(2L, 9L)).thenReturn(true);
        when(sprints.lockById(4L)).thenReturn(source);
    }

    private void rejected(Adjustment plan) {
        assertThatThrownBy(() -> service.apply(4L, plan, 9L)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(changes, issueService);
    }

    @Test
    void inaccessibleProjectCannotBeChanged() {
        rejected(move);
        verifyNoInteractions(sprints, versions);
    }

    @Test
    void staleAssignmentOrCompletedIssueCannotBeOverwritten() {
        allowed();
        issue.setAssigneeId(6L);
        rejected(assign);
        issue.setAssigneeId(7L);
        issue.setBugStatus("VERIFIED");
        rejected(move);
        verifyNoInteractions(versions);
    }

    @Test
    void staleVersionRequiresAnotherPreview() {
        allowed();
        when(versions.latestVersionNo(1L)).thenReturn(4);
        rejected(assign);
        rejected(move);
    }

    @Test
    void reassignUsesStandardUpdateWithoutMovingIssue() {
        allowed();
        when(versions.latestVersionNo(1L)).thenReturn(3);
        assertThat(service.apply(4L, assign, 9L).status()).isEqualTo("APPLIED");
        verify(issueService).reassignForSprint(1L, 8L, 9L, "分担");
        verifyNoInteractions(changes);
    }

    @Test
    void otherProjectOverlappingOrStartedTargetIsRejected() {
        allowed();
        when(versions.latestVersionNo(1L)).thenReturn(3);
        Sprint target = new Sprint();
        target.setStatus("PLANNING");
        target.setProjectId(12L);
        target.setStartDate(source.getEndDate().plusDays(1));
        when(sprints.lockById(5L)).thenReturn(target);
        rejected(move);
        target.setProjectId(2L);
        target.setStartDate(source.getEndDate());
        rejected(move);
        target.setStartDate(source.getEndDate().plusDays(1));
        target.setStatus("ACTIVE");
        rejected(move);
    }

    @Test
    void migrationCreatesPendingRequestOnly() {
        allowed();
        when(versions.latestVersionNo(1L)).thenReturn(3);
        Sprint target = new Sprint();
        target.setId(5L);
        target.setStatus("PLANNING");
        target.setProjectId(2L);
        target.setStartDate(source.getEndDate().plusDays(1));
        when(sprints.lockById(5L)).thenReturn(target);
        IssueVersion version = new IssueVersion();
        version.setVersionNo(3);
        when(versions.ensureInitialSnapshot(issue, 9L)).thenReturn(version);
        ChangeRequestVO submitted = new ChangeRequestVO();
        submitted.setId(10L);
        when(changes.submit(eq(1L), argThat(req -> req.getBaseVersion() == 3 &&
                req.getProposedChanges().equals(Map.of("sprintId", 5L))), eq(9L))).thenReturn(submitted);
        assertThat(service.apply(4L, move, 9L)).isEqualTo(new SprintAdjustmentService.Receipt("PENDING", 10L));
        verifyNoInteractions(issueService);
    }
}
