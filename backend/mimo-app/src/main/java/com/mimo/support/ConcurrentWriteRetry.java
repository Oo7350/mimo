package com.mimo.support;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * 把"撞上并发失败就重试"这件事写成一处，别每个 Controller 各抄一遍。
 *
 * <p><b>为什么必须放在事务外面</b>：{@link ConcurrencyFailureException} 里最主要的两种
 * （死锁 {@code DeadlockLoserDataAccessException}、锁等待超时）都是 **InnoDB 回滚了整个事务**。
 * 在 {@code @Transactional} 的方法**里面**重试只会撞上"事务已回滚"，看起来重试了其实每次都在报同一个错。
 * 所以调用点必须是一个已经结束的事务边界——Controller 层正好是，它自己不开事务，
 * 每轮调用都会经 Spring 代理**新开**一个事务。
 *
 * <p><b>量出来的出处</b>（v2.22.14，探针 {@code e2e/perf-concurrent.mjs}）：
 * <ul>
 *   <li>移动卡片：同一列被多人同时插队时，锁顺序天然会绕成环（T1 挪到 B、T2 挪到 A），
 *       20 并发里 1~2 个死锁（BUG-176）；</li>
 *   <li>并发建卡：项目在序列表里还没有那一行时，一群 {@code INSERT ... ON DUPLICATE KEY UPDATE}
 *       挤在同一个"还不存在的唯一键"上，间隙锁互等（BUG-178）——
 *       第二轮就不会再撞，因为行已经被第一个成功的请求建出来了。</li>
 * </ul>
 *
 * <p><b>为什么是 3 次、并且要抖</b>：两个请求同时撞上之后如果立刻重试，它们往往在同一微秒再次相遇，
 * 等于把冲突重放一遍。抖动 10~30ms 把这一批错开，实测第二轮必过。
 * 三次都失败说明不是"偶发"（例如真的有人长事务占着锁），这时候如实抛 409 让人重试，
 * 比无限重试把线程池占死更诚实。
 */
@Slf4j
public final class ConcurrentWriteRetry {

    /** 默认尝试次数（含首次）。 */
    public static final int DEFAULT_ATTEMPTS = 3;

    private ConcurrentWriteRetry() {
    }

    /**
     * 执行一次"可能撞并发"的写操作，撞上就重开会话重试。
     *
     * @param what   日志里怎么称呼这件事（例如"移动卡片"），只用于排查
     * @param action 真正干活的动作；**必须**是跨事务边界调用的（见类注释）
     * @return 动作的返回值
     */
    public static <T> T call(String what, Supplier<T> action) {
        return call(what, DEFAULT_ATTEMPTS, action);
    }

    public static <T> T call(String what, int maxAttempts, Supplier<T> action) {
        for (int attempt = 1; ; attempt++) {
            try {
                return action.get();
            } catch (ConcurrencyFailureException e) {
                if (attempt >= maxAttempts) {
                    log.warn("{}连续 {} 次撞上并发失败，交给上层如实告诉用户重试: {}",
                            what, maxAttempts, e.getClass().getSimpleName());
                    throw e;
                }
                log.info("{}撞上并发失败（第 {} 次），抖一下重试: {}", what, attempt, e.getClass().getSimpleName());
                sleepBriefly(attempt);
            }
        }
    }

    /** void 版本，省得调用点写 {@code () -> { ...; return null; }}。 */
    public static void run(String what, Runnable action) {
        call(what, DEFAULT_ATTEMPTS, () -> {
            action.run();
            return null;
        });
    }

    private static void sleepBriefly(int attempt) {
        try {
            Thread.sleep(10L * attempt + ThreadLocalRandom.current().nextInt(20));
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("重试等待被中断", ie);
        }
    }
}
