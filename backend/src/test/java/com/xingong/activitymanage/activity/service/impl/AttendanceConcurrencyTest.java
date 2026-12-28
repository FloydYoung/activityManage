package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.service.AttendanceService;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 10 签到并发测试：同一学生同一活动并发两次代签到，最终 1 成功 1 失败、签到记录仅 1 条。
 *
 * <p>Phase 12 (D1=B)：签到入口改为负责人代签到 manualSignIn，并发防线不变
 * （Service 层预查 + attendance.uk_registration_id 唯一约束 + DuplicateKeyException 兜底）。</p>
 */
@SpringBootTest
class AttendanceConcurrencyTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private AttendanceService attendanceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> registrationIds = new ArrayList<>();

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p10cu" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P10并发测试");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        String no = "P10C" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)", userId, no);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private long createActivity(long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P10并发签到活动" + s;
        String start = LocalDateTime.now().minusDays(1).format(FMT);
        String end = LocalDateTime.now().plusDays(1).format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'并发','慈溪校区',?,?,NULL,?,100,2,?)",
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

    private void setAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p10c");
        loginUser.setRoles(List.of("ACTIVITY_OWNER"));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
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
    void 同一学生并发两次代签到() throws Exception {
        long ownerId = createUser();
        long activityId = createActivity(ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId);

        int total = 2;
        ExecutorService pool = Executors.newFixedThreadPool(total);
        CountDownLatch ready = new CountDownLatch(total);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(total);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger fail = new AtomicInteger();

        for (int k = 0; k < total; k++) {
            pool.submit(() -> {
                try {
                    setAuth(ownerId);
                    ready.countDown();
                    start.await();
                    attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");
                    success.incrementAndGet();
                } catch (BusinessException e) {
                    fail.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    SecurityContextHolder.clearContext();
                    done.countDown();
                }
            });
        }

        assertTrue(ready.await(30, TimeUnit.SECONDS), "并发任务未全部就绪");
        start.countDown();
        assertTrue(done.await(60, TimeUnit.SECONDS), "并发执行超时");
        pool.shutdownNow();

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, registrationIds.get(0));
        assertEquals(1, success.get(), "应恰有 1 次签到成功");
        assertEquals(1, fail.get(), "应恰有 1 次签到失败");
        assertEquals(1L, count, "签到记录应只有 1 条");
    }
}
