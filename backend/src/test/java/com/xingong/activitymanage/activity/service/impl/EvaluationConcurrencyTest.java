package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.dto.EvaluationCreateDTO;
import com.xingong.activitymanage.activity.service.EvaluationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 评价与并发报名状态变更的隔离性测试。
 *
 * <p>复现要点：评价事务若先执行普通 SELECT，会在 REPEATABLE READ 下建立一致性读快照；
 * 之后即使等待活动行锁，也仍按旧快照读取报名状态。本用例用独立 JDBC 事务真实持有活动行锁，
 * 在评价线程进入锁等待后提交「报名 1 → 2」，验证评价不得基于旧状态落库。</p>
 */
@SpringBootTest
class EvaluationConcurrencyTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private EvaluationService evaluationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> registrationIds = new ArrayList<>();

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p19ecu" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P19评价并发用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)",
                userId, "P19EC" + s);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    /** 已结束活动（评价要求 now >= end_time） */
    private long createEndedActivity(long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P19评价并发活动" + s;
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

    private long createRegistration(long activityId, long studentId) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,1)",
                activityId, studentId);
        Long rid = jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?", Long.class, activityId, studentId);
        registrationIds.add(rid);
        return rid;
    }

    private void createAttendance(long registrationId, long operatorId) {
        jdbcTemplate.update("INSERT INTO attendance(registration_id, check_time, operator_id) VALUES(?, NOW(), ?)",
                registrationId, operatorId);
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p19ec");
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

    @Test
    void 并发报名转待确认提交后_评价不得按旧快照落库() throws Exception {
        long ownerId = createUser();
        long activityId = createEndedActivity(ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId);
        createAttendance(registrationId, ownerId);

        ExecutorService pool = Executors.newSingleThreadExecutor();
        CountDownLatch workerStarted = new CountDownLatch(1);
        try (Connection lockConn = dataSource.getConnection()) {
            lockConn.setAutoCommit(false);
            // 独立真实事务持有活动行锁，模拟正在提交的延期/确认事务
            try (PreparedStatement lock = lockConn.prepareStatement(
                    "SELECT id FROM activity WHERE id=? FOR UPDATE")) {
                lock.setLong(1, activityId);
                try (ResultSet rs = lock.executeQuery()) {
                    assertTrue(rs.next(), "夹具活动应存在");
                }
            }

            Future<String> evaluation = pool.submit(() -> {
                setAuth(studentUserId, "STUDENT");
                workerStarted.countDown();
                try {
                    evaluationService.create(activityId, dto(5, "并发评价"));
                    return "SUCCESS";
                } catch (BusinessException e) {
                    return "BIZ:" + e.getMessage();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });

            assertTrue(workerStarted.await(10, TimeUnit.SECONDS), "评价线程未启动");
            // 评价线程先完成登录/学生读取并在活动行锁上等待，确保其一致性读快照早于下面的提交
            Thread.sleep(1500);
            try (PreparedStatement update = lockConn.prepareStatement(
                    "UPDATE registration SET status=2, confirm_time=NULL WHERE id=?")) {
                update.setLong(1, registrationId);
                assertEquals(1, update.executeUpdate(), "应更新到 1 条报名记录");
            }
            lockConn.commit();

            String outcome = evaluation.get(30, TimeUnit.SECONDS);
            assertTrue(outcome.startsWith("BIZ:"),
                    "报名已转待确认时评价必须被拒绝，实际结果：" + outcome);
            assertFalse(outcome.contains("SUCCESS"));

            assertEquals(2, jdbcTemplate.queryForObject(
                    "SELECT status FROM registration WHERE id=?", Integer.class, registrationId),
                    "并发事务应已提交为待确认");
            assertEquals(0L, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM evaluation WHERE registration_id=?", Long.class, registrationId),
                    "不得基于加锁前的旧报名状态写入评价");
        } finally {
            pool.shutdownNow();
        }
    }
}
