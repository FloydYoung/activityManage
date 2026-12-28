package com.xingong.activitymanage.common.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 极简 XLSX 生成器。
 *
 * <p>项目原先没有 Excel 依赖。为导出功能引入 POI/EasyExcel 会新增较大的第三方依赖，
 * 因此这里直接生成 Office Open XML（一个 zip 包 + 若干 XML），只覆盖“单工作表 +
 * 表头 + 文本/数字单元格”这一固定场景，避免额外依赖。</p>
 *
 * <p>生成的文件可被 Excel、WPS、LibreOffice 正常打开；复杂格式（公式、合并单元格、
 * 图表、多工作表）不在本工具能力范围内。</p>
 */
public final class XlsxUtils {

    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private static final String CONTENT_TYPES = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
              <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
              <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
            </Types>
            """;

    private static final String ROOT_RELS = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>
            """;

    private static final String WORKBOOK_RELS = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
              <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
            </Relationships>
            """;

    /** 样式 0=正文，样式 1=表头（加粗、浅蓝底、居中） */
    private static final String STYLES = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <fonts count="2">
                <font><sz val="11"/><name val="Calibri"/></font>
                <font><b/><sz val="11"/><name val="Calibri"/></font>
              </fonts>
              <fills count="3">
                <fill><patternFill patternType="none"/></fill>
                <fill><patternFill patternType="gray125"/></fill>
                <fill><patternFill patternType="solid"><fgColor rgb="FFEAF2FF"/><bgColor indexed="64"/></patternFill></fill>
              </fills>
              <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
              <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
              <cellXfs count="2">
                <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1">
                  <alignment horizontal="center" vertical="center"/>
                </xf>
              </cellXfs>
              <cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
            </styleSheet>
            """;

    private XlsxUtils() {
    }

    /** 导出文件名：业务名 + 秒级时间戳，避免浏览器重复下载覆盖 */
    public static String timestampedFileName(String prefix) {
        return prefix + "_" + LocalDateTime.now().format(FILE_TIME) + ".xlsx";
    }

    /**
     * 生成单工作表 XLSX。
     *
     * @param sheetName 工作表名（会自动清理非法字符并限制 31 字符）
     * @param headers   表头
     * @param rows      数据行；Number 写为数字单元格，其余按文本写入
     */
    public static byte[] writeSheet(String sheetName, String[] headers, List<Object[]> rows) {
        String sheetXml = buildSheetXml(sheetName, headers, rows);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "[Content_Types].xml", CONTENT_TYPES);
            put(zip, "_rels/.rels", ROOT_RELS);
            put(zip, "xl/workbook.xml", buildWorkbookXml(sheetName));
            put(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS);
            put(zip, "xl/styles.xml", STYLES);
            put(zip, "xl/worksheets/sheet1.xml", sheetXml);
        } catch (IOException e) {
            throw new IllegalStateException("生成 Excel 文件失败", e);
        }
        return out.toByteArray();
    }

    private static String buildWorkbookXml(String sheetName) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
                + " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"" + escapeAttr(safeSheetName(sheetName)) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets>"
                + "</workbook>";
    }

    private static String buildSheetXml(String sheetName, String[] headers, List<Object[]> rows) {
        StringBuilder xml = new StringBuilder(4096);
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
                .append("<sheetViews><sheetView workbookViewId=\"0\">")
                .append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>")
                .append("</sheetView></sheetViews>")
                .append("<cols>");
        for (int i = 0; i < headers.length; i++) {
            int width = i == 0 ? 10 : 20;
            xml.append("<col min=\"").append(i + 1).append("\" max=\"").append(i + 1)
                    .append("\" width=\"").append(width).append("\" customWidth=\"1\"/>");
        }
        xml.append("</cols><sheetData>");

        xml.append("<row r=\"1\" ht=\"22\" customHeight=\"1\">");
        for (int i = 0; i < headers.length; i++) {
            xml.append(textCell(i, 1, headers[i], 1));
        }
        xml.append("</row>");

        int rowNo = 2;
        for (Object[] row : rows) {
            xml.append("<row r=\"").append(rowNo).append("\">");
            for (int i = 0; i < headers.length; i++) {
                Object value = row != null && i < row.length ? row[i] : null;
                if (value instanceof Number number) {
                    xml.append("<c r=\"").append(cellRef(i, rowNo)).append("\"><v>")
                            .append(number).append("</v></c>");
                } else {
                    xml.append(textCell(i, rowNo, value == null ? "" : String.valueOf(value), 0));
                }
            }
            xml.append("</row>");
            rowNo++;
        }
        xml.append("</sheetData>");
        if (headers.length > 0) {
            xml.append("<autoFilter ref=\"A1:").append(cellRef(headers.length - 1, 1)).append("\"/>");
        }
        xml.append("</worksheet>");
        return xml.toString();
    }

    private static String textCell(int colIndex, int rowNo, String value, int style) {
        return "<c r=\"" + cellRef(colIndex, rowNo) + "\" t=\"inlineStr\""
                + (style > 0 ? " s=\"" + style + "\"" : "") + "><is><t xml:space=\"preserve\">"
                + escapeText(value) + "</t></is></c>";
    }

    private static String cellRef(int colIndex, int rowNo) {
        StringBuilder letters = new StringBuilder();
        int n = colIndex;
        do {
            letters.insert(0, (char) ('A' + (n % 26)));
            n = n / 26 - 1;
        } while (n >= 0);
        return letters + String.valueOf(rowNo);
    }

    private static void put(ZipOutputStream zip, String path, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String safeSheetName(String name) {
        String value = name == null || name.isBlank() ? "Sheet1" : name;
        value = value.replaceAll("[\\\\/*?:\\[\\]]", "_");
        return value.length() > 31 ? value.substring(0, 31) : value;
    }

    /** XML 文本转义，并移除 XML 1.0 不允许的控制字符 */
    static String escapeText(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&apos;");
                case '\r', '\n', '\t' -> sb.append(' ');
                default -> {
                    if (c >= 0x20 && c != 0x7F) {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static String escapeAttr(String value) {
        return escapeText(value);
    }
}
