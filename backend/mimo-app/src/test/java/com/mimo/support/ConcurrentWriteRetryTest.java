package com.mimo.support;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DeadlockLoserDataAccessException;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 并发重试的三条硬规矩：撞上就重来、只重来有限次、别的错不许重来。
 *
 * <p>真问题在事务边界上（见 {@link ConcurrentWriteRetry} 类注释）：死锁会让 InnoDB 回滚整个事务，
 * 所以在同一事务里"再试一次"是假的。这里用一个计数的 Supplier 模拟
 * "第一次撞死锁、第二次成功"，钉住"确实重开了"这件事。
 */
class ConcurrentWriteRetryTest {

    private static DeadlockLoserDataAccessException deadlock() {
        return new DeadlockLoserDataAccessException("Deadlock found when trying to get lock", null);
    }

    @Test
    void retriesOnceAndReturnsTheSecondResult() {
        AtomicInteger calls = new AtomicInteger();
        Supplier<String> action = () -> {
            if (calls.incrementAndGet() == 1) {
                throw deadlock();
            }
            return "ok";
        };

        String result = ConcurrentWriteRetry.call("测试写", action);

        assertThat(result).isEqualTo("ok");
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void givesUpAfterTheAttemptLimitAndRethrowsAsRetryableConflict() {
        AtomicInteger calls = new AtomicInteger();
        Supplier<String> action = () -> {
            calls.incrementAndGet();
            throw deadlock();
        };

        assertThatThrownBy(() -> ConcurrentWriteRetry.call("测试写", 3, action))
                .isInstanceOf(DeadlockLoserDataAccessException.class);
        // 只试 3 次就放弃：无限重试会把线程池占死，也掩盖"这不是偶发"的事实
        assertThat(calls.get()).isEqualTo(3);
    }

    @Test
    void ordinaryFailureIsNotRetried() {
        AtomicInteger calls = new AtomicInteger();
        Supplier<String> action = () -> {
            calls.incrementAndGet();
            throw new IllegalArgumentException("列不属于这个项目");
        };

        assertThatThrownBy(() -> ConcurrentWriteRetry.call("测试写", action))
                .isInstanceOf(IllegalArgumentException.class);
        // 重试救不了业务错误，重试只会把同一个错重复三次
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void voidVariantAlsoRetries() {
        AtomicInteger calls = new AtomicInteger();
        ConcurrentWriteRetry.run("测试写", () -> {
            if (calls.incrementAndGet() == 1) {
                throw deadlock();
            }
        });

        assertThat(calls.get()).isEqualTo(2);
    }
}
