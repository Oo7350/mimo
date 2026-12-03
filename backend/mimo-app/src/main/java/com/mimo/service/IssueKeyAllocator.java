package com.mimo.service;

import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.entity.Issue;
import com.mimo.mapper.IssueMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * 任务编号（issue_key）分配器。
 *
 * <p><b>v2.22.14 起取号方式换了，原因是真的量出来的</b>（并发探针 {@code e2e/perf-concurrent.mjs}）：
 * 20 个请求同时在同一项目建卡，只有 7 个成功，13 个拿到 500「服务器内部错误」。日志里两种根因：
 *
 * <ol>
 *   <li>{@code Duplicate entry 'LOAD1-105' for key 'issues.uk_issue_key'} —— 老办法是
 *       「项目内当前最大值 + 1」，同一瞬间 20 个请求算出的是同一个候选号。</li>
 *   <li>{@code Deadlock found when trying to get lock} —— 比撞号更糟：一群事务同时往
 *       {@code uk_issue_key} 这**一个**唯一键上插，重复键检查要拿同一段间隙锁，互等成环，
 *       InnoDB 挑一个牺牲。而这里只 catch 了 {@code DataIntegrityViolationException}（重复键），
 *       死锁是 {@code ConcurrencyFailureException} 的子类，漏到全局异常处理器 → 用户看见 500。</li>
 * </ol>
 *
 * <p>现在的取号走 {@code issue_key_sequences}（迁移 {@code V29}）：对一行做原子自增，
 * 每个请求拿到的一定是不同的号，没有"一群人抢同一个键"这回事
 * （细节见 {@link IssueMapper#bumpIssueSeq}）。
 *
 * <p>撞键重试仍然保留，但降级成兜底：序列表被手工改坏、或者有人绕过接口直接往库里插了更大的号时，
 * 取到的号会撞上已有键——这时候撞一次、重新取一次就能接上，不必让用户看见错误。
 * 次数用尽才报可读的 409，而不是 500。
 *
 * <p>**死锁故意不在这里重试**：死锁是**事务级**回滚，当前事务已经被 InnoDB 打掉了，
 * 在同一个事务里再插一次只会撞上"事务已回滚"。要让死锁可重试得把重试放到事务外面
 * （重开事务）。这一层由 {@code GlobalExceptionHandler} 兜成可读的 409「并发冲突，请重试」，
 * 不给用户看 500，也不假装成功。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class IssueKeyAllocator {

    /** 并发抢号的最大尝试次数（含首次） */
    static final int MAX_ATTEMPTS = 5;

    private final IssueMapper issueMapper;

    /**
     * 分配编号并插入 issue。成功返回最终编号；连续冲突时抛 {@link BusinessException}（409）。
     *
     * @param issue      待插入的任务（其余字段需已填充，projectId 必填）
     * @param projectKey 项目 Key（不含尾部连字符）
     * @return 最终写入的 issueKey
     */
    public String insertWithAllocatedKey(Issue issue, String projectKey) {
        String prefix = projectKey + "-";
        DataIntegrityViolationException lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            String key = prefix + takeSequence(issue.getProjectId(), prefix);
            issue.setIssueKey(key);
            // 上一次失败可能留下自增主键，清掉避免 MyBatis-Plus 走 update
            issue.setId(null);
            try {
                issueMapper.insert(issue);
                if (attempt > 1) {
                    log.info("任务编号重试成功: projectId={}, key={}, attempt={}",
                            issue.getProjectId(), key, attempt);
                }
                return key;
            } catch (DataIntegrityViolationException e) {
                // 兜底路径：序列表落在这个号后面（被绕过接口写过更大的号，或序列表被手工改过）
                lastError = e;
                log.warn("任务编号撞到已有键，重新取号: projectId={}, key={}, attempt={}",
                        issue.getProjectId(), key, attempt);
            }
        }
        log.error("任务编号连续 {} 次冲突，放弃: projectId={}", MAX_ATTEMPTS, issue.getProjectId(), lastError);
        throw new BusinessException(ResultCode.CONFLICT, "任务编号分配冲突，请稍后重试");
    }

    /**
     * 从序列表取一个号。
     *
     * <p>序列表还没这一行时（项目刚建、或老项目在迁移前没有工作项），{@code bumpIssueSeq}
     * 会插入第一行并给出 1 —— 和升级前「项目里没有任何工作项 → 第一个号是 1」一致。
     */
    private int takeSequence(Long projectId, String prefix) {
        issueMapper.bumpIssueSeq(projectId, prefix);
        Integer seq = issueMapper.selectLastInsertId();
        if (seq == null || seq <= 0) {
            // 理论上到不了这里（LAST_INSERT_ID 一定被上面的 upsert 设置过）；
            // 真到了说明序列表结构被人动过，宁可报错也不发出一串 0 号/重号。
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "任务编号取值失败，请稍后重试");
        }
        return seq;
    }
}
