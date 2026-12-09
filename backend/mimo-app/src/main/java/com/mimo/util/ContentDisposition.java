package com.mimo.util;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 下载响应的 {@code Content-Disposition}（v2.22.34 / BUG-224）。
 *
 * <p>来历：附件下载原来直接写
 * {@code "attachment; filename=\"" + 文件名 + "\""}。ASCII 名字看着没问题，但**文件名里有中文时
 * 整个头会被容器丢掉** —— 实测同一个接口：
 *
 * <pre>
 *   ascii-probe.txt   → content-disposition: attachment; filename="ascii-probe.txt"
 *   需求文档-中文名.txt → （响应里根本没有 content-disposition）
 * </pre>
 *
 * <p>HTTP 头只能放 ISO-8859-1，中文直接塞进去是非法值，Tomcat 会把它抹掉。前端的
 * {@code filename*.match} 拿不到东西，就退回 {@code || "file"} —— 用户下到一个**名叫 {@code file}、
 * 没有扩展名**的文件，双击打不开。文件明明有名字，只是响应里没说。
 *
 * <p>按 RFC 6266 / RFC 5987 同时给两份：{@code filename=} 放 ASCII 兜底（给老客户端），
 * {@code filename*=UTF-8''} 放百分号编码的真名（现代浏览器优先用它）。
 */
public final class ContentDisposition {

    private ContentDisposition() {
    }

    /** 生成 {@code attachment; filename="<ascii 兜底>"; filename*=UTF-8''<百分号编码的真名>}。 */
    public static String attachment(String fileName) {
        String name = (fileName == null || fileName.isBlank()) ? "download" : fileName;
        String encoded;
        try {
            // URLEncoder 会把空格变成 '+'，在 RFC 5987 里要用 %20
            encoded = URLEncoder.encode(name, StandardCharsets.UTF_8.name()).replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            encoded = name;
        }
        // 兜底名：非可打印 ASCII 一律换掉，头里绝不能再出现非法字节（否则整个头又会被丢掉）
        String ascii = name.replaceAll("[^\\x20-\\x7E]", "_").replace("\"", "'").replace("\\", "_");
        return "attachment; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded;
    }
}
