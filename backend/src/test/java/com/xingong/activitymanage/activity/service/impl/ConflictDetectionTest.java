package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.RegistrationMapper;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.schedule.constant.ScheduleConstants;
import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.mapper.ScheduleMapper;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Phase 9.3 课程时间冲突 / 已报名活动时间冲突 单元测试。
 *
 * <p>直接调用 RegistrationServiceImpl 的私有冲突检测方法（反射），
 * 不受「报名时间窗」与「当前系统日期(2026-09-26)」的约束，
 * 可对 2026 春季学期（第 1 周周一 = 2026-03-02）内任意日期做断言。</p>
 */
class ConflictDetectionTest {

    private static final Long STUDENT_ID = 3L;

    private ScheduleMapper scheduleMapper;
    private ActivityMapper activityMapper;
    private RegistrationServiceImpl service;

    @BeforeEach
    void setUp() {
        scheduleMapper = mock(ScheduleMapper.class);
        activityMapper = mock(ActivityMapper.class);
        RegistrationMapper registrationMapper = mock(RegistrationMapper.class);
        StudentMapper studentMapper = mock(StudentMapper.class);
        service = new RegistrationServiceImpl(registrationMapper, activityMapper, studentMapper, scheduleMapper);
    }

    // ---------- 工具 ----------

    private ScheduleCourse course(String name, int weekday, int startSection, int endSection,
                                  int startWeek, int endWeek, int weekType) {
        ScheduleCourse c = new ScheduleCourse();
        c.setCourseName(name);
        c.setWeekday(weekday);
        c.setStartSection(startSection);
        c.setEndSection(endSection);
        c.setStartWeek(startWeek);
        c.setEndWeek(endWeek);
        c.setWeekType(weekType);
        return c;
    }

    private Activity activity(long id, LocalDateTime start, LocalDateTime end) {
        Activity a = new Activity();
        a.setId(id);
        a.setActivityName("测试活动" + id);
        a.setStartTime(start);
        a.setEndTime(end);
        return a;
    }

    private void invokeCourseConflict(Activity activity) {
        ReflectionTestUtils.invokeMethod(service, "checkCourseConflict", STUDENT_ID, activity);
    }

    private void invokeRegisteredConflict(Activity activity) {
        ReflectionTestUtils.invokeMethod(service, "checkRegisteredActivityConflict", STUDENT_ID, activity);
    }

    private static LocalDateTime dt(String date, String time) {
        return LocalDateTime.parse(date + "T" + time);
    }

    // ---------- 课程时间冲突 ----------

    /** 普通周课程（周一 1-4 节，1-16 周全部） */
    private ScheduleCourse commonCourse() {
        return course("大型网络应用与开发", 1, 1, 4, 1, 16, ScheduleConstants.WEEK_TYPE_ALL);
    }

    @Test
    void courseConflict_普通周重叠_应拒绝() {
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of(commonCourse()));
        // 周一 第 3 周，10:30-11:30，落在第 3-4 节（10:20-11:45）内
        Activity a = activity(1L, dt("2026-03-16", "10:30:00"), dt("2026-03-16", "11:30:00"));
        BusinessException ex = assertThrows(BusinessException.class, () -> invokeCourseConflict(a));
        assertEquals("活动时间与课程《大型网络应用与开发》存在冲突", ex.getMessage());
    }

    @Test
    void courseConflict_普通周午休间隙_不冲突() {
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of(commonCourse()));
        Activity a = activity(1L, dt("2026-03-16", "12:00:00"), dt("2026-03-16", "13:00:00"));
        assertDoesNotThrow(() -> invokeCourseConflict(a));
    }

    @Test
    void courseConflict_普通周边界相接_不冲突() {
        // 第 4 节结束 11:45，活动 11:45 开始——相接不算重叠（严格 < >）
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of(commonCourse()));
        Activity a = activity(1L, dt("2026-03-16", "11:45:00"), dt("2026-03-16", "12:00:00"));
        assertDoesNotThrow(() -> invokeCourseConflict(a));
    }

    @Test
    void courseConflict_单周课程_奇数周冲突() {
        // 操作系统（周四 3-4 节，1-15 单周）
        ScheduleCourse odd = course("操作系统", 4, 3, 4, 1, 15, ScheduleConstants.WEEK_TYPE_ODD);
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of(odd));
        // 周四 第 1 周（奇数）10:30-11:00
        Activity a = activity(1L, dt("2026-03-05", "10:30:00"), dt("2026-03-05", "11:00:00"));
        BusinessException ex = assertThrows(BusinessException.class, () -> invokeCourseConflict(a));
        assertEquals("活动时间与课程《操作系统》存在冲突", ex.getMessage());
    }

    @Test
    void courseConflict_单周课程_偶数周不冲突() {
        ScheduleCourse odd = course("操作系统", 4, 3, 4, 1, 15, ScheduleConstants.WEEK_TYPE_ODD);
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of(odd));
        // 周四 第 2 周（偶数）10:30-11:00——单周课程不生效
        Activity a = activity(1L, dt("2026-03-12", "10:30:00"), dt("2026-03-12", "11:00:00"));
        assertDoesNotThrow(() -> invokeCourseConflict(a));
    }

    @Test
    void courseConflict_双周课程_偶数周冲突() {
        ScheduleCourse even = course("操作系统", 4, 3, 4, 2, 16, ScheduleConstants.WEEK_TYPE_EVEN);
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of(even));
        // 周四 第 2 周（偶数）10:30-11:00
        Activity a = activity(1L, dt("2026-03-12", "10:30:00"), dt("2026-03-12", "11:00:00"));
        BusinessException ex = assertThrows(BusinessException.class, () -> invokeCourseConflict(a));
        assertEquals("活动时间与课程《操作系统》存在冲突", ex.getMessage());
    }

    @Test
    void courseConflict_双周课程_奇数周不冲突() {
        ScheduleCourse even = course("操作系统", 4, 3, 4, 2, 16, ScheduleConstants.WEEK_TYPE_EVEN);
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of(even));
        Activity a = activity(1L, dt("2026-03-05", "10:30:00"), dt("2026-03-05", "11:00:00"));
        assertDoesNotThrow(() -> invokeCourseConflict(a));
    }

    @Test
    void courseConflict_单独第1周_第1周冲突() {
        // 单独第 1 周：start_week=1,end_week=1,week_type=0
        ScheduleCourse onlyWeek1 = course("单周次课程", 1, 1, 4, 1, 1, ScheduleConstants.WEEK_TYPE_ALL);
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of(onlyWeek1));
        Activity a = activity(1L, dt("2026-03-02", "10:30:00"), dt("2026-03-02", "11:30:00"));
        BusinessException ex = assertThrows(BusinessException.class, () -> invokeCourseConflict(a));
        assertEquals("活动时间与课程《单周次课程》存在冲突", ex.getMessage());
    }

    @Test
    void courseConflict_单独第1周_第2周不冲突() {
        ScheduleCourse onlyWeek1 = course("单周次课程", 1, 1, 4, 1, 1, ScheduleConstants.WEEK_TYPE_ALL);
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of(onlyWeek1));
        // 周一 第 2 周
        Activity a = activity(1L, dt("2026-03-09", "10:30:00"), dt("2026-03-09", "11:30:00"));
        assertDoesNotThrow(() -> invokeCourseConflict(a));
    }

    @Test
    void courseConflict_无课表_直接放行() {
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of());
        Activity a = activity(1L, dt("2026-03-16", "10:30:00"), dt("2026-03-16", "11:30:00"));
        assertDoesNotThrow(() -> invokeCourseConflict(a));
    }

    @Test
    void courseConflict_活动时间为空_直接放行() {
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of(commonCourse()));
        Activity a = activity(1L, null, null);
        assertDoesNotThrow(() -> invokeCourseConflict(a));
    }

    // ---------- 已报名活动时间冲突 ----------

    @Test
    void registeredConflict_时间重叠_应拒绝() {
        Activity other = activity(99L, dt("2026-03-16", "12:00:00"), dt("2026-03-16", "13:00:00"));
        other.setActivityName("数学建模竞赛");
        when(activityMapper.selectRegisteredByStudent(STUDENT_ID, 1L)).thenReturn(List.of(other));
        Activity a = activity(1L, dt("2026-03-16", "12:30:00"), dt("2026-03-16", "13:30:00"));
        BusinessException ex = assertThrows(BusinessException.class, () -> invokeRegisteredConflict(a));
        assertEquals("活动时间与已报名活动《数学建模竞赛》存在冲突", ex.getMessage());
    }

    @Test
    void registeredConflict_边界相接_不冲突() {
        Activity other = activity(99L, dt("2026-03-16", "12:00:00"), dt("2026-03-16", "13:00:00"));
        other.setActivityName("数学建模竞赛");
        when(activityMapper.selectRegisteredByStudent(STUDENT_ID, 1L)).thenReturn(List.of(other));
        // 13:00 开始，与前一个活动 13:00 结束相接——不冲突
        Activity a = activity(1L, dt("2026-03-16", "13:00:00"), dt("2026-03-16", "14:00:00"));
        assertDoesNotThrow(() -> invokeRegisteredConflict(a));
    }

    @Test
    void registeredConflict_完全错开_不冲突() {
        Activity other = activity(99L, dt("2026-03-16", "12:00:00"), dt("2026-03-16", "13:00:00"));
        other.setActivityName("数学建模竞赛");
        when(activityMapper.selectRegisteredByStudent(STUDENT_ID, 1L)).thenReturn(List.of(other));
        Activity a = activity(1L, dt("2026-03-16", "14:00:00"), dt("2026-03-16", "15:00:00"));
        assertDoesNotThrow(() -> invokeRegisteredConflict(a));
    }

    @Test
    void registeredConflict_无已报名活动_放行() {
        when(activityMapper.selectRegisteredByStudent(STUDENT_ID, 1L)).thenReturn(List.of());
        Activity a = activity(1L, dt("2026-03-16", "12:00:00"), dt("2026-03-16", "13:00:00"));
        assertDoesNotThrow(() -> invokeRegisteredConflict(a));
    }
}
