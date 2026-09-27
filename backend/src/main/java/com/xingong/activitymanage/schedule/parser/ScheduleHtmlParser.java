package com.xingong.activitymanage.schedule.parser;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.schedule.constant.ScheduleConstants;
import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.entity.ScheduleImportError;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 真实课表 HTML 解析器。
 *
 * <p>真实文件虽是 .xls 后缀，内容实为 HTML 表格（矩阵：节次/周次 × 星期一~星期日）。</p>
 * <p>课程单元格格式：课程名 (课程编号) (教师) (周次 地点)。同一单元格可能包含多条课程（单双周拆分）。</p>
 * <p>跨节次课程通过 rowspan 表达，必须据此还原 start_section/end_section。</p>
 */
@Component
public class ScheduleHtmlParser {

    /** 星期文案（下标即 weekday，0 占位） */
    private static final String[] WEEKDAY_NAMES = {"", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"};

    /** 单个课程条目：课程名 (编号) (教师) (周次 地点) */
    private static final Pattern COURSE_ENTRY = Pattern.compile(
            "([^ (]+) \\(([^()]+)\\) \\(([^()]+)\\) \\(([^()]*(?:\\([^()]*\\))*[^()]*)\\)");

    /** 顶部元信息：学号 */
    private static final Pattern P_STUDENT_NO = Pattern.compile("学号\\s*[:：]\\s*(\\d+)");
    /** 顶部元信息：学生姓名 */
    private static final Pattern P_STUDENT_NAME = Pattern.compile("学生姓名\\s*[:：]\\s*([^\\s]+)");
    /** 顶部元信息：所属班级 */
    private static final Pattern P_CLASS_NAME = Pattern.compile("所属班级\\s*[:：]\\s*(.+?)\\s*总学分");
    /** 顶部元信息：学年学期 */
    private static final Pattern P_SEMESTER = Pattern.compile("(\\d{4}-\\d{4}学年[^\\s]+)");

    /** 主表查找关键词 */
    private static final String[] HEADER_WEEKDAYS = {"星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"};

    /**
     * 解析课表 HTML。
     *
     * @param html 课表文件内容（UTF-8）
     * @return 解析结果（含课程与逐单元格错误）；结构严重错误时抛 BusinessException
     */
    public ScheduleParseResult parse(String html) {
        if (html == null || html.trim().isEmpty()) {
            throw new BusinessException("文件为空");
        }
        Document doc = Jsoup.parse(html);
        ScheduleParseResult result = new ScheduleParseResult();
        parseMeta(doc, result);

        Element table = findMainTable(doc);
        if (table == null) {
            throw new BusinessException("不是课表：无法识别课程表");
        }
        List<Element> rows = table.select("tr");
        if (rows.size() < 2) {
            throw new BusinessException("不是课表：课程表行数不足");
        }
        // 校验表头
        Element header = rows.get(0);
        if (!isScheduleHeader(header)) {
            throw new BusinessException("无法识别表头：缺少星期列");
        }

        List<ScheduleCourse> courses = new ArrayList<>();
        List<ScheduleImportError> errors = new ArrayList<>();

        // 节次行（跳过表头），最多 12 节
        List<Element> sectionRows = rows.subList(1, Math.min(rows.size(), 13));
        parseMatrix(sectionRows, courses, errors);

        result.setCourses(courses);
        result.setErrors(errors);
        return result;
    }

    /** 解析顶部元信息（学号/姓名/班级/学期） */
    private void parseMeta(Document doc, ScheduleParseResult result) {
        String text = normalize(doc.text());
        result.setStudentNo(matchGroup(P_STUDENT_NO, text));
        result.setStudentName(matchGroup(P_STUDENT_NAME, text));
        result.setClassName(matchGroup(P_CLASS_NAME, text));
        result.setSemester(matchGroup(P_SEMESTER, text));
    }

    /** 定位主课表：优先按 id，其次找包含星期列表头的表格 */
    private Element findMainTable(Document doc) {
        Element byId = doc.getElementById("manualArrangeCourseTable");
        if (byId != null) {
            return byId;
        }
        for (Element table : doc.select("table")) {
            if (table.select("tr").size() > 1 && isScheduleHeader(table.select("tr").first())) {
                return table;
            }
        }
        return null;
    }

    /** 表头是否含 星期一~星期日 */
    private boolean isScheduleHeader(Element header) {
        if (header == null) {
            return false;
        }
        String text = normalize(header.text());
        for (String wd : HEADER_WEEKDAYS) {
            if (!text.contains(wd)) {
                return false;
            }
        }
        return true;
    }

    /** 解析节次矩阵（处理 rowspan 还原 start_section/end_section） */
    private void parseMatrix(List<Element> sectionRows, List<ScheduleCourse> courses, List<ScheduleImportError> errors) {
        // 列 -> 还需占用的行数（rowspan 剩余，不含当前行）
        Map<Integer, Integer> rowspan = new HashMap<>();
        int section = 0;
        for (Element tr : sectionRows) {
            section++;
            int col = 0;
            for (Element td : tr.children()) {
                if (!td.tagName().equals("td") && !td.tagName().equals("th")) {
                    continue;
                }
                // 跳过被 rowspan 占用的列
                while (rowspan.containsKey(col)) {
                    int remaining = rowspan.get(col) - 1;
                    if (remaining <= 0) {
                        rowspan.remove(col);
                    } else {
                        rowspan.put(col, remaining);
                    }
                    col++;
                }
                int rs = parseInt(td.attr("rowspan"), 1);
                int cs = parseInt(td.attr("colspan"), 1);
                String text = normalize(td.text());
                if (col >= 1 && col <= 7 && !text.isEmpty()) {
                    int weekday = col;
                    int startSection = section;
                    int endSection = section + rs - 1;
                    parseCourseCell(weekday, startSection, endSection, text, courses, errors);
                }
                if (rs > 1) {
                    rowspan.put(col, rs - 1);
                }
                col += cs;
            }
        }
    }

    /** 解析单个课程单元格（可能含多条课程） */
    private void parseCourseCell(int weekday, int startSection, int endSection, String text,
                                 List<ScheduleCourse> courses, List<ScheduleImportError> errors) {
        Matcher m = COURSE_ENTRY.matcher(text);
        boolean matched = false;
        while (m.find()) {
            matched = true;
            String name = m.group(1);
            String code = m.group(2);
            String teacher = m.group(3);
            String rest = m.group(4);
            try {
                ScheduleCourse course = buildCourse(weekday, startSection, endSection, name, code, teacher, rest);
                courses.add(course);
            } catch (BusinessException e) {
                errors.add(buildError(startSection, weekday, e.getMessage(), text));
            }
        }
        if (!matched) {
            errors.add(buildError(startSection, weekday, "无法解析课程信息", text));
        }
    }

    /** 由解析出的字段构造课程（周次/地点解析失败时抛 BusinessException） */
    private ScheduleCourse buildCourse(int weekday, int startSection, int endSection,
                                       String name, String code, String teacher, String rest) {
        // rest = "周次 地点"，按第一个空格切分
        int sp = rest.indexOf(' ');
        String weekStr;
        String location;
        if (sp < 0) {
            weekStr = rest;
            location = "";
        } else {
            weekStr = rest.substring(0, sp).trim();
            location = rest.substring(sp + 1).trim();
        }
        int[] week = parseWeek(weekStr);

        ScheduleCourse course = new ScheduleCourse();
        course.setCourseName(name);
        course.setCourseCode(code);
        course.setTeacherName(teacher);
        course.setWeekday(weekday);
        course.setStartSection(startSection);
        course.setEndSection(endSection);
        course.setStartWeek(week[0]);
        course.setEndWeek(week[1]);
        course.setWeekType(week[2]);
        course.setCampus(extractCampus(location));
        course.setClassroom(extractClassroom(location));
        return course;
    }

    /** 解析周次串：返回 [startWeek, endWeek, weekType]；非法抛 BusinessException */
    private int[] parseWeek(String weekStr) {
        int weekType;
        String range = weekStr;
        if (weekStr.endsWith("单")) {
            weekType = ScheduleConstants.WEEK_TYPE_ODD;
            range = weekStr.substring(0, weekStr.length() - 1);
        } else if (weekStr.endsWith("双")) {
            weekType = ScheduleConstants.WEEK_TYPE_EVEN;
            range = weekStr.substring(0, weekStr.length() - 1);
        } else {
            weekType = ScheduleConstants.WEEK_TYPE_ALL;
        }
        try {
            int start;
            int end;
            int dash = range.indexOf('-');
            if (dash < 0) {
                start = Integer.parseInt(range.trim());
                end = start;
            } else {
                start = Integer.parseInt(range.substring(0, dash).trim());
                end = Integer.parseInt(range.substring(dash + 1).trim());
            }
            if (start < 1 || end < start) {
                throw new BusinessException("周次非法：" + weekStr);
            }
            return new int[]{start, end, weekType};
        } catch (NumberFormatException e) {
            throw new BusinessException("无法解析周次：" + weekStr);
        }
    }

    /** 提取校区（仅慈溪校区，不匹配则返回 null） */
    private String extractCampus(String location) {
        if (location != null && location.startsWith(ScheduleConstants.CAMPUS_CIXI)) {
            return ScheduleConstants.CAMPUS_CIXI;
        }
        return null;
    }

    /** 提取教室：去除前导校区与末尾冗余校区括号 */
    private String extractClassroom(String location) {
        if (location == null || location.isEmpty()) {
            return null;
        }
        String classroom = location;
        if (classroom.startsWith(ScheduleConstants.CAMPUS_CIXI)) {
            classroom = classroom.substring(ScheduleConstants.CAMPUS_CIXI.length());
        }
        classroom = classroom.replaceFirst("\\(慈溪校区\\)$", "");
        return classroom.isEmpty() ? null : classroom;
    }

    private ScheduleImportError buildError(int section, int weekday, String message, String rawData) {
        ScheduleImportError err = new ScheduleImportError();
        err.setRowNum(section);
        String wd = weekday >= 1 && weekday <= 7 ? WEEKDAY_NAMES[weekday] : "星期" + weekday;
        err.setErrorType(message.startsWith("无法解析周次") || message.startsWith("周次非法") ? "无法解析周次" : "无法解析课程信息");
        err.setErrorMessage(wd + " / 第" + section + "节：" + message);
        err.setRawData(rawData);
        return err;
    }

    private String matchGroup(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private int parseInt(String value, int defaultValue) {
        try {
            return value == null || value.isEmpty() ? defaultValue : Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replace(' ', ' ').replaceAll("\\s+", " ").trim();
    }
}
