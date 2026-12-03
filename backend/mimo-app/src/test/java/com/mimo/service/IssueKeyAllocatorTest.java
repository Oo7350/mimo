package com.mimo.service;

import com.mimo.common.BusinessException;
import com.mimo.entity.Issue;
import com.mimo.mapper.IssueMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DuplicateKeyException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任务编号分配的回归：撞号要重试、次数用尽要给可读的 409。
 *
 * <p>v2.22.14 换了取号方式（序列表原子自增，见 {@code V29}），这里跟着改成"序列表给什么号就用什么号"，
 * 并补两条这一轮量出来的行为：
 * <ul>
 *   <li>死锁（{@code CannotAcquireLockException}）**不**在分配器里重试 —— 事务已被打掉，
 *       重试没意义；它应当原样上抛，由全局异常处理器给"并发冲突，请重试"。</li>
 *   <li>序列表给出非法值（null / 0）时宁可报错，也不发出一串 0 号或重号。</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class IssueKeyAllocatorTest {

    @Mock
    private IssueMapper issueMapper;

    private IssueKeyAllocator allocator() {
        return new IssueKeyAllocator(issueMapper);
    }

    private Issue newIssue() {
        Issue issue = new Issue();
        issue.setProjectId(1L);
        issue.setTitle("示例任务");
        return issue;
    }

    @Test
    void firstAllocationStartsAtOne() {
        when(issueMapper.selectLastInsertId()).thenReturn(1);
        when(issueMapper.insert(any(Issue.class))).thenReturn(1);

        Issue issue = newIssue();
        String key = allocator().insertWithAllocatedKey(issue, "MIMO");

        assertThat(key).isEqualTo("MIMO-1");
        assertThat(issue.getIssueKey()).isEqualTo("MIMO-1");
        verify(issueMapper, times(1)).bumpIssueSeq(1L, "MIMO-");
        verify(issueMapper, times(1)).insert(any(Issue.class));
        // 老路径（MAX+1）不该再被调用：它才是并发下撞死锁的根源
        verify(issueMapper, never()).selectMaxIssueKeySequence(anyLong(), anyString());
    }

    @Test
    void sequenceValueIsUsedAsIs() {
        // 序列表已经用到 41，本次取号拿到 42 —— 新编号必须紧接老编号，不跳号
        when(issueMapper.selectLastInsertId()).thenReturn(42);

        Issue issue = newIssue();
        String key = allocator().insertWithAllocatedKey(issue, "LOAD1");

        assertThat(key).isEqualTo("LOAD1-42");
    }

    @Test
    void duplicateKeyShouldReallocateAndSucceed() {
        // 兜底路径：序列表落后于实际数据（有人绕过接口插了更大的号），第一次撞键，重取即成功
        when(issueMapper.selectLastInsertId()).thenReturn(6, 7);
        when(issueMapper.insert(any(Issue.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'MIMO-6' for key 'uk_issue_key'"))
                .thenReturn(1);

        Issue issue = newIssue();
        String key = allocator().insertWithAllocatedKey(issue, "MIMO");

        assertThat(key).isEqualTo("MIMO-7");
        assertThat(issue.getIssueKey()).isEqualTo("MIMO-7");
        verify(issueMapper, times(2)).bumpIssueSeq(1L, "MIMO-");
        verify(issueMapper, times(2)).insert(any(Issue.class));
    }

    @Test
    void shouldGiveUpWithReadableErrorAfterMaxAttempts() {
        when(issueMapper.selectLastInsertId()).thenReturn(6);
        when(issueMapper.insert(any(Issue.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'MIMO-6' for key 'uk_issue_key'"));

        assertThatThrownBy(() -> allocator().insertWithAllocatedKey(newIssue(), "MIMO"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("任务编号分配冲突");

        verify(issueMapper, times(IssueKeyAllocator.MAX_ATTEMPTS)).insert(any(Issue.class));
    }

    @Test
    void deadlockIsNotRetriedInsideTheSameTransaction() {
        // 死锁 = 事务级回滚：在同一个事务里重试只会撞上"事务已回滚"。
        // 所以它必须原样上抛，交给 GlobalExceptionHandler 变成「并发冲突，请重试」的 409。
        when(issueMapper.selectLastInsertId()).thenReturn(3);
        when(issueMapper.insert(any(Issue.class)))
                .thenThrow(new CannotAcquireLockException("Deadlock found when trying to get lock"));

        assertThatThrownBy(() -> allocator().insertWithAllocatedKey(newIssue(), "MIMO"))
                .isInstanceOf(CannotAcquireLockException.class);

        verify(issueMapper, times(1)).insert(any(Issue.class));
    }

    @Test
    void nonPositiveSequenceIsRejectedInsteadOfEmittingZeroKeys() {
        when(issueMapper.selectLastInsertId()).thenReturn(0);

        assertThatThrownBy(() -> allocator().insertWithAllocatedKey(newIssue(), "MIMO"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("任务编号取值失败");

        verify(issueMapper, never()).insert(any(Issue.class));
    }
}
