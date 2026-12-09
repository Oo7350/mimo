package com.mimo.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * CSV 公式注入防护（v2.22.33 / BUG-219）。
 *
 * <p>真实复现见类注释里那道实测：四张标题以 `= + - @` 开头的卡导出后原样落进 CSV。
 * 这里把"该转义的都转义、不该动的都不动"钉成断言，免得以后有人把 {@code neutralize} 删了。
 */
class CsvSafeTest {

    @Test
    @DisplayName("四个公式前缀全部被中和（前面加单引号）")
    void neutralizesFormulaPrefixes() {
        assertEquals("\"'=1+1\"", CsvSafe.quote("=1+1"));
        assertEquals("\"'@SUM(1+1)\"", CsvSafe.quote("@SUM(1+1)"));
        assertEquals("\"'+86\"", CsvSafe.quote("+86"));
        assertEquals("\"'-2+3\"", CsvSafe.quote("-2+3"));
    }

    @Test
    @DisplayName("制表符与回车开头也要中和（Excel 会忽略前导空白再当公式解释）")
    void neutralizesLeadingWhitespacePrefixes() {
        assertEquals("\"'\t=1+1\"", CsvSafe.quote("\t=1+1"));
        assertEquals("\"'\r=1+1\"", CsvSafe.quote("\r=1+1"));
    }

    @Test
    @DisplayName("普通标题一个字都不改（别把中文、空格、数字动了）")
    void leavesNormalTextAlone() {
        assertEquals("\"修复登录页闪退\"", CsvSafe.quote("修复登录页闪退"));
        assertEquals("\" 前后有空格 \"", CsvSafe.quote(" 前后有空格 "));
        assertEquals("\"DEMO-939\"", CsvSafe.quote("DEMO-939"));
        // 前缀不是首字符就没事：`1+1` 顶多是文本，不会被当公式
        assertEquals("\"1+1\"", CsvSafe.quote("1+1"));
        assertEquals("\"a=b\"", CsvSafe.quote("a=b"));
    }

    @Test
    @DisplayName("引号按 RFC 4180 双写（和公式防护互不影响）")
    void doublesInnerQuotes() {
        assertEquals("\"他说\"\"你好\"\"\"", CsvSafe.quote("他说\"你好\""));
        // 公式 + 引号同时出现：先中和再双写，顺序不能反
        assertEquals("\"'=\"\"x\"\"\"", CsvSafe.quote("=\"x\""));
    }

    @Test
    @DisplayName("null 与空串：null 给空单元格，空串给一对引号")
    void handlesNullAndEmpty() {
        assertEquals("", CsvSafe.quote(null));
        assertEquals("\"\"", CsvSafe.quote(""));
        assertEquals(null, CsvSafe.neutralize(null));
        assertEquals("", CsvSafe.neutralize(""));
    }
}
