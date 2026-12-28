package com.xingong.activitymanage.common.util;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * XlsxReader 的 sharedStrings 分支测试（真实 Excel 常用共享字符串）。
 */
class XlsxReaderTest {

    @Test
    void 读取sharedStrings与数字单元格() throws Exception {
        String shared = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" count=\"4\" uniqueCount=\"4\">"
                + "<si><t>学号</t></si><si><t>姓名</t></si>"
                + "<si><t>2026001</t></si><si><t>张三</t></si></sst>";
        String sheet = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
                + "<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"B1\" t=\"s\"><v>1</v></c></row>"
                + "<row r=\"2\"><c r=\"A2\" t=\"s\"><v>2</v></c><c r=\"B2\" t=\"s\"><v>3</v></c>"
                + "<c r=\"C2\"><v>123</v></c></row>"
                + "</sheetData></worksheet>";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "xl/sharedStrings.xml", shared);
            put(zip, "xl/worksheets/sheet1.xml", sheet);
        }

        List<List<String>> rows = XlsxReader.readFirstSheet(out.toByteArray());

        assertEquals("学号", rows.get(0).get(0));
        assertEquals("姓名", rows.get(0).get(1));
        assertEquals("2026001", rows.get(1).get(0));
        assertEquals("张三", rows.get(1).get(1));
        assertEquals("123", rows.get(1).get(2));
    }

    private void put(ZipOutputStream zip, String name, String content) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
