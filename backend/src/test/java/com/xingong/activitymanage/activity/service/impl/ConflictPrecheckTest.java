package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.service.ActivityOrganizationService;

import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.AttendanceMapper;
import com.xingong.activitymanage.activity.mapper.RegistrationMapper;
import com.xingong.activitymanage.activity.service.ConflictDetector;
import com.xingong.activitymanage.activity.vo.ConflictCheckVO;
import com.xingong.activitymanage.activity.vo.ConflictVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.schedule.config.SemesterProperties;
import com.xingong.activitymanage.schedule.constant.ScheduleConstants;
import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.mapper.ScheduleMapper;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 报名冲突预检接口（ConflictCheckVO）单元测试。
 *
 * <p>与 {@link ConflictDetectionTest} 互补：那个测的是报名时「快速失败」的私有方法，
 * 这里测的是预先返回全部冲突的 checkConflict；两者共用同一套检测逻辑，
 * 故 message 必须完全一致（预检看到的 = 提交时的）。</p>
 */
class ConflictPrecheckTest {

    private static final Long USER_ID = 1L;
    private static final Long STUDENT_ID = 3L;
    private static final Long ACTIVITY_ID = 100L;
    private static final LocalDate SEMESTER_START = LocalDate.of(2026, 3, 2);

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
        service = new RegistrationServiceImpl(registrationMapper, activityMapper,
                mock(ActivityOrganizationService.class), studentMapper,
                attendanceMapper, new ConflictDetector(scheduleMapper, activityMapper,
                        new SemesterProperties(SEMESTER_START, 20)));

        StudentVO student = new StudentVO();
        student.setId(STUDENT_ID);
        when(studentMapper.selectByUserId(USER_ID)).thenReturn(student);
        when(activityMapper.selectRegisteredByStudent(STUDENT_ID, ACTIVITY_ID)).thenReturn(List.of());

        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(USER_ID);
        loginUser.setUsername("precheck");
        loginUser.setRoles(List.of("STUDENT"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ---------- 工具 ----------

    private ScheduleCourse course(String name, int weekday, int startSection, int endSection,
                                  int startWeek, int endWeek, int weekType, String classroom) {
        ScheduleCourse c = new ScheduleCourse();
        c.setCourseName(name);
        c.setWeekday(weekday);
        c.setStartSection(startSection);
        c.setEndSection(endSection);
        c.setStartWeek(startWeek);
        c.setEndWeek(endWeek);
        c.setWeekType(weekType);
        c.setClassroom(classroom);
        return c;
    }

    private static LocalDateTime dt(String date, String time) {
        return LocalDateTime.parse(date + "T" + time);
    }

    private void givenActivity(LocalDateTime start, LocalDateTime end) {
        Activity a = new Activity();
        a.setId(ACTIVITY_ID);
        a.setActivityName("预检活动");
        a.setStartTime(start);
        a.setEndTime(end);
        when(activityMapper.selectById(ACTIVITY_ID)).thenReturn(a);
    }

    private void givenCourses(List<ScheduleCourse> courses) {
        when(scheduleMapper.selectCoursesByStudentId(STUDENT_ID)).thenReturn(courses);
    }

    // ---------- 用例 ----------

    @Test
    void 无冲突_返回空列表且标记已导入课表() {
        givenCourses(List.of(course("大型网络应用与开发", 1, 1, 4, 1, 16,
                ScheduleConstants.WEEK_TYPE_ALL, "8号楼305")));
        // 周一第 3 周，午休 12:00-13:00，与 1-4 节不重叠
        givenActivity(dt("2026-03-16", "12:00:00"), dt("2026-03-16", "13:00:00"));

        ConflictCheckVO vo = service.checkConflict(ACTIVITY_ID);

        assertTrue(vo.getHasSchedule(), "已导入课表");
        assertTrue(vo.getConflicts().isEmpty(), "应无冲突");
    }

    @Test
    void 课程冲突_返回课程项且文案与报名拒绝一致() {
        givenCourses(List.of(course("大型网络应用与开发", 1, 1, 4, 1, 16,
                ScheduleConstants.WEEK_TYPE_ALL, "8号楼305(数据分析实验室)")));
        givenActivity(dt("2026-03-16", "10:30:00"), dt("2026-03-16", "11:30:00"));

        ConflictCheckVO vo = service.checkConflict(ACTIVITY_ID);

        assertEquals(1, vo.getConflicts().size());
        ConflictVO c = vo.getConflicts().get(0);
        assertEquals(ConflictVO.TYPE_COURSE, c.getType());
        assertEquals("大型网络应用与开发", c.getName());
        assertEquals("星期一 第1-4节 · 8号楼305(数据分析实验室)", c.getDetail());
        assertEquals("活动时间与课程《大型网络应用与开发》存在冲突", c.getMessage());
    }

    @Test
    void 已报名活动冲突_返回活动项且文案与报名拒绝一致() {
        givenCourses(List.of());
        Activity other = new Activity();
        other.setId(99L);
        other.setActivityName("数学建模竞赛");
        other.setStartTime(dt("2026-03-16", "12:00:00"));
        other.setEndTime(dt("2026-03-16", "13:00:00"));
        when(activityMapper.selectRegisteredByStudent(STUDENT_ID, ACTIVITY_ID)).thenReturn(List.of(other));
        givenActivity(dt("2026-03-16", "12:30:00"), dt("2026-03-16", "13:30:00"));

        ConflictCheckVO vo = service.checkConflict(ACTIVITY_ID);

        assertEquals(1, vo.getConflicts().size());
        ConflictVO c = vo.getConflicts().get(0);
        assertEquals(ConflictVO.TYPE_ACTIVITY, c.getType());
        assertEquals("数学建模竞赛", c.getName());
        assertEquals("2026-03-16 12:00:00 ~ 2026-03-16 13:00:00", c.getDetail());
        assertEquals("活动时间与已报名活动《数学建模竞赛》存在冲突", c.getMessage());
    }

    @Test
    void 未导入课表_标记未导入且无课程冲突() {
        givenCourses(List.of());
        givenActivity(dt("2026-03-16", "10:30:00"), dt("2026-03-16", "11:30:00"));

        ConflictCheckVO vo = service.checkConflict(ACTIVITY_ID);

        assertFalse(vo.getHasSchedule(), "未导入课表");
        assertTrue(vo.getConflicts().isEmpty(), "无课表时无法判定课程冲突");
    }

    @Test
    void 两类冲突同时存在_课程冲突排在前面() {
        givenCourses(List.of(course("操作系统", 1, 1, 4, 1, 16,
                ScheduleConstants.WEEK_TYPE_ALL, "2号楼405")));
        Activity other = new Activity();
        other.setId(99L);
        other.setActivityName("数学建模竞赛");
        other.setStartTime(dt("2026-03-16", "12:00:00"));
        other.setEndTime(dt("2026-03-16", "13:00:00"));
        when(activityMapper.selectRegisteredByStudent(STUDENT_ID, ACTIVITY_ID)).thenReturn(List.of(other));
        // 10:30-12:30 同时压到 1-4 节和已报名活动
        givenActivity(dt("2026-03-16", "10:30:00"), dt("2026-03-16", "12:30:00"));

        ConflictCheckVO vo = service.checkConflict(ACTIVITY_ID);

        assertEquals(2, vo.getConflicts().size());
        assertEquals(ConflictVO.TYPE_COURSE, vo.getConflicts().get(0).getType(), "课程冲突在前");
        assertEquals(ConflictVO.TYPE_ACTIVITY, vo.getConflicts().get(1).getType());
    }

    @Test
    void 单周课程_偶数周不冲突() {
        givenCourses(List.of(course("操作系统", 4, 3, 4, 1, 15,
                ScheduleConstants.WEEK_TYPE_ODD, "2号楼405")));
        // 周四第 2 周（偶数）
        givenActivity(dt("2026-03-12", "10:30:00"), dt("2026-03-12", "11:00:00"));

        ConflictCheckVO vo = service.checkConflict(ACTIVITY_ID);

        assertTrue(vo.getConflicts().isEmpty(), "单周课程在偶数周不生效");
    }

    @Test
    void 学期外活动_预检明确报错而不是返回空冲突() {
        givenCourses(List.of(course("操作系统", 1, 1, 4, 1, 16,
                ScheduleConstants.WEEK_TYPE_ALL, "2号楼405")));
        // 2026-09-01 不在春季学期（2026-03-02 ~ 2026-07-19）内
        givenActivity(dt("2026-09-01", "10:30:00"), dt("2026-09-01", "11:30:00"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.checkConflict(ACTIVITY_ID));

        assertTrue(ex.getMessage().contains("无法完成课程冲突校验"), "实际：" + ex.getMessage());
    }

    @Test
    void 活动不存在_抛业务异常() {
        when(activityMapper.selectById(ACTIVITY_ID)).thenReturn(null);

        assertThrows(BusinessException.class, () -> service.checkConflict(ACTIVITY_ID));
    }
}
