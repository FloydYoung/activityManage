package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.dto.EvaluationCreateDTO;
import com.xingong.activitymanage.activity.dto.EvaluationQuery;
import com.xingong.activitymanage.activity.service.EvaluationService;
import com.xingong.activitymanage.activity.vo.EvaluationStatsVO;
import com.xingong.activitymanage.activity.vo.MyEvaluationVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.security.LoginUser;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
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
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 10 评价模块测试。
 */
@SpringBootTest
class EvaluationTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private EvaluationService evaluationService;

    @Autowired
    private Validator validator;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> registrationIds = new ArrayList<>();

    // ---------- 数据准备 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p10eu" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P10测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        String no = "P10E" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)", userId, no);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    /** 已结束活动（now >= end_time），供评价测试使用 */
    private long createEndedActivity(long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P10评价活动" + s;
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

    /** 未结束活动（now < end_time） */
    private long createOngoingActivity(long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P10未结束活动" + s;
        String start = LocalDateTime.now().minusDays(1).format(FMT);
        String end = LocalDateTime.now().plusDays(1).format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','慈溪校区',?,?,NULL,?,100,2,?)",
                name, start, end, start, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private long createActivity(int status, long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P10状态活动" + s;
        String start = LocalDateTime.now().minusDays(3).format(FMT);
        String end = LocalDateTime.now().minusDays(2).format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','慈溪校区',?,?,NULL,?,100,?,?)",
                name, start, end, start, status, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private long createRegistration(long activityId, long studentId, int status) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,?)",
                activityId, studentId, status);
        Long rid = jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?", Long.class, activityId, studentId);
        registrationIds.add(rid);
        return rid;
    }

    /** 写入签到记录（D2 起评价前置要求已签到） */
    private void createAttendance(long registrationId, long operatorId) {
        jdbcTemplate.update("INSERT INTO attendance(registration_id, check_time, operator_id) VALUES(?, NOW(), ?)",
                registrationId, operatorId);
    }

    private void createEvaluation(long registrationId, int rating, String content) {
        jdbcTemplate.update("INSERT INTO evaluation(registration_id, rating, content) VALUES(?,?,?)",
                registrationId, rating, content);
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p10e");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private EvaluationCreateDTO dto(int rating, String content) {
        EvaluationCreateDTO dto = new EvaluationCreateDTO();
        dto.setRating(rating);
        dto.setContent(content);
        return dto;
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM evaluation WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id IN "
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
        registrationIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 评价场景 ----------

    @Test
    void 正常评价() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 1);
        createAttendance(registrationIds.get(0), ownerId);

        setAuth(studentUserId, "STUDENT");
        evaluationService.create(activityId, dto(5, "活动内容很充实"));

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM evaluation WHERE registration_id=?", Long.class, registrationIds.get(0));
        assertEquals(1L, count, "评价记录应存在");
    }

    @Test
    void 重复评价() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 1);
        createAttendance(registrationIds.get(0), ownerId);

        setAuth(studentUserId, "STUDENT");
        evaluationService.create(activityId, dto(4, "第一次"));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> evaluationService.create(activityId, dto(5, "第二次")));
        assertEquals("您已评价该活动", ex.getMessage());
    }

    @Test
    void 未报名评价() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long studentUserId = createUser();
        createStudent(studentUserId);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> evaluationService.create(activityId, dto(5, "x")));
        assertEquals("您未报名该活动", ex.getMessage());
    }

    @Test
    void 取消报名评价() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 0);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> evaluationService.create(activityId, dto(5, "x")));
        assertEquals("报名已取消，无法评价", ex.getMessage());
    }

    @Test
    void 未签到评价() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 1);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> evaluationService.create(activityId, dto(5, "x")));
        assertEquals("您尚未签到，无法评价", ex.getMessage());
    }

    @Test
    void 活动未结束评价() {
        long ownerId = createUser();
        long activityId = createOngoingActivity(ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 1);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> evaluationService.create(activityId, dto(5, "x")));
        assertEquals("活动尚未结束，无法评价", ex.getMessage());
    }

    @Test
    void 活动取消后评价() {
        long ownerId = createUser();
        long activityId = createActivity(5, ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 1);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> evaluationService.create(activityId, dto(5, "x")));
        assertEquals("活动已取消，无法评价", ex.getMessage());
    }

    // ---------- 参数校验（DTO 校验注解） ----------

    @Test
    void rating为0_校验失败() {
        Set<ConstraintViolation<EvaluationCreateDTO>> violations = validator.validate(dto(0, "x"));
        assertFalse(violations.isEmpty(), "rating=0 应校验失败");
    }

    @Test
    void rating为6_校验失败() {
        Set<ConstraintViolation<EvaluationCreateDTO>> violations = validator.validate(dto(6, "x"));
        assertFalse(violations.isEmpty(), "rating=6 应校验失败");
    }

    @Test
    void content超过500_校验失败() {
        String longContent = "a".repeat(501);
        Set<ConstraintViolation<EvaluationCreateDTO>> violations = validator.validate(dto(5, longContent));
        assertFalse(violations.isEmpty(), "content>500 应校验失败");
    }

    @Test
    void rating为1_校验通过并提交() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 1);
        createAttendance(registrationIds.get(0), ownerId);

        setAuth(studentUserId, "STUDENT");
        evaluationService.create(activityId, dto(1, "一般"));
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM evaluation WHERE registration_id=?", Long.class, registrationIds.get(0));
        assertEquals(1L, count);
    }

    @Test
    void rating为5_校验通过并提交() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 1);
        createAttendance(registrationIds.get(0), ownerId);

        setAuth(studentUserId, "STUDENT");
        evaluationService.create(activityId, dto(5, "很好"));
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM evaluation WHERE registration_id=?", Long.class, registrationIds.get(0));
        assertEquals(1L, count);
    }

    // ---------- 查询 ----------

    @Test
    void 本人评价查询() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 1);
        createAttendance(registrationIds.get(0), ownerId);

        setAuth(studentUserId, "STUDENT");
        evaluationService.create(activityId, dto(5, "不错"));

        MyEvaluationVO vo = evaluationService.getMy(activityId);
        assertTrue(vo.getEvaluated(), "应已评价");
        assertEquals(5, vo.getRating());
    }

    @Test
    void owner查看自己活动评价() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        EvaluationQuery query = new EvaluationQuery();
        query.setActivityId(activityId);
        PageResult<?> page = evaluationService.page(query);
        assertEquals(0, page.getTotal());
    }

    @Test
    void owner查看其他活动评价失败() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createEndedActivity(otherOwnerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        EvaluationQuery query = new EvaluationQuery();
        query.setActivityId(activityId);
        assertThrows(BusinessException.class, () -> evaluationService.page(query));
    }

    @Test
    void admin查看任意活动评价() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long adminId = createUser();

        setAuth(adminId, "ADMIN");
        EvaluationQuery query = new EvaluationQuery();
        query.setActivityId(activityId);
        PageResult<?> page = evaluationService.page(query);
        assertEquals(0, page.getTotal());
    }

    // ---------- 评价统计 ----------

    @Test
    void 评价统计_无评价时人数为零且平均分为空() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        createRegistration(activityId, createStudent(createUser()), 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        EvaluationStatsVO stats = evaluationService.stats(activityId);

        assertEquals(0, stats.getTotal());
        assertNull(stats.getAverageRating());
        assertEquals(5, stats.getDistribution().size());
        for (int i = 0; i < 5; i++) {
            assertEquals(i + 1, stats.getDistribution().get(i).getRating());
            assertEquals(0L, stats.getDistribution().get(i).getCount());
        }
    }

    @Test
    void 评价统计_未评价用户不计入分母_平均分与分布正确() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        // 3 名有效报名，仅 2 人评价；未评价的第 3 人不能进入分母，也不能按 0 分处理
        long r1 = createRegistration(activityId, createStudent(createUser()), 1);
        long r2 = createRegistration(activityId, createStudent(createUser()), 1);
        createRegistration(activityId, createStudent(createUser()), 1);
        createEvaluation(r1, 5, "很好");
        createEvaluation(r2, 4, "不错");

        setAuth(ownerId, "ACTIVITY_OWNER");
        EvaluationStatsVO stats = evaluationService.stats(activityId);

        assertEquals(2, stats.getTotal());
        assertEquals("4.5", stats.getAverageRating().toPlainString());
        long[] expected = {0, 0, 0, 1, 1};
        for (int i = 0; i < 5; i++) {
            assertEquals(expected[i], stats.getDistribution().get(i).getCount());
        }
    }

    @Test
    void 评价统计_平均分四舍五入到一位小数() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long r1 = createRegistration(activityId, createStudent(createUser()), 1);
        long r2 = createRegistration(activityId, createStudent(createUser()), 1);
        long r3 = createRegistration(activityId, createStudent(createUser()), 1);
        createEvaluation(r1, 5, null);
        createEvaluation(r2, 4, null);
        createEvaluation(r3, 4, null);

        setAuth(ownerId, "ACTIVITY_OWNER");
        EvaluationStatsVO stats = evaluationService.stats(activityId);

        assertEquals(3, stats.getTotal());
        assertEquals("4.3", stats.getAverageRating().toPlainString());
    }

    @Test
    void 评价统计_排除已取消报名对应的评价() {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long validRegistrationId = createRegistration(activityId, createStudent(createUser()), 1);
        long cancelledRegistrationId = createRegistration(activityId, createStudent(createUser()), 0);
        createEvaluation(validRegistrationId, 5, "有效评价");
        createEvaluation(cancelledRegistrationId, 1, "已取消报名残留评价");

        setAuth(ownerId, "ACTIVITY_OWNER");
        EvaluationStatsVO stats = evaluationService.stats(activityId);

        assertEquals(1, stats.getTotal());
        assertEquals("5.0", stats.getAverageRating().toPlainString());
        assertEquals(0L, stats.getDistribution().get(0).getCount());
        assertEquals(1L, stats.getDistribution().get(4).getCount());

        // 评价列表与统计使用同一有效报名口径
        EvaluationQuery query = new EvaluationQuery();
        query.setActivityId(activityId);
        query.setPageNum(1);
        query.setPageSize(10);
        assertEquals(1, evaluationService.page(query).getTotal());
    }

    @Test
    void 评价统计_仅当前活动负责人或管理员可查看() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createEndedActivity(ownerId);

        setAuth(otherOwnerId, "ACTIVITY_OWNER");
        assertThrows(BusinessException.class, () -> evaluationService.stats(activityId));

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertNotNull(evaluationService.stats(activityId));

        setAuth(1L, "ADMIN");
        assertNotNull(evaluationService.stats(activityId));

        setAuth(createUser(), "STUDENT");
        assertThrows(BusinessException.class, () -> evaluationService.stats(activityId));
    }
}
