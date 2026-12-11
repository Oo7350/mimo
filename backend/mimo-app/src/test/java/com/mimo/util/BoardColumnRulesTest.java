package com.mimo.util;

import com.mimo.entity.BoardColumn;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * v2.22.40（BUG-235）：这条规则是**唯一一处**判"什么算做完"的地方，
 * 别的语言（SQL）想复述它就会走样 —— 所以规则本身必须有尺子。
 *
 * <p>实测的走样版本：模板建的项目列 `is_terminal` 是 NULL，SQL 里写成
 * `(is_terminal IS NULL OR is_terminal = 0)` 就等于把 NULL 当成"没做完"，
 * 而这条规则说的是"NULL 时按列名兜底"，于是「已完成」列上的卡被交接走了。
 */
class BoardColumnRulesTest {

    private BoardColumn col(String name, Integer terminal) {
        BoardColumn c = new BoardColumn();
        c.setName(name);
        c.setIsTerminal(terminal);
        return c;
    }

    @Test
    void 显式标记优先() {
        assertThat(BoardColumnRules.isTerminal(col("已发布", 1))).isTrue();
        // 名字里有"完成"但字段明确写了 0 —— 以字段为准（改名不该改口径，反向同理）
        assertThat(BoardColumnRules.isTerminal(col("已完成但还要验收", 0))).isFalse();
    }

    @Test
    void 字段为空时按列名兜底() {
        assertThat(BoardColumnRules.isTerminal(col("已完成", null))).isTrue();
        assertThat(BoardColumnRules.isTerminal(col("Done", null))).isTrue();
        assertThat(BoardColumnRules.isTerminal(col("已关闭", null))).isTrue();
        assertThat(BoardColumnRules.isTerminal(col("进行中", null))).isFalse();
        assertThat(BoardColumnRules.isTerminal(col("待办", null))).isFalse();
    }

    @Test
    void 空列算非终态() {
        assertThat(BoardColumnRules.isTerminal(null)).isFalse();
        assertThat(BoardColumnRules.isTerminalName(null)).isFalse();
    }
}
