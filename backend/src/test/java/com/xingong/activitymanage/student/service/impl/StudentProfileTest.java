package com.xingong.activitymanage.student.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.student.service.StudentProfileService;
import com.xingong.activitymanage.student.vo.ActivityTypeCountVO;
import com.xingong.activitymanage.student.vo.StudentProfileVO;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学生画像测试（Phase 13-3）：全部字段实时聚合，不落库。
 */
@SpringBootTest
class StudentProfileTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 班级 3 = 计科2301 → 2023级(grade 3) → 计算机科学与技术(major 5) */
    private static final long CLASS_ID = 3L;

    @Autowired
    private StudentProfileService studentProfileService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> fileIds = new ArrayList<>();
    private final List<Long> importIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p13prof" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P13画像测试学生");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,?)",
                userId, "P13P" + s, CLASS_ID);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private long createActivity(long creatorId, long typeId, int status) {
        int s = SEQ.incrementAndGet();
        String name = "P13画像活动" + s;
        String start = LocalDateTime.now().minusDays(10).format(FMT);
        String end = LocalDateTime.now().minusDays(9).format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,?,'测试','慈溪校区',?,?,NULL,?,100,?,?)",
                name, typeId, start, end, start, status, creatorId);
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
        jdbcTemplate.update(
                "INSERT INTO evaluation(registration_id, rating, content, create_time) VALUES(?,?,'测试评价',NOW())",
                registrationId, rating);
    }

    private void addScheduleCourse(long studentId, long uploaderId) {
        jdbcTemplate.update("INSERT INTO sys_file(original_name, storage_name, storage_path, file_size, uploader_id) "
                + "VALUES('t.xls','t.xls','upload/t.xls',1,?)", uploaderId);
        Long fileId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM sys_file", Long.class);
        fileIds.add(fileId);
        jdbcTemplate.update("INSERT INTO schedule_import(student_id, file_id, import_status, total_count, "
                + "success_count, fail_count) VALUES(?,?,1,1,1,0)", studentId, fileId);
        Long importId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM schedule_import", Long.class);
        importIds.add(importId);
        jdbcTemplate.update("INSERT INTO schedule_course(import_id, course_name, weekday, "
                + "start_section, end_section, start_week, end_week, week_type) VALUES(?,'测试课程',1,1,2,1,16,0)",
                importId);
    }

    private void addTag(long studentId, long tagId) {
        jdbcTemplate.update("INSERT INTO student_tag(student_id, tag_id) VALUES(?,?)", studentId, tagId);
    }

    private void setAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p13prof");
        loginUser.setRoles(List.of("STUDENT"));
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
            jdbcTemplate.update("DELETE FROM student_tag WHERE student_id=?", sid);
            jdbcTemplate.update("DELETE FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", sid);
            jdbcTemplate.update("DELETE FROM schedule_import WHERE student_id=?", sid);
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long fid : fileIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE id=?", fid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        activityIds.clear();
        studentIds.clear();
        userIds.clear();
        fileIds.clear();
        importIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 1. 基础信息 ----------

    @Test
    void 基础信息正确() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);

        StudentProfileVO vo = studentProfileService.getMyProfile();

        assertNotNull(vo.getStudentNo());
        assertNotNull(vo.getStudentName());
        assertEquals("计算机科学与技术", vo.getMajorName(), "专业应由 班级→年级→专业 派生");
        assertEquals("2023级", vo.getGradeName());
        assertEquals("计科2301", vo.getClassName());
    }

    // ---------- 2/3. 标签 ----------

    @Test
    void 标签正确且区分兴趣与技能() {
        long userId = createUser();
        long studentId = createStudent(userId);
        Long interestId = jdbcTemplate.queryForObject(
                "SELECT id FROM tag WHERE tag_type=? ORDER BY id LIMIT 1", Long.class, TagType.INTEREST);
        Long skillId = jdbcTemplate.queryForObject(
                "SELECT id FROM tag WHERE tag_type=? ORDER BY id LIMIT 1", Long.class, TagType.SKILL);
        addTag(studentId, interestId);
        addTag(studentId, skillId);
        setAuth(userId);

        StudentProfileVO vo = studentProfileService.getMyProfile();

        assertEquals(1, vo.getInterestTags().size());
        assertEquals(interestId, vo.getInterestTags().get(0).getId());
        assertEquals(1, vo.getSkillTags().size());
        assertEquals(skillId, vo.getSkillTags().get(0).getId());
    }

    @Test
    void 无标签时返回空数组() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);

        StudentProfileVO vo = studentProfileService.getMyProfile();

        assertNotNull(vo.getInterestTags());
        assertNotNull(vo.getSkillTags());
        assertTrue(vo.getInterestTags().isEmpty());
        assertTrue(vo.getSkillTags().isEmpty());
    }

    // ---------- 4. 历史活动统计 ----------

    @Test
    void 历史活动统计正确() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        // 已结束(4) 两条（分属两种类型）、已发布(2) 一条、已取消(5) 一条、报名已取消(status=0) 一条
        long endedA = createActivity(creatorId, 1L, 4);
        long endedB = createActivity(creatorId, 2L, 4);
        long published = createActivity(creatorId, 2L, 2);
        long cancelled = createActivity(creatorId, 2L, 5);
        long cancelledReg = createActivity(creatorId, 2L, 2);
        long regA = createRegistration(endedA, studentId, 1);
        createRegistration(endedB, studentId, 1);
        createRegistration(published, studentId, 1);
        createRegistration(cancelled, studentId, 1);
        createRegistration(cancelledReg, studentId, 0);
        addAttendance(regA, creatorId);
        setAuth(userId);

        StudentProfileVO vo = studentProfileService.getMyProfile();

        assertEquals(4, vo.getRegisteredCount(), "有效报名(status=1) 4 条，已取消的不计");
        assertEquals(2, vo.getCompletedCount(), "已结束活动 2 条");
        assertEquals(1, vo.getCheckedInCount());
        assertEquals(2, vo.getTypeDistribution().size(), "已结束活动覆盖 2 种类型");
        ActivityTypeCountVO first = vo.getTypeDistribution().get(0);
        assertNotNull(first.getTypeName());
    }

    @Test
    void 无历史活动时统计为0() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);

        StudentProfileVO vo = studentProfileService.getMyProfile();

        assertEquals(0, vo.getRegisteredCount());
        assertEquals(0, vo.getCompletedCount());
        assertEquals(0, vo.getCheckedInCount());
        assertNotNull(vo.getTypeDistribution());
        assertTrue(vo.getTypeDistribution().isEmpty());
    }

    // ---------- 5. 评价 ----------

    @Test
    void 评价数量与平均分正确() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        long a = createActivity(creatorId, 1L, 4);
        long b = createActivity(creatorId, 2L, 4);
        long regA = createRegistration(a, studentId, 1);
        long regB = createRegistration(b, studentId, 1);
        addEvaluation(regA, 4);
        addEvaluation(regB, 5);
        setAuth(userId);

        StudentProfileVO vo = studentProfileService.getMyProfile();

        assertEquals(2, vo.getEvaluationCount());
        assertEquals(4.5, vo.getAverageRating(), 0.001);
    }

    @Test
    void 无评价时数量为0且平均分为0() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);

        StudentProfileVO vo = studentProfileService.getMyProfile();

        assertEquals(0, vo.getEvaluationCount());
        assertEquals(0D, vo.getAverageRating(), 0.001);
    }

    // ---------- 6. 课表状态 ----------

    @Test
    void 未导入课表时hasSchedule为false() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);

        assertFalse(studentProfileService.getMyProfile().isHasSchedule());
    }

    @Test
    void 已导入课表时hasSchedule为true() {
        long userId = createUser();
        long studentId = createStudent(userId);
        addScheduleCourse(studentId, userId);
        setAuth(userId);

        assertTrue(studentProfileService.getMyProfile().isHasSchedule());
    }

    // ---------- 隔离 ----------

    @Test
    void 只能查看本人画像() {
        long userIdA = createUser();
        long studentA = createStudent(userIdA);
        long userIdB = createUser();
        createStudent(userIdB);

        long creatorId = createUser();
        long activityId = createActivity(creatorId, 1L, 4);
        createRegistration(activityId, studentA, 1);

        setAuth(userIdB);
        StudentProfileVO voB = studentProfileService.getMyProfile();

        assertEquals(0, voB.getRegisteredCount(), "B 不应看到 A 的报名记录");
    }
}
