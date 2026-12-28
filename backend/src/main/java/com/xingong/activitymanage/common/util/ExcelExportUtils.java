package com.xingong.activitymanage.common.util;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 导出接口公共响应与时间格式化。
 *
 * <p>统一复用 {@link XlsxUtils} 生成 xlsx，保证所有导出文件的表头、时间格式和
 * Content-Disposition 处理一致。</p>
 */
public final class ExcelExportUtils {

    private static final DateTimeFormatter EXPORT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private ExcelExportUtils() {
    }

    /**
     * @param filenamePrefix 业务文件名前缀（可含中文）
     * @param asciiFilename  RFC 5987 兼容的 ASCII 回退文件名
     */
    public static ResponseEntity<byte[]> xlsx(String sheetName, String[] headers, List<Object[]> rows,
                                              String filenamePrefix, String asciiFilename) {
        byte[] bytes = XlsxUtils.writeSheet(sheetName, headers, rows);
        String filename = XlsxUtils.timestampedFileName(filenamePrefix);
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header("Content-Disposition",
                        "attachment; filename=\"" + asciiFilename + "\"; filename*=UTF-8''" + encoded)
                .body(bytes);
    }

    /** 导出统一时间格式；null 输出空字符串，避免表格出现 "null" */
    public static String formatMinute(LocalDateTime time) {
        return time==null ? "" : time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    public static String formatTime(LocalDateTime time) {
        return time == null ? "" : time.format(EXPORT_TIME);
    }

    /** 空值安全文本 */
    public static String text(String value) {
        return value == null ? "" : value;
    }
}
