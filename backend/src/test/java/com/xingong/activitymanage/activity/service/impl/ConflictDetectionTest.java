package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.service.ActivityOrganizationService;

import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.AttendanceMapper;
import com.xingong.activitymanage.activity.mapper.RegistrationMapper;
import com.xingong.activitymanage.activity.service.ConflictDetector;
import com.xingong.activitymanage.activity.vo.ConflictVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.schedule.config.SemesterProperties;
import com.xingong.activitymanage.schedule.constant.ScheduleConstants;
import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.mapper.ScheduleMapper;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Phase 9.3 课程时间冲突 / 已报名活动时间冲突 单元测试。
 *
 * <p>测试显式构造学期基准，不依赖任何固定业务日期：
 * 既有用例使用 2026 春季学期（第 1 周周一 = 2026-03-02），
 * 跨天 / 跨周 / 学期外用例使用 2026 秋季学期（第 1 周周一 = 2026-09-07）。</p>
 */
class ConflictDetectionTest {

    private static final Long STUDENT_ID = 3L;
    private static final LocalDate SPRING_START = LocalDate.of(2026, 3, 2);
    private static final LocalDate FALL_START = LocalDate.of(2026, 9, 7);

    private ScheduleMapper scheduleMapper;
    private ActivityMapper activityMapper;
    private RegistrationServiceImpl service;

    @BeforeEach
    void setUp() {
        scheduleMapper = mock(ScheduleMapper.class);
        activityMapper = mock(ActivityMapper.class);
        RegistrationMapper registrationMapper = mock(RegistrationMapper.class);
        StudentMapper studentMapper = mock(StudentMapper.class);
        AttendanceMapper attendanceMapper = mock(AttendanceMapper.class);
        ConflictDetector conflictDetector = new ConflictDetector(scheduleMapper, activityMapper,
                new SemesterProperties(SPRING_START, 20));
        service = new RegistrationServiceImpl(registrationMapper, activityMapper,
                mock(ActivityOrganizationService.class), studentMapper,
                attendanceMapper, conflictDetector);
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

    private ConflictDetector fallDetector() {
        return new ConflictDetector(scheduleMapper, activityMapper, new SemesterProperties(FALL_START, 20));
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

    // ---------- 可配置学期：秋季学期不再被硬编码的春季基准跳过 ----------

    @Test
    void courseConflict_秋季学期_按配置计算周次不再跳过() {
        ScheduleCourse c = course("数据结构", 1, 1, 4, 1, 16, ScheduleConstants.WEEK_TYPE_ALL);
        // 2026-10-19 是秋季学期（2026-09-07 起）第 7 周星期一
        Activity a = activity(1L, dt("2026-10-19", "10:30:00"), dt("2026-10-19", "11:30:00"));

        List<ConflictVO> conflicts = fallDetector().courseConflicts(a, List.of(c));

        assertEquals(1, conflicts.size(), "秋季学期内的课程必须参与冲突判定");
        assertEquals("活动时间与课程《数据结构》存在冲突", conflicts.get(0).getMessage());
    }

    // ---------- 跨天 / 跨午夜 / 跨周 ----------

    @Test
    void courseConflict_跨天活动_次日早课必须检出() {
        // 周六 1-4 节（08:40-11:45），1-16 周
        ScheduleCourse saturday = course("大学物理", 6, 1, 4, 1, 16, ScheduleConstants.WEEK_TYPE_ALL);
        // 周五 18:00 → 周六 12:00：按天拆开后，周六上午与课程重叠
        Activity a = activity(1L, dt("2026-10-23", "18:00:00"), dt("2026-10-24", "12:00:00"));

        List<ConflictVO> conflicts = fallDetector().courseConflicts(a, List.of(saturday));

        assertEquals(1, conflicts.size(), "不能只看开始日而漏掉次日早课");
        assertTrue(conflicts.get(0).getDetail().startsWith("星期六"), "实际：" + conflicts.get(0).getDetail());
    }

    @Test
    void courseConflict_跨天活动_次日无课则不误报() {
        ScheduleCourse friday = course("大学物理", 5, 1, 4, 1, 16, ScheduleConstants.WEEK_TYPE_ALL);
        Activity a = activity(1L, dt("2026-10-23", "18:00:00"), dt("2026-10-24", "12:00:00"));

        assertTrue(fallDetector().courseConflicts(a, List.of(friday)).isEmpty(),
                "周五课程已在上课前结束，活动从 18:00 开始，不冲突");
    }

    @Test
    void courseConflict_跨周活动_按每一天所在周判定() {
        // 仅第 8 周生效的周一课程；活动从第 7 周周五跨到第 8 周周一
        ScheduleCourse week8 = course("编译原理", 1, 1, 4, 8, 8, ScheduleConstants.WEEK_TYPE_ALL);
        Activity a = activity(1L, dt("2026-10-23", "18:00:00"), dt("2026-10-26", "12:00:00"));

        List<ConflictVO> conflicts = fallDetector().courseConflicts(a, List.of(week8));

        assertEquals(1, conflicts.size(), "结束日所在周必须用结束日重新计算，不能沿用开始日周次");
    }

    @Test
    void courseConflict_跨周多日活动_同一课程只报一次() {
        ScheduleCourse friday = course("高等数学", 5, 1, 4, 1, 16, ScheduleConstants.WEEK_TYPE_ALL);
        // 覆盖第 6/7/8 周三个周五（10-16 18:00 起，10-23 全天，10-30 12:00 止）
        Activity a = activity(1L, dt("2026-10-16", "18:00:00"), dt("2026-10-30", "12:00:00"));

        assertEquals(1, fallDetector().courseConflicts(a, List.of(friday)).size(),
                "同一门课重复命中时只保留一条冲突");
    }

    @Test
    void courseConflict_跨午夜结束于零点_次日不参与判定() {
        ScheduleCourse saturday = course("大学物理", 6, 1, 4, 1, 16, ScheduleConstants.WEEK_TYPE_ALL);
        // 周五 18:00 → 周六 00:00：周六没有被实际覆盖，不应因周六课程误报
        Activity a = activity(1L, dt("2026-10-23", "18:00:00"), dt("2026-10-24", "00:00:00"));

        assertTrue(fallDetector().courseConflicts(a, List.of(saturday)).isEmpty());
    }

    // ---------- 学期外：不得静默返回无冲突 ----------

    @Test
    void courseConflict_学期外_明确报错而不是静默放行() {
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of(commonCourse()));
        // 2026-09-01 在春季学期（2026-03-02 ~ 2026-07-19）之外
        Activity a = activity(1L, dt("2026-09-01", "10:30:00"), dt("2026-09-01", "11:30:00"));

        BusinessException ex = assertThrows(BusinessException.class, () -> invokeCourseConflict(a));
        assertTrue(ex.getMessage().contains("无法完成课程冲突校验"), "实际：" + ex.getMessage());
        assertTrue(ex.getMessage().contains("2026-09-01"), "提示应包含具体日期，便于排查：" + ex.getMessage());
    }

    @Test
    void courseConflict_跨到学期外_同样明确报错() {
        ScheduleCourse monday = course("大型网络应用与开发", 1, 1, 4, 1, 16, ScheduleConstants.WEEK_TYPE_ALL);
        // 活动从学期内（2026-07-17 周五）跨到学期外（2026-07-20 周一，春季学期止于 07-19）
        Activity a = activity(1L, dt("2026-07-17", "18:00:00"), dt("2026-07-20", "12:00:00"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> springDetector().courseConflicts(a, List.of(monday)));
        assertTrue(ex.getMessage().contains("无法完成课程冲突校验"), "实际：" + ex.getMessage());
        assertTrue(ex.getMessage().contains("2026-07-20"), "实际：" + ex.getMessage());
    }

    @Test
    void courseConflict_无课表时学期外不产生冲突项() {
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(List.of());
        Activity a = activity(1L, dt("2026-09-01", "10:30:00"), dt("2026-09-01", "11:30:00"));
        // 无课表时没有可判定的课程，接口会以 hasSchedule=false 如实告知；
        // 这不是「用学期外数据得出无冲突结论」。
        assertDoesNotThrow(() -> invokeCourseConflict(a));
    }

    private ConflictDetector springDetector() {
        return new ConflictDetector(scheduleMapper, activityMapper, new SemesterProperties(SPRING_START, 20));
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
