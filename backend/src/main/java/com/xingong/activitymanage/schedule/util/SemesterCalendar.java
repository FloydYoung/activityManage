package com.xingong.activitymanage.schedule.util;

import com.xingong.activitymanage.schedule.constant.ScheduleConstants;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

/**
 * 慈溪校区作息时间 + 学期周次计算工具。
 *
 * <p>节次作息表（第 1 节起 08:40，共 12 节）。</p>
 * <p>学期基准（第 1 周星期一）由 {@code schedule.semester-start} 配置提供，
 * 本类只做纯计算，不持有任何固定的学期日期。</p>
 */
public final class SemesterCalendar {

    /** 每节开始时间（下标即节次，0 号位置占位） */
    private static final LocalTime[] SECTION_START = {
            null,
            LocalTime.of(8, 40), LocalTime.of(9, 25), LocalTime.of(10, 20), LocalTime.of(11, 5),
            LocalTime.of(13, 0), LocalTime.of(13, 45), LocalTime.of(14, 40), LocalTime.of(15, 25),
            LocalTime.of(17, 30), LocalTime.of(18, 15), LocalTime.of(19, 5), LocalTime.of(19, 50)
    };

    /** 每节结束时间（下标即节次，0 号位置占位） */
    private static final LocalTime[] SECTION_END = {
            null,
            LocalTime.of(9, 20), LocalTime.of(10, 5), LocalTime.of(11, 0), LocalTime.of(11, 45),
            LocalTime.of(13, 40), LocalTime.of(14, 25), LocalTime.of(15, 20), LocalTime.of(16, 5),
            LocalTime.of(18, 10), LocalTime.of(18, 55), LocalTime.of(19, 45), LocalTime.of(20, 30)
    };

    private SemesterCalendar() {
    }

    /** 第 section 节开始时间 */
    public static LocalTime sectionStart(int section) {
        return SECTION_START[section];
    }

    /** 第 section 节结束时间 */
    public static LocalTime sectionEnd(int section) {
        return SECTION_END[section];
    }

    /**
     * 计算日期所在的教学周（第 1 周星期一为 semesterStart；早于学期则可能 <= 0）。
     *
     * @param date         待计算日期
     * @param semesterStart 第 1 周星期一（由配置提供）
     */
    public static int weekOf(LocalDate date, LocalDate semesterStart) {
        LocalDate monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        long days = ChronoUnit.DAYS.between(semesterStart, monday);
        return (int) (days / 7) + 1;
    }

    /** 星期映射：星期一=1 … 星期日=7（与 Java DayOfWeek.getValue() 一致） */
    public static int weekdayOf(LocalDate date) {
        return date.getDayOfWeek().getValue();
    }

    /**
     * 判断某教学周是否在课程周次范围内（考虑单双周）。
     *
     * @param weekType  0=全部, 1=单周, 2=双周
     * @param startWeek 开始周（可为 null，表示不限）
     * @param endWeek   结束周（可为 null，表示不限）
     * @param week      待判断教学周
     */
    public static boolean weekContains(Integer weekType, Integer startWeek, Integer endWeek, int week) {
        if (startWeek == null || endWeek == null) {
            return true;
        }
        if (week < startWeek || week > endWeek) {
            return false;
        }
        int type = weekType == null ? ScheduleConstants.WEEK_TYPE_ALL : weekType;
        if (type == ScheduleConstants.WEEK_TYPE_ODD) {
            return week % 2 == 1;
        }
        if (type == ScheduleConstants.WEEK_TYPE_EVEN) {
            return week % 2 == 0;
        }
        return true;
    }
}
