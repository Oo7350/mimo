package com.mimo.util;

import com.mimo.entity.BoardColumn;

/**
 * 看板列的语义判定 —— **只有这一处**。
 *
 * <p>为什么单独抽出来：看板给"能不能把卡片拖进完成列""验收门禁""趋势统计"用同一个判断，
 * 以前这个判断写在 {@code BoardService#isTerminalColumn} 里，别处要用只能再抄一遍
 * （抄出来就会不一致，和 BUG-115/117 是同一类毛病）。</p>
 *
 * <p><b>v2.22.13 起判定依据是列上的 {@code is_terminal} 字段，不再猜列名</b>（BUG-171）：
 * 以前只要列名里含 完成 / done / 关闭 / closed 就算终态，于是
 * 把「已完成」改名叫「已发布」——历史卡片第二天起就不算完成了，燃尽图当天断崖；
 * 反过来「待办」被改成「待办完成确认」，卡片一拖进去就变 DONE 并触发验收门禁。
 * 改个名字不该改口径。</p>
 *
 * <p>多终态：可以有多列同时是终态（例如「已完成」与「已上线」并列）。
 * 统计口径就一句——**凡终态列都计入完成**；要区分是哪一种终态，看卡片落在哪一列
 * （工作项详情、看板、报表都带着列名）。</p>
 */
public final class BoardColumnRules {

    private BoardColumnRules() {
    }

    /**
     * 这一列是不是"终态 / 完成"列（拖进去就算做完）。
     *
     * <p>优先看显式标记；{@code is_terminal} 为 null 时才退回列名推断——那是给
     * "还没被迁移填过 / 别处刚插进来的新行"兜底的，正常数据在库里都有 0 或 1。</p>
     */
    public static boolean isTerminal(BoardColumn column) {
        if (column == null) return false;
        Integer flag = column.getIsTerminal();
        if (flag != null) return flag == 1;
        return isTerminalName(column.getName());
    }

    /**
     * 按列名推断（**兜底专用**）。
     *
     * <p>V28 迁移用同一套规则回填老数据，所以升级当天口径不变；新代码请用
     * {@link #isTerminal(BoardColumn)}，别再拿名字当依据。</p>
     */
    public static boolean isTerminalName(String columnName) {
        if (columnName == null) return false;
        String name = columnName.toLowerCase();
        return name.contains("完成") || name.contains("done")
                || name.contains("关闭") || name.contains("closed");
    }
}
