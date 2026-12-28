package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.vo.ConflictVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.schedule.config.SemesterProperties;
import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.mapper.ScheduleMapper;
import com.xingong.activitymanage.schedule.util.SemesterCalendar;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 时间冲突检测（报名与延期/关键信息变更共用同一套规则，避免多份实现口径漂移）。
 *
 * <p>冲突判定只使用真实数据：课表取学生已导入的 schedule_course，活动冲突取
 * registration.status = 1（有效报名）的其他活动。学生没有课表数据时返回空冲突集合，
 * 调用方必须自行区分「无冲突」与「无课表」，不得据此编造冲突结果。</p>
 *
 * <p>课程冲突的周次基准来自 {@code schedule.semester-start / semester-weeks}。
 * 有课表时若活动覆盖到学期范围之外的日期，抛业务异常表示「无法判定」，
 * 不得静默返回空冲突。</p>
 */
@Component
public class ConflictDetector {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String[] WEEKDAY_NAMES = {"", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"};

    private final ScheduleMapper scheduleMapper;
    private final ActivityMapper activityMapper;
    private final SemesterProperties semesterProperties;

    public ConflictDetector(ScheduleMapper scheduleMapper, ActivityMapper activityMapper,
                            SemesterProperties semesterProperties) {
        this.scheduleMapper = scheduleMapper;
        this.activityMapper = activityMapper;
        this.semesterProperties = semesterProperties;
    }

    /** 学生是否已导入课表 */
    public boolean hasSchedule(Long studentId) {
        List<ScheduleCourse> courses = scheduleMapper.selectCoursesByStudentId(studentId);
        return courses != null && !courses.isEmpty();
    }

    /** 课程冲突（自动读取学生课表） */
    public List<ConflictVO> courseConflicts(Activity activity, Long studentId) {
        return courseConflicts(activity, scheduleMapper.selectCoursesByStudentId(studentId));
    }

    /**
     * 课程冲突（纯计算）。
     *
     * <p>活动可能跨午夜、跨星期、跨周，因此按活动覆盖的每个自然日分别取
     * 「活动与该日的交集时段」并与当天课程比对；周次也按当天重新计算。
     * 任一实际覆盖到的日期落在已配置学期之外时直接抛业务异常，
     * 不把「无法判定」当成「无冲突」。</p>
     */
    public List<ConflictVO> courseConflicts(Activity activity, List<ScheduleCourse> courses) {
        List<ConflictVO> conflicts = new ArrayList<>();
        if (activity.getStartTime() == null || activity.getEndTime() == null) {
            return conflicts;
        }
        if (courses == null || courses.isEmpty()) {
            return conflicts;
        }
        LocalDateTime activityStart = activity.getStartTime();
        LocalDateTime activityEnd = activity.getEndTime();
        LocalDate firstDay = activityStart.toLocalDate();
        LocalDate lastDay = activityEnd.toLocalDate();
        Set<String> reported = new HashSet<>();
        for (LocalDate day = firstDay; !day.isAfter(lastDay); day = day.plusDays(1)) {
            LocalDateTime dayStart = day.atStartOfDay();
            LocalDateTime nextDayStart = day.plusDays(1).atStartOfDay();
            LocalDateTime windowStart = activityStart.isAfter(dayStart) ? activityStart : dayStart;
            LocalDateTime windowEnd = activityEnd.isBefore(nextDayStart) ? activityEnd : nextDayStart;
            // 例如 18:00 结束到次日 00:00 的活动，次日并不实际被覆盖
            if (!windowStart.isBefore(windowEnd)) {
                continue;
            }
            if (!semesterProperties.contains(day)) {
                throw new BusinessException(outOfSemesterMessage(day));
            }
            int weekday = SemesterCalendar.weekdayOf(day);
            int week = semesterProperties.weekOf(day);
            for (ScheduleCourse course : courses) {
                if (course.getWeekday() == null || course.getWeekday() != weekday) {
                    continue;
                }
                if (!SemesterCalendar.weekContains(course.getWeekType(),
                        course.getStartWeek(), course.getEndWeek(), week)) {
                    continue;
                }
                LocalDateTime courseStart = day.atTime(SemesterCalendar.sectionStart(course.getStartSection()));
                LocalDateTime courseEnd = day.atTime(SemesterCalendar.sectionEnd(course.getEndSection()));
                if (courseStart.isBefore(windowEnd) && courseEnd.isAfter(windowStart)) {
                    // 跨周的多日活动可能在同一门课的多个上课日重复命中，只报一次
                    String key = course.getCourseName() + "|" + course.getWeekday() + "|"
                            + course.getStartSection() + "-" + course.getEndSection() + "|" + course.getClassroom();
                    if (reported.add(key)) {
                        conflicts.add(new ConflictVO(ConflictVO.TYPE_COURSE, course.getCourseName(),
                                courseDetail(course), "活动时间与课程《" + course.getCourseName() + "》存在冲突"));
                    }
                }
            }
        }
        return conflicts;
    }

    private String outOfSemesterMessage(LocalDate day) {
        return "活动日期 " + day + " 不在已配置的课表学期（" + semesterProperties.getStartDate()
                + " ~ " + semesterProperties.getEndDate()
                + "）内，无法完成课程冲突校验，请联系管理员更新学期配置";
    }

    /** 已报名活动冲突（仅统计 status=1 的有效报名，排除当前活动） */
    public List<ConflictVO> registeredActivityConflicts(Activity activity, Long studentId) {
        List<ConflictVO> conflicts = new ArrayList<>();
        if (activity.getStartTime() == null || activity.getEndTime() == null) {
            return conflicts;
        }
        List<Activity> others = activityMapper.selectRegisteredByStudent(studentId, activity.getId());
        if (others == null || others.isEmpty()) {
            return conflicts;
        }
        for (Activity other : others) {
            if (other.getStartTime() == null || other.getEndTime() == null) {
                continue;
            }
            if (other.getStartTime().isBefore(activity.getEndTime())
                    && other.getEndTime().isAfter(activity.getStartTime())) {
                String detail = TIME_FORMAT.format(other.getStartTime()) + " ~ " + TIME_FORMAT.format(other.getEndTime());
                conflicts.add(new ConflictVO(ConflictVO.TYPE_ACTIVITY, other.getActivityName(), detail,
                        "活动时间与已报名活动《" + other.getActivityName() + "》存在冲突"));
            }
        }
        return conflicts;
    }

    /** 课程 + 已报名活动冲突 */
    public List<ConflictVO> allConflicts(Activity activity, Long studentId) {
        List<ConflictVO> conflicts = new ArrayList<>(courseConflicts(activity, studentId));
        conflicts.addAll(registeredActivityConflicts(activity, studentId));
        return conflicts;
    }

    private String courseDetail(ScheduleCourse course) {
        int weekday = course.getWeekday() == null ? 0 : course.getWeekday();
        String weekdayText = weekday >= 1 && weekday <= 7 ? WEEKDAY_NAMES[weekday] : "星期" + weekday;
        StringBuilder sb = new StringBuilder(weekdayText)
                .append(" 第").append(course.getStartSection()).append("-").append(course.getEndSection()).append("节");
        if (course.getClassroom() != null && !course.getClassroom().isEmpty()) {
            sb.append(" · ").append(course.getClassroom());
        }
        return sb.toString();
    }
}
