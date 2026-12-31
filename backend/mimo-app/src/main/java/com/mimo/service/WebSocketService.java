package com.mimo.service;

import com.mimo.dto.BoardSyncEvent;
import com.mimo.dto.ChatMessageDTO.ChatEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 实时消息出口。
 *
 * KNOWN-002 之前这里直接调 `SimpMessagingTemplate`，消息只到本进程；
 * 现在统一走 {@link RealtimeBridge}：单实例时是原来的行为，
 * 配了 Redis 就自动变成跨实例广播（见 RealtimeRedisConfig）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebSocketService {

    private final RealtimeBridge realtimeBridge;

    public void sendNotification(Long userId, Object payload) {
        afterCommit(() -> {
            try {
                realtimeBridge.broadcast("/topic/notifications/" + userId, payload);
            } catch (RuntimeException ex) {
                log.warn("Notification broadcast failed for user {}", userId, ex);
            }
        });
    }

    // 只提示团队页重新读取权限，不在广播里携带成员资料。
    public void teamOwnerChanged(Long teamId) {
        afterCommit(() -> {
            try {
                realtimeBridge.broadcast("/topic/team-chat/" + teamId, java.util.Map.of("type", "TEAM_OWNER_CHANGED"));
            } catch (RuntimeException ex) {
                log.warn("Team refresh failed for team {}", teamId, ex);
            }
        });
    }

    public void sendBoardUpdate(Long projectId, BoardSyncEvent event) {
        afterCommit(() -> publishBoard(projectId, event));
    }

    private void afterCommit(Runnable action) {
        // Subscribers read the committed snapshot. A rolled-back edit must never reach them.
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { action.run(); }
            });
        } else {
            action.run();
        }
    }

    public void issueChanged(Long projectId, Long issueId, String type) {
        BoardSyncEvent event = BoardSyncEvent.updated(projectId, issueId);
        event.setType(type);
        sendBoardUpdate(projectId, event);
    }

    private void publishBoard(Long projectId, BoardSyncEvent event) {
        try {
            realtimeBridge.broadcast("/topic/board/" + projectId, event);
        } catch (RuntimeException ex) {
            log.warn("Board broadcast failed for project {}, issue {}", projectId, event.getIssueId(), ex);
        }
    }

    /**
     * 广播团队聊天消息
     */
    public void sendTeamChat(Long teamId, ChatEvent event) {
        realtimeBridge.broadcast("/topic/team-chat/" + teamId, event);
        log.debug("WebSocket chat message sent to team {}", teamId);
    }

    /** 当前广播通道类型（`LOCAL` / `REDIS`），给管理端看 */
    public String bridgeName() {
        return realtimeBridge.name();
    }

    /** 广播是否跨实例 */
    public boolean bridgeShared() {
        return realtimeBridge.shared();
    }
}
