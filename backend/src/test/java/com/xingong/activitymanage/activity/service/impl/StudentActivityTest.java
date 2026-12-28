package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.dto.StudentActivityQuery;
import com.xingong.activitymanage.activity.service.StudentActivityService;
import com.xingong.activitymanage.activity.vo.StudentActivityVO;
import com.xingong.activitymanage.common.result.PageResult;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 10 学生历史活动记录测试。
 */
@SpringBootTest
class StudentActivityTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private StudentActivityService studentActivityService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();

    // ---------- 数据准备 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p10su" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P10测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        String no = "P10S" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)", userId, no);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private long createActivity(long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P10记录活动" + s;
        String start = LocalDateTime.now().minusDays(3).format(FMT);
        String end = LocalDateTime.now().minusDays(2).format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','慈溪校区',?,?,NULL,?,100,2,?)",
                name, start, end, start, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    /** 指定类型、状态与开始时间的活动（用于热门/即将开始等条件查询） */
    private long createActivityAt(long creatorId, long typeId, int status, LocalDateTime start) {
        int s = SEQ.incrementAndGet();
        String name = "P10条件活动" + s;
        String startText = start.format(FMT);
        String endText = start.plusHours(2).format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,?,'测试','慈溪校区',?,?,NULL,?,100,?,?)",
                name, typeId, startText, endText, startText, status, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private long createRegistration(long activityId, long studentId, int status) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,?)",
                activityId, studentId, status);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?", Long.class, activityId, studentId);
    }

    private void addAttendance(long registrationId, long operatorUserId) {
        jdbcTemplate.update("INSERT INTO attendance(registration_id, check_time, operator_id) VALUES(?, NOW(), ?)",
                registrationId, operatorUserId);
    }

    private void addEvaluation(long registrationId, int rating) {
        jdbcTemplate.update("INSERT INTO evaluation(registration_id, rating, content, create_time) VALUES(?,?,'测试评价',NOW())",
                registrationId, rating);
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p10s");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM evaluation WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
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
        SecurityContextHolder.clearContext();
    }

    // ---------- 场景 ----------

    @Test
    void 查询本人活动记录() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId);
        createRegistration(activityId, studentId, 1);

        setAuth(studentUserId, "STUDENT");
        StudentActivityQuery query = new StudentActivityQuery();
        PageResult<StudentActivityVO> page = studentActivityService.page(query);

        assertEquals(1, page.getTotal());
        StudentActivityVO vo = page.getRows().get(0);
        assertEquals(activityId, vo.getActivityId());
        assertEquals(1, vo.getRegistrationStatus());
    }

    @Test
    void 无数据() {
        long studentUserId = createUser();
        createStudent(studentUserId);

        setAuth(studentUserId, "STUDENT");
        StudentActivityQuery query = new StudentActivityQuery();
        PageResult<StudentActivityVO> page = studentActivityService.page(query);
        assertEquals(0, page.getTotal());
    }

    @Test
    void 分页() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        for (int i = 0; i < 3; i++) {
            createRegistration(createActivity(ownerId), studentId, 1);
        }

        setAuth(studentUserId, "STUDENT");
        StudentActivityQuery query = new StudentActivityQuery();
        query.setPageNum(1);
        query.setPageSize(2);
        PageResult<StudentActivityVO> page = studentActivityService.page(query);
        assertEquals(3, page.getTotal());
        assertEquals(2, page.getRows().size());
    }

    @Test
    void 有签到() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId);
        long regId = createRegistration(activityId, studentId, 1);
        addAttendance(regId, studentUserId);

        setAuth(studentUserId, "STUDENT");
        StudentActivityQuery query = new StudentActivityQuery();
        PageResult<StudentActivityVO> page = studentActivityService.page(query);

        StudentActivityVO vo = page.getRows().get(0);
        assertTrue(vo.getAttendanceStatus(), "应已签到");
        assertNotNull(vo.getCheckTime(), "应有签到时间");
    }

    @Test
    void 有评价() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId);
        long regId = createRegistration(activityId, studentId, 1);
        addEvaluation(regId, 5);

        setAuth(studentUserId, "STUDENT");
        StudentActivityQuery query = new StudentActivityQuery();
        PageResult<StudentActivityVO> page = studentActivityService.page(query);

        StudentActivityVO vo = page.getRows().get(0);
        assertTrue(vo.getEvaluationStatus(), "应已评价");
        assertEquals(5, vo.getRating());
    }

    @Test
    void 取消报名记录() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId);
        createRegistration(activityId, studentId, 0);

        setAuth(studentUserId, "STUDENT");
        StudentActivityQuery query = new StudentActivityQuery();
        PageResult<StudentActivityVO> page = studentActivityService.page(query);

        assertEquals(1, page.getTotal());
        StudentActivityVO vo = page.getRows().get(0);
        assertEquals(0, vo.getRegistrationStatus());
        assertFalse(vo.getAttendanceStatus());
        assertNull(vo.getCheckTime());
    }

    @Test
    void 我的报名包含延期后待确认() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(createActivity(ownerId), studentId, 1);
        long pendingActivity = createActivity(ownerId);
        createRegistration(pendingActivity, studentId, 2);

        setAuth(studentUserId, "STUDENT");
        StudentActivityQuery query = new StudentActivityQuery();
        query.setStatus(1);
        query.setIncludePending(true);
        PageResult<StudentActivityVO> page = studentActivityService.page(query);
        assertEquals(2, page.getTotal(), "我的报名应同时包含有效与待确认记录");

        StudentActivityQuery strict = new StudentActivityQuery();
        strict.setStatus(1);
        assertEquals(1, studentActivityService.page(strict).getTotal(),
                "未开启 includePending 时仍只返回已报名");
    }

    @Test
    void 即将开始只返回已成功报名且未开始的活动并按时间升序() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long otherUserId = createUser();
        long otherStudentId = createStudent(otherUserId);

        LocalDateTime now = LocalDateTime.now();
        long soon = createActivityAt(ownerId, 1, 2, now.plusHours(2));
        createRegistration(soon, studentId, 1);
        long later = createActivityAt(ownerId, 1, 2, now.plusDays(3));
        createRegistration(later, studentId, 1);

        // 以下都不应出现在「即将开始」里
        long past = createActivityAt(ownerId, 1, 2, now.minusDays(1));
        createRegistration(past, studentId, 1);
        long canceled = createActivityAt(ownerId, 1, 5, now.plusDays(1));
        createRegistration(canceled, studentId, 1);
        long ended = createActivityAt(ownerId, 1, 4, now.plusDays(1));
        createRegistration(ended, studentId, 1);
        long archived = createActivityAt(ownerId, 1, 6, now.plusDays(1));
        createRegistration(archived, studentId, 1);
        long pending = createActivityAt(ownerId, 1, 2, now.plusDays(1));
        createRegistration(pending, studentId, 2);
        long othersActivity = createActivityAt(ownerId, 1, 2, now.plusDays(1));
        createRegistration(othersActivity, otherStudentId, 1);

        setAuth(studentUserId, "STUDENT");
        StudentActivityQuery query = new StudentActivityQuery();
        query.setStatus(1);
        query.setUpcoming(true);
        query.setPageSize(20);
        PageResult<StudentActivityVO> page = studentActivityService.page(query);

        assertEquals(2, page.getTotal(), "只含本人已成功报名且未开始的活动");
        assertEquals(soon, page.getRows().get(0).getActivityId(), "最近开始的活动排在前面");
        assertEquals(later, page.getRows().get(1).getActivityId(), "按开始时间升序");
        assertEquals("慈溪校区", page.getRows().get(0).getLocation(), "返回活动地点用于首页展示");
    }

    @Test
    void 我的报名按活动类型筛选() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long typeOne = createActivityAt(ownerId, 1, 2, LocalDateTime.now().minusDays(1));
        createRegistration(typeOne, studentId, 1);
        long typeTwo = createActivityAt(ownerId, 2, 2, LocalDateTime.now().minusDays(1));
        createRegistration(typeTwo, studentId, 1);

        setAuth(studentUserId, "STUDENT");
        StudentActivityQuery query = new StudentActivityQuery();
        query.setStatus(1);
        query.setActivityTypeId(1L);
        PageResult<StudentActivityVO> page = studentActivityService.page(query);

        assertEquals(1, page.getTotal(), "类型筛选在服务端完成，不是只过滤当前页");
        assertEquals(typeOne, page.getRows().get(0).getActivityId());
    }

    @Test
    void 不能查询其他学生() {
        long ownerId = createUser();
        long studentAUserId = createUser();
        long studentAId = createStudent(studentAUserId);
        long activityAId = createActivity(ownerId);
        createRegistration(activityAId, studentAId, 1);

        long studentBUserId = createUser();
        long studentBId = createStudent(studentBUserId);
        long activityBId = createActivity(ownerId);
        createRegistration(activityBId, studentBId, 1);

        setAuth(studentAUserId, "STUDENT");
        StudentActivityQuery query = new StudentActivityQuery();
        PageResult<StudentActivityVO> page = studentActivityService.page(query);

        assertEquals(1, page.getTotal(), "只能查到自己的记录");
        assertEquals(activityAId, page.getRows().get(0).getActivityId(), "不包含他人活动");
    }
}
