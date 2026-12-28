package com.xingong.activitymanage.schedule.config;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 课表学期配置的校验与周次计算单元测试（不依赖 Spring 上下文）。
 */
class SemesterPropertiesTest {

    @Test
    void 星期一配置_学期范围与周次计算正确() {
        SemesterProperties p = new SemesterProperties(LocalDate.of(2026, 9, 7), 20);

        assertEquals(LocalDate.of(2026, 9, 7), p.getStartDate());
        assertEquals(LocalDate.of(2026, 9, 7), LocalDate.parse(p.getSemesterStart()));
        assertEquals(LocalDate.of(2027, 1, 24), p.getEndDate(), "20 周止于第 20 周星期日");

        assertTrue(p.contains(LocalDate.of(2026, 9, 7)), "学期第一天包含");
        assertTrue(p.contains(LocalDate.of(2027, 1, 24)), "学期最后一天包含");
        assertFalse(p.contains(LocalDate.of(2026, 9, 6)), "学期前一天不包含");
        assertFalse(p.contains(LocalDate.of(2027, 1, 25)), "学期后一天不包含");

        assertEquals(1, p.weekOf(LocalDate.of(2026, 9, 7)));
        assertEquals(1, p.weekOf(LocalDate.of(2026, 9, 13)), "同一周的星期日仍是第 1 周");
        assertEquals(7, p.weekOf(LocalDate.of(2026, 10, 19)));
        assertEquals(20, p.weekOf(LocalDate.of(2027, 1, 24)), "最后一周星期日属于第 20 周");
    }

    @Test
    void 非星期一日期_直接构造时失败() {
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new SemesterProperties(LocalDate.of(2026, 9, 8), 20));
        assertTrue(ex.getMessage().contains("必须是星期一"), "实际：" + ex.getMessage());
        assertTrue(ex.getMessage().contains("2026-09-08"), "失败信息应回显错误配置：" + ex.getMessage());
    }

    @Test
    void 非星期一字符串配置_启动校验失败() {
        SemesterProperties p = new SemesterProperties();
        p.setSemesterStart("2026-09-08");
        p.setSemesterWeeks(20);

        IllegalStateException ex = assertThrows(IllegalStateException.class, p::validate);
        assertTrue(ex.getMessage().contains("必须是星期一"), "实际：" + ex.getMessage());
    }

    @Test
    void 配置缺失_启动校验失败并提示配置项() {
        SemesterProperties p = new SemesterProperties();

        IllegalStateException ex = assertThrows(IllegalStateException.class, p::validate);
        assertTrue(ex.getMessage().contains("schedule.semester-start"), "实际：" + ex.getMessage());
        assertTrue(ex.getMessage().contains("未配置"), "实际：" + ex.getMessage());
    }

    @Test
    void 空白配置_启动校验失败() {
        SemesterProperties p = new SemesterProperties();
        p.setSemesterStart("   ");

        IllegalStateException ex = assertThrows(IllegalStateException.class, p::validate);
        assertTrue(ex.getMessage().contains("未配置"), "实际：" + ex.getMessage());
    }

    @Test
    void 日期格式错误_启动校验失败() {
        SemesterProperties p = new SemesterProperties();
        p.setSemesterStart("2026/09/07");

        IllegalStateException ex = assertThrows(IllegalStateException.class, p::validate);
        assertTrue(ex.getMessage().contains("格式错误"), "实际：" + ex.getMessage());
        assertTrue(ex.getMessage().contains("yyyy-MM-dd"), "实际：" + ex.getMessage());
    }

    @Test
    void 合法字符串配置_去除首尾空白后通过校验() {
        SemesterProperties p = new SemesterProperties();
        p.setSemesterStart(" 2026-09-07 ");
        p.setSemesterWeeks(20);

        p.validate();

        assertEquals(LocalDate.of(2026, 9, 7), p.getStartDate());
        assertEquals(20, p.getSemesterWeeks());
    }

    @Test
    void 周数越界_直接构造时失败() {
        assertThrows(IllegalStateException.class, () -> new SemesterProperties(LocalDate.of(2026, 9, 7), 0));
        assertThrows(IllegalStateException.class, () -> new SemesterProperties(LocalDate.of(2026, 9, 7), 31));
    }

    @Test
    void 学期外计算周次_抛异常而不是返回可疑值() {
        SemesterProperties p = new SemesterProperties(LocalDate.of(2026, 9, 7), 20);

        assertThrows(IllegalArgumentException.class, () -> p.weekOf(LocalDate.of(2026, 9, 6)));
        assertThrows(IllegalArgumentException.class, () -> p.weekOf(LocalDate.of(2027, 1, 25)));
    }

    @Test
    void 空日期不包含在学期内() {
        SemesterProperties p = new SemesterProperties(LocalDate.of(2026, 9, 7), 20);

        assertFalse(p.contains(null));
    }
}
