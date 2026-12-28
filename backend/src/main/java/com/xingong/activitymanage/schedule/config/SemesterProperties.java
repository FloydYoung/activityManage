package com.xingong.activitymanage.schedule.config;

import com.xingong.activitymanage.schedule.util.SemesterCalendar;
import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * 课表学期配置（课程冲突检测的周次基准）。
 *
 * <p>第 1 周星期一必须由部署环境显式提供：{@code schedule.semester-start}（yyyy-MM-dd），
 * 学期长度由 {@code schedule.semester-weeks} 指定（第 1 周在内的教学周数）。</p>
 *
 * <p>缺失或非法配置在启动阶段直接失败：课程冲突检测不允许因为「算不出周次」而静默放行。</p>
 */
@Component
@ConfigurationProperties(prefix = "schedule")
public class SemesterProperties {

    /** 学期周数上限，用于拦截明显误填（例如把日期填进周数字段） */
    public static final int MAX_SEMESTER_WEEKS = 30;

    private String semesterStart;
    private int semesterWeeks = 20;
    private LocalDate startDate;

    public SemesterProperties() {
    }

    /** 单元测试 / 纯计算场景直接构造，跳过字符串解析 */
    public SemesterProperties(LocalDate startDate, int semesterWeeks) {
        apply(startDate, semesterWeeks);
    }

    @PostConstruct
    public void validate() {
        if (semesterStart == null || semesterStart.trim().isEmpty()) {
            throw new IllegalStateException(
                    "课表学期未配置：请设置 schedule.semester-start（第 1 周星期一，格式 yyyy-MM-dd）"
                            + "或环境变量 SCHEDULE_SEMESTER_START；未配置时无法进行课程冲突校验，服务拒绝启动");
        }
        LocalDate parsed;
        try {
            parsed = LocalDate.parse(semesterStart.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalStateException(
                    "schedule.semester-start 格式错误：" + semesterStart + "，应为 yyyy-MM-dd（例如 2026-09-07）", e);
        }
        apply(parsed, semesterWeeks);
    }

    private void apply(LocalDate start, int weeks) {
        if (start == null) {
            throw new IllegalStateException("课表学期起始日期不能为空（schedule.semester-start）");
        }
        if (start.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new IllegalStateException(
                    "schedule.semester-start 必须是星期一（第 1 周星期一），当前配置为 " + start
                            + "（" + start.getDayOfWeek() + "）");
        }
        if (weeks < 1 || weeks > MAX_SEMESTER_WEEKS) {
            throw new IllegalStateException(
                    "schedule.semester-weeks 必须在 1~" + MAX_SEMESTER_WEEKS + " 之间，当前为 " + weeks);
        }
        this.startDate = start;
        this.semesterStart = start.toString();
        this.semesterWeeks = weeks;
    }

    /** 学期最后一天（第 semesterWeeks 周的星期日），闭区间 */
    public LocalDate getEndDate() {
        return startDate.plusWeeks(semesterWeeks).minusDays(1);
    }

    /** 日期是否落在已配置学期内（含首尾） */
    public boolean contains(LocalDate date) {
        return date != null && !date.isBefore(startDate) && !date.isAfter(getEndDate());
    }

    /** 日期所在教学周；学期外抛异常，避免调用方拿到 <=0 的可疑周次继续比对 */
    public int weekOf(LocalDate date) {
        if (!contains(date)) {
            throw new IllegalArgumentException(
                    "日期 " + date + " 不在课表学期 " + startDate + " ~ " + getEndDate() + " 内");
        }
        return SemesterCalendar.weekOf(date, startDate);
    }

    public String getSemesterStart() {
        return semesterStart;
    }

    public void setSemesterStart(String semesterStart) {
        this.semesterStart = semesterStart;
    }

    public int getSemesterWeeks() {
        return semesterWeeks;
    }

    public void setSemesterWeeks(int semesterWeeks) {
        this.semesterWeeks = semesterWeeks;
    }

    public LocalDate getStartDate() {
        return startDate;
    }
}
