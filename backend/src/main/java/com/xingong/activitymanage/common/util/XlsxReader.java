package com.xingong.activitymanage.common.util;

import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 极简 XLSX 读取器（无第三方依赖）。
 *
 * <p>只读取第一个工作表，支持 sharedStrings 与 inlineStr，用于学生名单导入。
 * 不支持公式计算、合并单元格、样式和多工作表；这些都不影响名单字段读取。</p>
 *
 * <p>解析时关闭 DOCTYPE/外部实体，并限制解压大小，避免通过恶意 xlsx 读取外部资源
 * 或造成过大内存占用。</p>
 */
public final class XlsxReader {

    private static final long MAX_UNCOMPRESSED_BYTES = 32L * 1024 * 1024;
    private static final int MAX_ROWS = 10000;
    private static final int MAX_COLUMNS = 100;

    private XlsxReader() {
    }

    public static List<List<String>> readFirstSheet(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("文件为空");
        }
        Map<String, byte[]> entries = readEntries(bytes);
        byte[] sharedBytes = entries.get("xl/sharedStrings.xml");
        List<String> sharedStrings = sharedBytes == null
                ? List.of() : parseSharedStrings(sharedBytes);

        String sheetName = entries.keySet().stream()
                .filter(name -> name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml"))
                .sorted(Comparator.naturalOrder())
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Excel 中没有工作表"));
        return parseSheet(entries.get(sheetName), sharedStrings);
    }

    private static Map<String, byte[]> readEntries(byte[] bytes) {
        Map<String, byte[]> result = new HashMap<>();
        long total = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName();
                boolean wanted = "xl/sharedStrings.xml".equals(name)
                        || (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml"));
                if (!wanted) {
                    continue;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = zip.read(buffer)) >= 0) {
                    total += n;
                    if (total > MAX_UNCOMPRESSED_BYTES) {
                        throw new IllegalArgumentException("Excel 解压后内容过大");
                    }
                    out.write(buffer, 0, n);
                }
                result.put(name, out.toByteArray());
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("无法读取 Excel 文件", e);
        }
        if (result.isEmpty()) {
            throw new IllegalArgumentException("文件不是有效的 xlsx");
        }
        return result;
    }

    private static List<String> parseSharedStrings(byte[] bytes) {
        Document document = parseXml(bytes);
        NodeList items = document.getElementsByTagNameNS("*", "si");
        List<String> result = new ArrayList<>(items.getLength());
        for (int i = 0; i < items.getLength(); i++) {
            result.add(textContent(items.item(i)));
        }
        return result;
    }

    private static List<List<String>> parseSheet(byte[] bytes, List<String> sharedStrings) {
        if (bytes == null) {
            throw new IllegalArgumentException("Excel 工作表为空");
        }
        Document document = parseXml(bytes);
        NodeList rows = document.getElementsByTagNameNS("*", "row");
        List<List<String>> result = new ArrayList<>();
        for (int r = 0; r < rows.getLength(); r++) {
            if (result.size() >= MAX_ROWS) {
                throw new IllegalArgumentException("Excel 行数超过限制");
            }
            Node row = rows.item(r);
            List<String> values = new ArrayList<>();
            NodeList children = row.getChildNodes();
            int inferredColumn = 0;
            for (int i = 0; i < children.getLength(); i++) {
                Node node = children.item(i);
                if (node.getNodeType() != Node.ELEMENT_NODE || !"c".equals(localName(node))) {
                    continue;
                }
                String ref = attribute(node, "r");
                int column = ref == null || ref.isBlank() ? inferredColumn : columnIndex(ref);
                if (column >= MAX_COLUMNS) {
                    throw new IllegalArgumentException("Excel 列数超过限制");
                }
                String value = cellValue(node, sharedStrings);
                while (values.size() <= column) {
                    values.add("");
                }
                values.set(column, value);
                inferredColumn = column + 1;
            }
            while (!values.isEmpty() && values.get(values.size() - 1).isEmpty()) {
                values.remove(values.size() - 1);
            }
            result.add(values);
        }
        return result;
    }

    private static String cellValue(Node cell, List<String> sharedStrings) {
        String type = attribute(cell, "t");
        if ("inlineStr".equals(type)) {
            NodeList texts = ((org.w3c.dom.Element) cell).getElementsByTagNameNS("*", "t");
            return textContent(texts);
        }
        NodeList values = ((org.w3c.dom.Element) cell).getElementsByTagNameNS("*", "v");
        if (values.getLength() == 0) {
            return "";
        }
        String value = values.item(0).getTextContent();
        if ("s".equals(type)) {
            try {
                int index = Integer.parseInt(value.trim());
                return index >= 0 && index < sharedStrings.size() ? sharedStrings.get(index) : "";
            } catch (NumberFormatException e) {
                return "";
            }
        }
        return value == null ? "" : value;
    }

    private static String textContent(Node node) {
        if (node == null) {
            return "";
        }
        NodeList texts = node.getNodeType() == Node.ELEMENT_NODE
                ? ((org.w3c.dom.Element) node).getElementsByTagNameNS("*", "t")
                : null;
        if (texts != null && texts.getLength() > 0) {
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < texts.getLength(); i++) {
                builder.append(texts.item(i).getTextContent());
            }
            return builder.toString();
        }
        return node.getTextContent() == null ? "" : node.getTextContent();
    }

    private static String textContent(NodeList texts) {
        if (texts == null || texts.getLength() == 0) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < texts.getLength(); i++) {
            builder.append(texts.item(i).getTextContent());
        }
        return builder.toString();
    }

    private static int columnIndex(String ref) {
        int column = 0;
        for (int i = 0; i < ref.length(); i++) {
            char c = ref.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                column = column * 26 + (c - 'A' + 1);
            } else {
                break;
            }
        }
        return Math.max(0, column - 1);
    }

    private static String attribute(Node node, String name) {
        Node attr = node.getAttributes() == null ? null : node.getAttributes().getNamedItem(name);
        return attr == null ? null : attr.getNodeValue();
    }

    private static String localName(Node node) {
        return node.getLocalName() == null ? node.getNodeName() : node.getLocalName();
    }

    private static Document parseXml(byte[] bytes) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
        } catch (Exception e) {
            throw new IllegalArgumentException("Excel XML 解析失败", e);
        }
    }
}
