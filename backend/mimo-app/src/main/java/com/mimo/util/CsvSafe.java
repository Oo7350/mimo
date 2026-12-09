package com.mimo.util;

/**
 * CSV 单元格转义（RFC 4180 引号规则 + 公式注入防护）。
 *
 * <p>来历（v2.22.33 / BUG-219）：导出 CSV 一直只是"加引号 + 双写内部引号"，没管**以公式开头**的值。
 * 实测在演示项目里建四张卡，标题分别叫 {@code =1+1}、{@code @SUM(1+1)}、{@code +86}、{@code -2+3}，
 * 导出后四个单元格原样落进文件：
 *
 * <pre>
 * 12693,"DEMO-939","=1+1注入自检","TASK",...
 * </pre>
 *
 * 用 Excel / WPS 打开这份 CSV，这几格会被**当公式执行**（{@code =1+1} 变成 2）；
 * 换成 {@code =cmd|'/c calc'!A1} 这种就是 DDE 命令执行。标题是成员自己填的，所以这是
 * "别人一打开导出文件就中招"的路径，不是本机问题。
 *
 * <p>做法：首字符是 {@code = + - @} 或制表符/回车时，前面加一个半角单引号。
 * Excel / WPS / LibreOffice 都会把 {@code '} 开头的单元格当纯文本（且不显示这个引号），
 * 而 CSV 原文仍然可读——这是"不改变数据、只取消解释"的最小改动。
 *
 * <p>为什么不用 {@code ="..."} 包裹：那样 Excel 显示正常，但其它工具（pandas、数据库导入、
 * 纯文本查看）会看到一个字面量 {@code =}，等于换了个地方说谎。
 */
public final class CsvSafe {

    private CsvSafe() {
    }

    /** 一个完整的 CSV 单元格：加引号、内部引号双写、并中和公式前缀。 */
    public static String quote(String value) {
        if (value == null) {
            return "";
        }
        return "\"" + neutralize(value).replace("\"", "\"\"") + "\"";
    }

    /**
     * 公式注入中和：首字符是 {@code = + - @}、制表符或回车时，前置一个单引号。
     * 其它情况原样返回（不加任何东西，避免"为了安全把数据改了"）。
     */
    public static String neutralize(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@'
                || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }
}
