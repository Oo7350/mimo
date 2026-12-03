package com.mimo.util;

import com.mimo.entity.BoardColumn;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 终态判定的三条硬规矩（v2.22.13，BUG-171）。
 *
 * <p>以前"这一列是不是完成列"看列名里有没有「完成/done/关闭/closed」，带来两个说不通的后果：
 * 改个名字就改了完成率与验收门禁；多终态（「已完成」与「已上线」并列）根本做不到。
 * 现在判定看列上的 {@code is_terminal}，列名只在"没标记"时兜底。这里把三条钉死：
 * <ol>
 *   <li>显式标记优先于列名（叫「已上线」也能是终态）</li>
 *   <li>显式标记也能反过来压住列名（名字含「完成」也可以是非终态）</li>
 *   <li>没标记才看列名（老数据/别处刚插进来的行不许判错）</li>
 * </ol>
 */
class BoardColumnRulesTest {

    @Test
    void explicitTerminalWinsEvenWhenNameLooksLikeANormalColumn() {
        BoardColumn column = column("已上线", 1);

        // 名字里没有「完成」二字，但它是终态列 —— 多终态正是靠这一条
        assertThat(BoardColumnRules.isTerminal(column)).isTrue();
    }

    @Test
    void explicitNonTerminalWinsEvenWhenNameContainsDone() {
        BoardColumn column = column("已完成（草稿复核）", 0);

        // 改过名/特意排除的列：名字像完成，但人家说了不算
        assertThat(BoardColumnRules.isTerminal(column)).isFalse();
    }

    @Test
    void withoutFlagItFallsBackToTheOldNameRule() {
        assertThat(BoardColumnRules.isTerminal(column("已完成", null))).isTrue();
        assertThat(BoardColumnRules.isTerminal(column("Done", null))).isTrue();
        assertThat(BoardColumnRules.isTerminal(column("已关闭", null))).isTrue();
        assertThat(BoardColumnRules.isTerminal(column("进行中", null))).isFalse();
    }

    @Test
    void nullColumnIsNeverTerminal() {
        assertThat(BoardColumnRules.isTerminal(null)).isFalse();
    }

    @Test
    void nameRuleItselfStillUnderstandsTheOldFourWords() {
        // 兜底规则本身就是迁移脚本用的那套，别在这轮悄悄改掉它
        assertThat(BoardColumnRules.isTerminalName("完成")).isTrue();
        assertThat(BoardColumnRules.isTerminalName("closed")).isTrue();
        assertThat(BoardColumnRules.isTerminalName("待办")).isFalse();
        assertThat(BoardColumnRules.isTerminalName(null)).isFalse();
    }

    private BoardColumn column(String name, Integer terminal) {
        BoardColumn column = new BoardColumn();
        column.setName(name);
        column.setIsTerminal(terminal);
        return column;
    }
}
