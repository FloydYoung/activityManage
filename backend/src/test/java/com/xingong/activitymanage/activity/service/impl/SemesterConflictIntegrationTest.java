package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.dto.ActivityKeyChangeDTO;
import com.xingong.activitymanage.activity.dto.ActivityPostponeDTO;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学期外配置对四个业务入口的一致性（报名 / 确认 / 延期 / 关键信息变更）。
 *
 * <p>集成测试的学期基准来自 test profile：2026-09-07 ~ 2027-04-04。
 * 2027-05-10 明确落在学期之外，四个入口都必须在提交时明确失败，
 * 不能返回「无课程冲突」静默放行。</p>
 */
@SpringBootTest
class SemesterConflictIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final LocalDateTime OUT_OF_SEMESTER_START = LocalDateTime.of(2027, 5, 10, 10, 0);
    private static final String OUT_OF_SEMESTER_MESSAGE = "无法完成课程冲突校验";

    @Autowired
    private ActivityService activityService;
    @Autowired
    private RegistrationService registrationService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> fileIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "semester" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "学期配置测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)",
                userId, "SEM" + s);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private long createActivity(long creatorId, LocalDateTime start, LocalDateTime end,
                                LocalDateTime signupStart, LocalDateTime signupEnd) {
        int s = SEQ.incrementAndGet();
        String name = "学期配置活动" + s;
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','慈溪校区',?,?,?,?,100,?,?)",
                name, start.format(FMT), end.format(FMT),
                signupStart.format(FMT), signupEnd.format(FMT), ActivityStatus.PUBLISHED, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    /** 学期外活动：报名时间窗保持开放，确保拒绝只能来自冲突校验 */
    private long createOutOfSemesterActivity(long creatorId) {
        return createActivity(creatorId, OUT_OF_SEMESTER_START, OUT_OF_SEMESTER_START.plusHours(2),
                LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1));
    }

    /** 学期内活动：用于延期 / 关键信息变更的起点 */
    private long createInsideSemesterActivity(long creatorId) {
        LocalDateTime start = LocalDateTime.now().plusDays(10).withNano(0);
        return createActivity(creatorId, start, start.plusHours(2),
                LocalDateTime.now().minusDays(1), start.minusMinutes(1));
    }

    private void register(long activityId, long studentId, int status) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,?)",
                activityId, studentId, status);
    }

    /** 为学生导入一条覆盖学期外日期当天的课程；学期外日期必须先被学期校验拦下 */
    private void importCourseOnOutOfSemesterDate(long ownerId, long studentId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update(
                "INSERT INTO sys_file(original_name, storage_name, storage_path, content_type, file_size, uploader_id) "
                        + "VALUES(?,?,?,?,0,?)",
                "semester.csv", "semester-" + s + ".csv", "test/semester-" + s + ".csv", "text/csv", ownerId);
        Long fileId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_file WHERE storage_name=?", Long.class, "semester-" + s + ".csv");
        fileIds.add(fileId);
        jdbcTemplate.update(
                "INSERT INTO schedule_import(student_id, file_id, import_status, total_count, success_count) "
                        + "VALUES(?,?,2,1,1)", studentId, fileId);
        Long importId = jdbcTemplate.queryForObject(
                "SELECT id FROM schedule_import WHERE student_id=? AND file_id=?", Long.class, studentId, fileId);
        jdbcTemplate.update(
                "INSERT INTO schedule_course(import_id, course_name, weekday, start_section, end_section, "
                        + "start_week, end_week, week_type, classroom) VALUES(?,?,?,1,12,1,60,0,'慈溪1-101')",
                importId, "学期外课程",
                OUT_OF_SEMESTER_START.getDayOfWeek().getValue());
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("semester");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private LocalDateTime activityTime(long activityId, String column) {
        return jdbcTemplate.queryForObject(
                "SELECT " + column + " FROM activity WHERE id=?",
                (rs, rowNum) -> rs.getTimestamp(column).toLocalDateTime(), activityId);
    }

    private int registrationStatus(long activityId, long studentId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE activity_id=? AND student_id=?",
                Integer.class, activityId, studentId);
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_change_log WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='GRADE' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='CLASS' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='SKILL' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", sid);
            jdbcTemplate.update("DELETE FROM schedule_import WHERE student_id=?", sid);
        }
        for (long fid : fileIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE id=?", fid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_notice WHERE user_id=?", uid);
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        activityIds.clear();
        studentIds.clear();
        userIds.clear();
        fileIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 四个入口 ----------

    @Test
    void 报名入口_活动在学期外_明确拒绝且不落库() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        importCourseOnOutOfSemesterDate(ownerId, studentId);
        long activityId = createOutOfSemesterActivity(ownerId);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> registrationService.register(activityId));

        assertTrue(ex.getMessage().contains(OUT_OF_SEMESTER_MESSAGE), "实际：" + ex.getMessage());
        assertTrue(ex.getMessage().contains("2027-05-10"), "实际：" + ex.getMessage());
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND student_id=?",
                Long.class, activityId, studentId), "拒绝后不得写入报名");
    }

    @Test
    void 确认入口_活动在学期外_明确拒绝且保持待确认() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        importCourseOnOutOfSemesterDate(ownerId, studentId);
        long activityId = createOutOfSemesterActivity(ownerId);
        register(activityId, studentId, 2);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> registrationService.confirm(activityId));

        assertTrue(ex.getMessage().contains(OUT_OF_SEMESTER_MESSAGE), "实际：" + ex.getMessage());
        assertEquals(2, registrationStatus(activityId, studentId), "确认失败后应保持待确认");
    }

    @Test
    void 延期入口_改到学期外_明确拒绝且整体回滚() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        importCourseOnOutOfSemesterDate(ownerId, studentId);
        long activityId = createInsideSemesterActivity(ownerId);
        register(activityId, studentId, 1);
        LocalDateTime oldStart = activityTime(activityId, "start_time");
        LocalDateTime oldEnd = activityTime(activityId, "end_time");

        ActivityPostponeDTO dto = new ActivityPostponeDTO();
        dto.setStartTime(OUT_OF_SEMESTER_START);
        dto.setEndTime(OUT_OF_SEMESTER_START.plusHours(2));
        dto.setReason("改到学期外日期");

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.postpone(activityId, dto));

        assertTrue(ex.getMessage().contains(OUT_OF_SEMESTER_MESSAGE), "实际：" + ex.getMessage());
        assertEquals(oldStart, activityTime(activityId, "start_time"), "失败后开始时间必须回滚");
        assertEquals(oldEnd, activityTime(activityId, "end_time"), "失败后结束时间必须回滚");
        assertEquals(1, registrationStatus(activityId, studentId), "失败后报名状态必须回滚");
    }

    @Test
    void 关键信息变更入口_改到学期外_明确拒绝且整体回滚() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        importCourseOnOutOfSemesterDate(ownerId, studentId);
        long activityId = createInsideSemesterActivity(ownerId);
        register(activityId, studentId, 1);
        LocalDateTime oldStart = activityTime(activityId, "start_time");
        LocalDateTime oldEnd = activityTime(activityId, "end_time");

        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setStartTime(OUT_OF_SEMESTER_START);
        dto.setEndTime(OUT_OF_SEMESTER_START.plusHours(2));
        dto.setReason("改到学期外日期");

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.changeKeyInfo(activityId, dto));

        assertTrue(ex.getMessage().contains(OUT_OF_SEMESTER_MESSAGE), "实际：" + ex.getMessage());
        assertEquals(oldStart, activityTime(activityId, "start_time"), "失败后开始时间必须回滚");
        assertEquals(oldEnd, activityTime(activityId, "end_time"), "失败后结束时间必须回滚");
        assertEquals(1, registrationStatus(activityId, studentId), "失败后报名状态必须回滚");
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=?",
                Long.class, activityId), "失败后变更历史必须回滚");
    }
}
