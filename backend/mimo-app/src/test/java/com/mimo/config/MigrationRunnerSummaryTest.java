package com.mimo.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 迁移收尾日志的回归闸门（BUG-138）。
 *
 * 背景：v2.22.4 把 CI 的就绪判定改成等 {@code [MigrationRunner] 全部迁移完成}（BUG-134）。
 * 结果恢复本机环境时发现：MySQL 根本没起来、25 个脚本**全部失败**、上面 462 行
 * {@code Communications link failure}，收尾照样打"全部迁移完成: 25 个脚本"——
 * 一个能直接骗过人眼的假信号。CI 不会误判（它还要登录能过），但人看日志会。
 *
 * 所以把这条钉住：**成功才允许说"全部迁移完成"，有失败必须把失败数摆出来。**
 * CI 的 grep 认的是"全部迁移完成"这个前缀，失败时的文案不能包含它。
 */
@DisplayName("迁移收尾日志：失败不能说成完成")
class MigrationRunnerSummaryTest {

    @Test
    void rejectsDatabaseSwitchBeforeExecutingScript() {
        for (String sql : new String[]{"USE `mimo`;", " -- note\n /* test */ # note\n uSe other;",
                "\uFEFFuse`other`;"}) {
            assertThatThrownBy(() -> MigrationRunner.checkDatabaseScope(sql))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("USE");
        }
        MigrationRunner.checkDatabaseScope("INSERT INTO users(username) VALUES ('use');");
    }

    @Test
    @DisplayName("全部成功时说「全部迁移完成: N 个脚本」")
    void reportsSuccess() {
        assertThat(MigrationRunner.summary(25, 0, 0)).isEqualTo("全部迁移完成: 25 个脚本");
    }

    @Test
    @DisplayName("有失败时必须报失败数，且不能出现「全部迁移完成」")
    void reportsFailures() {
        String msg = MigrationRunner.summary(25, 25, 0);
        assertThat(msg).contains("有 25 个脚本失败").contains("别当成就绪");
        assertThat(msg).doesNotContain("全部迁移完成");
    }

    @Test
    @DisplayName("部分失败也算失败（3/25 失败不能说成完成）")
    void partialFailureIsStillFailure() {
        String msg = MigrationRunner.summary(25, 3, 0);
        assertThat(msg).contains("有 3 个脚本失败").contains("共 25 个");
        assertThat(msg).doesNotContain("全部迁移完成");
    }

    @Test
    @DisplayName("只有语句级失败也不能说成完成（BUG-154：V2 每次启动 failed=2，收尾却报全部完成）")
    void statementLevelFailureIsStillFailure() {
        String msg = MigrationRunner.summary(31, 0, 2);
        assertThat(msg).contains("2 条语句失败").contains("共 31 个");
        assertThat(msg).doesNotContain("全部迁移完成");
    }

    @Test
    @DisplayName("脚本级和语句级同时失败时两个数字都要在句子里")
    void bothLevelsAreReported() {
        String msg = MigrationRunner.summary(31, 1, 4);
        assertThat(msg).contains("1 个脚本失败").contains("4 条语句失败");
        assertThat(msg).doesNotContain("全部迁移完成");
    }
}
