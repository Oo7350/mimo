package com.mimo.service;

import com.mimo.dto.BoardSyncEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import static org.mockito.Mockito.*;

class BoardBroadcastTest {
    private final RealtimeBridge bridge = mock(RealtimeBridge.class);
    private final WebSocketService service = new WebSocketService(bridge);

    @BeforeEach
    void begin() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void clear() {
        TransactionSynchronizationManager.clear();
    }

    @Test
    void notifyOnlyAfterCommit() {
        BoardSyncEvent update = BoardSyncEvent.updated(23L, 7L);
        service.sendBoardUpdate(23L, update);
        verifyNoInteractions(bridge);
        TransactionSynchronizationUtils.triggerAfterCommit();
        verify(bridge).broadcast("/topic/board/23", update);
    }

    @Test
    void rollbackDoesNotPublish() {
        service.issueChanged(23L, 7L, "REVIEW_UPDATED");
        TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        verifyNoInteractions(bridge);
    }

    @Test
    void mentionInvalidatesOnlyRecipientsInboxAfterCommit() {
        var mapper = mock(com.mimo.mapper.NotificationMapper.class);
        var inbox = new NotificationService(mapper, service, mock(EmailNotificationService.class));
        var notification = new com.mimo.entity.Notification();
        notification.setUserId(7L);
        notification.setType("MENTION");
        inbox.create(notification);
        verifyNoInteractions(bridge);
        TransactionSynchronizationUtils.triggerAfterCommit();
        verify(bridge).broadcast(eq("/topic/notifications/7"), argThat(payload ->
                payload instanceof com.mimo.dto.NotificationDTO.NotificationVO
                        && "MENTION".equals(((com.mimo.dto.NotificationDTO.NotificationVO) payload).getType())));
    }
}
