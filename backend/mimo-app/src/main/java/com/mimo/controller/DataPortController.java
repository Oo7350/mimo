package com.mimo.controller;

import com.mimo.common.AuditLog;
import com.mimo.common.BusinessException;
import com.mimo.common.Result;
import com.mimo.common.ResultCode;
import com.mimo.dto.IssueDTO;
import com.mimo.entity.Issue;
import com.mimo.mapper.IssueMapper;
import com.mimo.service.IssueService;
import com.mimo.service.ProjectAccessService;
import com.mimo.util.CsvSafe;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据导入导出端点（v2.13.4）
 * <p>
 * 导出：
 * - GET  /api/data-port/issues/export?projectId=1&format=xlsx  导出 Excel
 * - GET  /api/data-port/issues/export?projectId=1&format=csv   导出 CSV
 * - GET  /api/data-port/issues/export?projectId=1&format=json  导出 JSON
 * <p>
 * 导入：
 * - POST /api/data-port/issues/import?projectId=1  上传 Excel/CSV，批量创建任务
 */
@RestController
@RequestMapping("/api/data-port")
@RequiredArgsConstructor
@Slf4j
public class DataPortController {

    private final IssueMapper issueMapper;
    private final IssueService issueService;
    private final ProjectAccessService projectAccessService;
    /** 用 Spring 容器里那份（带 JavaTimeModule），不要自己 new —— 见 exportJson 的注释 */
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    // ===== 导出 =====

    @GetMapping("/issues/export")
    @AuditLog(targetType = "'PROJECT'", targetId = "#projectId", action = "'EXPORT'", detail = "'导出任务列表 format=' + #format")
    public void exportIssues(
            @RequestParam Long projectId,
            @RequestParam(defaultValue = "xlsx") String format,
            HttpServletResponse response,
            Authentication auth) throws Exception {

        // 权限：项目成员可导出
        assertProjectMember(projectId, getLongPrincipal(auth));

        List<Issue> issues = issueMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Issue>()
                        .eq(Issue::getProjectId, projectId)
                        .orderByDesc(Issue::getCreatedAt));

        String filename = "issues-" + LocalDate.now() + "." + format.toLowerCase();
        response.setHeader("Content-Disposition",
                "attachment; filename*=UTF-8''" + URLEncoder.encode(filename, StandardCharsets.UTF_8.name()));

        switch (format.toLowerCase()) {
            case "csv" -> exportCsv(issues, response);
            case "json" -> exportJson(issues, response);
            default -> exportXlsx(issues, response);
        }
    }

    private void exportXlsx(List<Issue> issues, HttpServletResponse response) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        try (Workbook wb = new XSSFWorkbook(); OutputStream out = response.getOutputStream()) {
            Sheet sheet = wb.createSheet("Issues");
            String[] headers = {"ID", "Key", "标题", "类型", "优先级", "状态", "指派人ID", "SprintID", "截止日期", "故事点", "严重性", "创建时间"};
            Row hr = sheet.createRow(0);
            CellStyle headStyle = wb.createCellStyle();
            Font font = wb.createFont();
            font.setBold(true);
            headStyle.setFont(font);
            for (int i = 0; i < headers.length; i++) {
                Cell c = hr.createCell(i);
                c.setCellValue(headers[i]);
                c.setCellStyle(headStyle);
            }
            for (int i = 0; i < issues.size(); i++) {
                Issue it = issues.get(i);
                Row r = sheet.createRow(i + 1);
                r.createCell(0).setCellValue(it.getId() == null ? 0 : it.getId());
                r.createCell(1).setCellValue(s(it.getIssueKey()));
                r.createCell(2).setCellValue(s(it.getTitle()));
                r.createCell(3).setCellValue(s(it.getType()));
                r.createCell(4).setCellValue(s(it.getPriority()));
                r.createCell(5).setCellValue(s(it.getStatus()));
                r.createCell(6).setCellValue(it.getAssigneeId() == null ? "" : String.valueOf(it.getAssigneeId()));
                r.createCell(7).setCellValue(it.getSprintId() == null ? "" : String.valueOf(it.getSprintId()));
                r.createCell(8).setCellValue(it.getDueDate() == null ? "" : it.getDueDate().format(DATE_FMT));
                r.createCell(9).setCellValue(it.getStoryPoints() == null ? "" : String.valueOf(it.getStoryPoints()));
                r.createCell(10).setCellValue(s(it.getSeverity()));
                r.createCell(11).setCellValue(it.getCreatedAt() == null ? "" : it.getCreatedAt().toString());
            }
            for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
            wb.write(out);
        }
    }

    private void exportCsv(List<Issue> issues, HttpServletResponse response) throws Exception {
        response.setContentType("text/csv;charset=utf-8");
        try (PrintWriter w = response.getWriter()) {
            w.write("\uFEFF"); // UTF-8 BOM
            w.println("ID,Key,标题,类型,优先级,状态,指派人ID,SprintID,截止日期,故事点,严重性,创建时间");
            for (Issue it : issues) {
                w.printf("%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s%n",
                        n(it.getId()), q(it.getIssueKey()), q(it.getTitle()),
                        q(it.getType()), q(it.getPriority()), q(it.getStatus()),
                        n(it.getAssigneeId()), n(it.getSprintId()),
                        it.getDueDate() == null ? "" : it.getDueDate().format(DATE_FMT),
                        n(it.getStoryPoints()),
                        q(it.getSeverity()),
                        it.getCreatedAt() == null ? "" : it.getCreatedAt().toString());
            }
            w.flush();
        }
    }

    /**
     * JSON 导出。
     *
     * <p>v2.22.34 / BUG-222：这里原来 {@code new ObjectMapper()} 自己造了一个 —— 没有 JavaTimeModule，
     * 编到第一个 {@code createdAt}（LocalDateTime）就抛
     * {@code InvalidDefinitionException: Java 8 date/time type java.time.LocalDateTime not supported by default}。
     * 更糟的是**它当时正在往响应流里写**：响应头已经 200 提交了，异常只能把流掐断，
     * 于是用户拿到一个 200、Content-Length 正确、内容是**半截 JSON** 的文件
     * （实测 1001 字节，停在 {@code "createdAt"} 后面）。
     *
     * <p>两处都改了：
     * <ol>
     *   <li>用容器里那份带 JavaTimeModule 的 ObjectMapper；</li>
     *   <li>**先把字节序列化完，再写响应**：序列化失败时一个字节都还没发出去，
     *       异常处理器还能回一个诚实的 4xx/5xx，而不是半截文件配 200。</li>
     * </ol>
     */
    private void exportJson(List<Issue> issues, HttpServletResponse response) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("total", issues.size());
        body.put("exportedAt", java.time.LocalDateTime.now().toString());
        body.put("issues", issues);
        byte[] bytes = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(body);
        response.setContentType("application/json;charset=utf-8");
        response.setContentLength(bytes.length);
        try (OutputStream out = response.getOutputStream()) {
            out.write(bytes);
            out.flush();
        }
    }

    // ===== 导入 =====

    @PostMapping("/issues/import")
    @AuditLog(targetType = "'PROJECT'", targetId = "#projectId", action = "'IMPORT'", detail = "'批量导入任务'")
    public Result<Map<String, Object>> importIssues(
            @RequestParam Long projectId,
            @RequestParam("file") MultipartFile file,
            Authentication auth) throws Exception {

        assertProjectMember(projectId, getLongPrincipal(auth));
        Long reporterId = getLongPrincipal(auth);
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "文件为空");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        List<String[]> rows;
        if (name.endsWith(".csv")) {
            rows = parseCsv(file);
        } else if (name.endsWith(".xlsx") || name.endsWith(".xls")) {
            rows = parseXlsx(file);
        } else {
            throw new BusinessException(ResultCode.BAD_REQUEST, "仅支持 .xlsx / .csv 文件");
        }

        if (rows.isEmpty()) throw new BusinessException(ResultCode.BAD_REQUEST, "文件无数据");

        // 第一行作为表头，按列名匹配
        String[] headers = rows.get(0);
        Map<String, Integer> colMap = new HashMap<>();
        for (int i = 0; i < headers.length; i++) {
            colMap.put(headers[i].trim().toLowerCase(), i);
        }

        int success = 0, failed = 0;
        List<String> errors = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            String[] row = rows.get(r);
            try {
                IssueDTO.CreateRequest req = new IssueDTO.CreateRequest();
                req.setProjectId(projectId);
                req.setTitle(col(row, colMap, "标题"));
                if (req.getTitle() == null || req.getTitle().trim().isEmpty()) {
                    failed++;
                    errors.add("行" + (r + 1) + "：标题为空");
                    continue;
                }
                String typeRaw = col(row, colMap, "类型");
                req.setType(typeRaw == null ? "TASK" : typeRaw);
                String priRaw = col(row, colMap, "优先级");
                req.setPriority(priRaw == null ? "MEDIUM" : priRaw);
                String assigneeStr = col(row, colMap, "指派人id");
                if (assigneeStr != null && !assigneeStr.isEmpty()) {
                    try { req.setAssigneeId(Long.parseLong(assigneeStr.trim())); }
                    catch (NumberFormatException e) { /* ignore */ }
                }
                String dueStr = col(row, colMap, "截止日期");
                if (dueStr != null && !dueStr.isEmpty()) {
                    try { req.setDueDate(LocalDate.parse(dueStr.trim(), DATE_FMT)); }
                    catch (Exception e) { /* ignore */ }
                }
                String spStr = col(row, colMap, "故事点");
                if (spStr != null && !spStr.isEmpty()) {
                    try { req.setStoryPoints(Integer.parseInt(spStr.trim())); }
                    catch (Exception e) { /* ignore */ }
                }
                req.setSeverity(col(row, colMap, "严重性"));
                issueService.create(req, reporterId);
                success++;
            } catch (Exception e) {
                failed++;
                errors.add("行" + (r + 1) + "：" + e.getMessage());
                if (errors.size() > 50) { errors.add("...（更多错误已省略）"); break; }
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("total", rows.size() - 1);
        result.put("success", success);
        result.put("failed", failed);
        result.put("errors", errors);
        return Result.success(result);
    }

    private List<String[]> parseCsv(MultipartFile file) throws Exception {
        List<String[]> out = new ArrayList<>();
        try (java.io.BufferedReader r = new java.io.BufferedReader(
                new java.io.InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            boolean firstLine = true;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty()) continue;
                // 去除 UTF-8 BOM（首行）
                if (firstLine && line.startsWith("\uFEFF")) {
                    line = line.substring(1);
                }
                firstLine = false;
                // 简单 CSV 解析：按逗号切，处理双引号
                List<String> cells = new ArrayList<>();
                StringBuilder cur = new StringBuilder();
                boolean inQ = false;
                for (int i = 0; i < line.length(); i++) {
                    char c = line.charAt(i);
                    if (c == '"') inQ = !inQ;
                    else if (c == ',' && !inQ) {
                        cells.add(cur.toString());
                        cur.setLength(0);
                    } else cur.append(c);
                }
                cells.add(cur.toString());
                out.add(cells.toArray(new String[0]));
            }
        }
        return out;
    }

    private List<String[]> parseXlsx(MultipartFile file) throws Exception {
        List<String[]> out = new ArrayList<>();
        try (Workbook wb = new XSSFWorkbook(file.getInputStream())) {
            Sheet sheet = wb.getSheetAt(0);
            int cols = 0;
            for (Row r : sheet) {
                if (r.getLastCellNum() > cols) cols = r.getLastCellNum();
            }
            for (Row r : sheet) {
                String[] row = new String[cols];
                Arrays.fill(row, "");
                for (int i = 0; i < cols; i++) {
                    Cell c = r.getCell(i);
                    row[i] = c == null ? "" : readCell(c);
                }
                out.add(row);
            }
        }
        return out;
    }

    private String readCell(Cell c) {
        switch (c.getCellType()) {
            case STRING: return c.getStringCellValue().trim();
            case NUMERIC:
                if (org.apache.poi.ss.usermodel.DateUtil.isCellDateFormatted(c)) {
                    return c.getDateCellValue().toString();
                }
                double v = c.getNumericCellValue();
                if (v == (long) v) return String.valueOf((long) v);
                return String.valueOf(v);
            case BOOLEAN: return String.valueOf(c.getBooleanCellValue());
            case FORMULA: return c.getCellFormula();
            default: return "";
        }
    }

    // ===== helpers =====

    private void assertProjectMember(Long projectId, Long userId) {
        projectAccessService.requireProject(projectId, userId);
    }

    private Long getLongPrincipal(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "未登录或登录状态异常");
        }
        Object p = auth.getPrincipal();
        if (p instanceof Number number) return number.longValue();
        if (p instanceof String s) {
            try {
                return Long.parseLong(s);
            } catch (NumberFormatException e) {
                throw new BusinessException(ResultCode.UNAUTHORIZED, "登录状态异常");
            }
        }
        throw new BusinessException(ResultCode.UNAUTHORIZED, "登录状态异常");
    }

    private String s(String v) { return v == null ? "" : v; }
    private String n(Object v) { return v == null ? "" : String.valueOf(v); }
    /**
     * CSV 单元格转义（v2.22.33 / BUG-219）：以前只加引号、双写内部引号，不管"以公式开头"的值 ——
     * 标题叫 `=1+1` 的卡导出后就是 `"=1+1"`，用 Excel/WPS 打开会被当公式执行。
     * 现在统一走 {@link CsvSafe}（引号规则 + 公式前缀中和），有单测定着。
     */
    private String q(String v) { return CsvSafe.quote(v); }
    private String col(String[] row, Map<String, Integer> colMap, String name) {
        Integer idx = colMap.get(name.toLowerCase());
        if (idx == null || idx >= row.length) return null;
        String v = row[idx];
        return v == null ? null : v.trim().isEmpty() ? null : v.trim();
    }
}
