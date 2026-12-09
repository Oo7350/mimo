package com.mimo.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 下载文件名（v2.22.34 / BUG-224）。
 *
 * <p>重点不是"拼得好看"，而是**头里不能出现非法字节** —— 一旦出现，容器会把整个
 * {@code Content-Disposition} 抹掉，前端只能退回 {@code "file"}（没有扩展名）。
 * 所以要同时钉住：ASCII 兜底名 + {@code filename*} 百分号编码。
 */
class ContentDispositionTest {

    @Test
    @DisplayName("纯 ASCII 名：兜底名和 filename* 都是原名")
    void asciiName() {
        String v = ContentDisposition.attachment("report.txt");
        assertTrue(v.startsWith("attachment; "), v);
        assertTrue(v.contains("filename=\"report.txt\""), v);
        assertTrue(v.contains("filename*=UTF-8''report.txt"), v);
    }

    @Test
    @DisplayName("中文名：兜底名里不许留中文（否则整个头会被丢掉），filename* 里是百分号编码")
    void chineseName() {
        String v = ContentDisposition.attachment("需求文档-中文名.txt");
        // 头值必须是纯 ASCII —— 出现非 ASCII 就等于把整个头交给容器去丢
        for (char c : v.toCharArray()) {
            assertTrue(c >= 0x20 && c < 0x7F, "头里有非 ASCII 字符：" + c);
        }
        assertTrue(v.contains("filename*=UTF-8''%E9%9C%80%E6%B1%82%E6%96%87%E6%A1%A3"), v);
        assertTrue(v.contains(".txt"), "扩展名要在兜底名里保留下来");
    }

    @Test
    @DisplayName("双引号和反斜杠：不能把 filename= 那个字段提前截断")
    void quotesAndBackslash() {
        String v = ContentDisposition.attachment("a\"b\\c.txt");
        assertFalse(v.contains("\"a\"b"), "双引号必须被替换，否则 filename 字段会被截断");
        assertTrue(v.contains("filename=\"a'b_c.txt\""), v);
    }

    @Test
    @DisplayName("空格：filename* 里必须是 %20，不能是 +")
    void spaceEncoding() {
        String v = ContentDisposition.attachment("a b.txt");
        assertTrue(v.contains("filename*=UTF-8''a%20b.txt"), v);
        assertFalse(v.contains("a+b.txt"), "URLEncoder 的 '+' 在 RFC 5987 里不合法");
    }

    @Test
    @DisplayName("空名/null：给个兜底名，绝不产出非法头")
    void blankName() {
        assertEquals("attachment; filename=\"download\"; filename*=UTF-8''download",
                ContentDisposition.attachment(null));
        assertEquals("attachment; filename=\"download\"; filename*=UTF-8''download",
                ContentDisposition.attachment("  "));
    }
}
