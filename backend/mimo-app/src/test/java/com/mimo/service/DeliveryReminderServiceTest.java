package com.mimo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mimo.common.BusinessException;
import com.mimo.dto.ProjectDTO.ProjectVO;
import com.mimo.entity.*;
import com.mimo.mapper.*;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.List;
import static com.mimo.service.DeliveryReminderService.Kind.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DeliveryReminderServiceTest {
    final IssueMapper issues = mock(IssueMapper.class);
    final IssueReviewMapper reviews = mock(IssueReviewMapper.class);
    final NotificationMapper notices = mock(NotificationMapper.class);
    final UserMapper users = mock(UserMapper.class);
    final ProjectService projects = mock(ProjectService.class);
    final ProjectAccessService access = mock(ProjectAccessService.class);
    final NotificationService notifications = mock(NotificationService.class);
    final DeliveryReminderService service = new DeliveryReminderService(issues, reviews, notices,
            users, projects, access, notifications, new ObjectMapper());
    final Issue i = new Issue();
    final User user = new User();

    DeliveryReminderServiceTest() {
        var assistant = new org.apache.ibatis.builder.MapperBuilderAssistant(
                new com.baomidou.mybatisplus.core.MybatisConfiguration(), "reminder");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, Issue.class);
        i.setId(1L);
        i.setProjectId(3L);
        i.setAssigneeId(2L);
        i.setReporterId(2L);
        i.setDueDate(LocalDate.now().minusDays(1));
        user.setId(2L);
        user.setUsername("qa");
        Project p = new Project();
        p.setId(3L);
        p.setOwnerId(4L);
        when(issues.lockForTransition(1L)).thenReturn(i);
        when(access.requireProject(eq(3L),anyLong())).thenReturn(p);
        when(access.canAccessProject(3L,2L)).thenReturn(true);
        when(users.selectById(2L)).thenReturn(user);
    }

    @Test void oncePerRecipient() {
        assertTrue(service.remind(1L,TASK,4L,2L));
        when(notices.selectList(any())).thenReturn(List.of(new Notification()));
        assertFalse(service.remind(1L,TASK,4L,2L));
        verify(notifications).create(argThat(n -> n.getUserId().equals(2L) && n.getType().equals("DELIVERY_TASK")));
    }

    @Test void rechecksAccessAndState() {
        assertThrows(BusinessException.class, () -> service.remind(1L,TASK,7L,2L));
        assertThrows(BusinessException.class, () -> service.remind(1L,TASK,4L,9L));
        when(access.canAccessProject(3L,2L)).thenReturn(false);
        assertThrows(BusinessException.class, () -> service.remind(1L,TASK,4L,2L));
        when(access.canAccessProject(3L,2L)).thenReturn(true);
        i.setStatus("DONE");
        assertThrows(BusinessException.class, () -> service.remind(1L,TASK,4L,2L));
        verifyNoInteractions(notifications);
    }

    @Test void reviewCannotGoToSubmitter() {
        IssueReview r = new IssueReview();
        r.setIssueId(1L);
        r.setSubmitterId(2L);
        when(reviews.selectList(any())).thenReturn(List.of(r));
        assertThrows(BusinessException.class, () -> service.remind(1L,REVIEW,4L,2L));
        r.setSubmitterId(8L);
        assertTrue(service.remind(1L,REVIEW,4L,2L));
        verify(notifications).create(argThat(n -> n.getType().equals("TASK_REVIEW_NUDGE")));
    }

    @Test void sameProjectBlockerAndHistory() {
        ProjectVO p = new ProjectVO();
        p.setId(3L);
        p.setOwnerId(4L);
        when(projects.listByUser(4L)).thenReturn(List.of(p));
        Issue dep = new Issue();
        dep.setId(9L);
        dep.setIssueKey("QA-9");
        dep.setProjectId(3L);
        i.setDependencies("[1,9,9]");
        when(issues.selectList(any())).thenReturn(List.of(i,dep));
        when(users.selectBatchIds(any())).thenReturn(List.of(user));
        var rows = service.list(4L);
        assertEquals(1,rows.size());
        assertTrue(rows.get(0).reason().contains("QA-9"));
        assertTrue(rows.get(0).canRemind());
        i.setDueDate(LocalDate.now());
        dep.setStatus("DONE");
        assertTrue(service.list(4L).isEmpty());
        Notification n = new Notification();
        n.setUserId(2L);
        n.setRelatedId(1L);
        n.setType("DELIVERY_TASK");
        n.setCreatedAt(LocalDateTime.now());
        when(notices.selectList(any())).thenReturn(List.of(n));
        assertTrue(service.list(4L).get(0).resolved());
        assertTrue(service.list(8L).isEmpty());
    }

    private Notification reminder() {
        Notification n = new Notification();
        n.setId(12L);
        n.setRelatedId(1L);
        n.setUserId(2L);
        n.setType("DELIVERY_TASK");
        n.setCreatedAt(LocalDateTime.now());
        n.setIsRead(1);
        when(notices.selectOne(any())).thenReturn(n);
        return n;
    }

    @Test void explicitReplyEvenWhenAlreadyRead() {
        Notification n = reminder();
        assertTrue(service.acknowledge(1L, TASK, 2L, 12L));
        verify(notices).updateById(argThat((Notification patch) ->
                patch.getId().equals(12L) && patch.getAcknowledgedAt() != null));
        verify(notifications).markRead(12L, 2L);
        n.setAcknowledgedAt(LocalDateTime.now());
        assertFalse(service.acknowledge(1L, TASK, 2L, 12L));
        verify(notifications).create(argThat(reply -> reply.getUserId().equals(4L)
                && reply.getRelatedId().equals(1L) && reply.getType().equals("DELIVERY_TASK_ACK")));
    }

    @Test void staleOrReassignedOrResolvedCannotReply() {
        reminder();
        assertThrows(BusinessException.class, () -> service.acknowledge(1L, TASK, 2L, 11L));
        assertThrows(BusinessException.class, () -> service.acknowledge(1L, TASK, 4L, 12L));
        i.setAssigneeId(7L);
        assertThrows(BusinessException.class, () -> service.acknowledge(1L, TASK, 2L, 12L));
        i.setAssigneeId(2L);
        i.setStatus("DONE");
        assertThrows(BusinessException.class, () -> service.acknowledge(1L, TASK, 2L, 12L));
        verifyNoInteractions(notifications);
    }

    @Test void receiptStaysWithReviewRound() {
        Notification n = reminder();
        n.setType("TASK_REVIEW_NUDGE");
        n.setReminderReviewId(5L);
        IssueReview r = new IssueReview();
        r.setId(6L);
        r.setSubmitterId(9L);
        r.setIssueId(1L);
        when(reviews.selectList(any())).thenReturn(List.of(r));
        assertThrows(BusinessException.class, () -> service.acknowledge(1L, REVIEW, 2L, 12L));
        n.setReminderReviewId(6L);
        assertTrue(service.acknowledge(1L, REVIEW, 2L, 12L));
        verify(notifications).create(argThat(reply -> reply.getType().equals("TASK_REVIEW_ACK")));
    }

    @Test void latestReminderControlsQueueWithoutResolvingRisk() {
        var p = new ProjectVO();
        p.setId(3L);
        p.setOwnerId(4L);
        when(projects.listByUser(anyLong())).thenReturn(List.of(p));
        when(issues.selectList(any())).thenReturn(List.of(i));
        when(users.selectBatchIds(any())).thenReturn(List.of(user));
        Notification older = reminder();
        older.setAcknowledgedAt(LocalDateTime.now());
        Notification latest = reminder();
        latest.setId(13L);
        when(notices.selectList(any())).thenReturn(List.of(latest, older));
        var row = service.list(2L).get(0);
        assertEquals(13L, row.reminderId());
        assertTrue(row.canAcknowledge());
        assertNull(row.acknowledgedAt());
        assertFalse(service.list(4L).get(0).canAcknowledge());
        latest.setAcknowledgedAt(LocalDateTime.now());
        assertFalse(service.list(2L).get(0).canAcknowledge());
        assertFalse(service.list(4L).get(0).resolved());
        i.setStatus("DONE");
        assertTrue(service.list(4L).get(0).resolved());
        assertEquals(latest.getAcknowledgedAt(), service.list(4L).get(0).acknowledgedAt());
    }
}
