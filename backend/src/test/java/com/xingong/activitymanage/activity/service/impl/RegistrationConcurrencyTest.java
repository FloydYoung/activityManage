package com.xingong.activitymanage.activity.service.impl;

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
 * Phase 9.4 并发报名人数上限保护测试。
 *
 * <p>使用真实 Spring 上下文（@SpringBootTest）+ 真实 MySQL + 真实
 * Service/Mapper/Transaction，通过 ExecutorService + CountDownLatch
 * 制造真实并发，验证「锁定 activity 父行」方案能保证有效报名数不超额。</p>
 */
@SpringBootTest
class RegistrationConcurrencyTest {

    /** 保证多次运行数据唯一 */
    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> createdUserIds = new ArrayList<>();
    private final List<Long> createdStudentIds = new ArrayList<>();
    private final List<Long> createdActivityIds = new ArrayList<>();

    // ---------- 数据准备 ----------

    /** 创建测试学生（sys_user + student，复用已有班级 class_id=3），返回 userId */
    private long createStudent() {
        int s = SEQ.incrementAndGet();
        String username = "p94u" + s;
        String studentNo = "P94" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "并发测试学生");
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)", userId, studentNo);
        Long studentId = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        createdUserIds.add(userId);
        createdStudentIds.add(studentId);
        return userId;
    }

    /** 创建测试活动（status=2 已发布，报名时间窗开放，无任何资格/课程/冲突条件），返回 activityId */
    private long createActivity(int max) {
        int s = SEQ.incrementAndGet();
        String name = "P94并发活动" + s;
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'并发测试','慈溪校区','2027-01-10 14:00:00','2027-01-10 16:00:00',"
                        + "NULL,'2026-12-31 23:59:59',?,2,1)",
                name, max);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        createdActivityIds.add(id);
        return id;
    }

    // ---------- 工具 ----------

    private void setAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p94");
        loginUser.setRoles(List.of("student"));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private long countValid(long activityId) {
        Long c = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND status=1", Long.class, activityId);
        return c == null ? 0 : c;
    }

    private long countPending(long activityId) {
        Long c = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND status=2", Long.class, activityId);
        return c == null ? 0 : c;
    }

    private long countTotal(long activityId) {
        Long c = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=?", Long.class, activityId);
        return c == null ? 0 : c;
    }

    /** 真实并发：userIds 个学生 × perStudent 次报名，返回 [成功数, 失败数] */
    private int[] runConcurrent(List<Long> userIds, int perStudent, long activityId) {
        int total = userIds.size() * perStudent;
        ExecutorService pool = Executors.newFixedThreadPool(total);
        CountDownLatch ready = new CountDownLatch(total);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(total);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger fail = new AtomicInteger();
        List<String> failMsgs = Collections.synchronizedList(new ArrayList<>());
        List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());

        for (long uid : userIds) {
            for (int k = 0; k < perStudent; k++) {
                pool.submit(() -> {
                    try {
                        setAuth(uid);
                        ready.countDown();
                        start.await();
                        registrationService.register(activityId);
                        success.incrementAndGet();
                    } catch (BusinessException e) {
                        fail.incrementAndGet();
                        failMsgs.add(e.getMessage());
                    } catch (Throwable t) {
                        fail.incrementAndGet();
                        errors.add(t);
                    } finally {
                        SecurityContextHolder.clearContext();
                        done.countDown();
                    }
                });
            }
        }

        try {
            assertTrue(ready.await(30, TimeUnit.SECONDS), "并发任务未全部就绪");
            start.countDown();
            assertTrue(done.await(120, TimeUnit.SECONDS), "并发执行超时");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        pool.shutdownNow();

        if (!errors.isEmpty()) {
            System.out.println("[并发测试] 非业务异常：" + errors);
        }
        return new int[]{success.get(), fail.get()};
    }

    /** 多个待确认学生并发确认同一活动，返回 [成功数, 失败数]；业务失败消息写入 failMsgs */
    private int[] runConcurrentConfirm(List<Long> userIds, long activityId, List<String> failMsgs) {
        int total = userIds.size();
        ExecutorService pool = Executors.newFixedThreadPool(total);
        CountDownLatch ready = new CountDownLatch(total);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(total);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger fail = new AtomicInteger();
        List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());

        for (long uid : userIds) {
            pool.submit(() -> {
                try {
                    setAuth(uid);
                    ready.countDown();
                    start.await();
                    registrationService.confirm(activityId);
                    success.incrementAndGet();
                } catch (BusinessException e) {
                    fail.incrementAndGet();
                    failMsgs.add(e.getMessage());
                } catch (Throwable t) {
                    fail.incrementAndGet();
                    errors.add(t);
                } finally {
                    SecurityContextHolder.clearContext();
                    done.countDown();
                }
            });
        }

        try {
            assertTrue(ready.await(30, TimeUnit.SECONDS), "并发任务未全部就绪");
            start.countDown();
            assertTrue(done.await(120, TimeUnit.SECONDS), "并发执行超时");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        pool.shutdownNow();
        assertTrue(errors.isEmpty(), "并发确认出现非业务异常：" + errors);
        return new int[]{success.get(), fail.get()};
    }

    private long studentIdOf(long userId) {
        return jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
    }

    /** 同一学生并发报名两个不同活动（时间重叠），返回 [成功数, 失败数] */
    private int[] runConcurrentForActivities(long userId, long activityA, long activityB) {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger fail = new AtomicInteger();
        List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());

        for (long activityId : new long[]{activityA, activityB}) {
            pool.submit(() -> {
                try {
                    setAuth(userId);
                    ready.countDown();
                    start.await();
                    registrationService.register(activityId);
                    success.incrementAndGet();
                } catch (BusinessException e) {
                    fail.incrementAndGet();
                } catch (Throwable t) {
                    fail.incrementAndGet();
                    errors.add(t);
                } finally {
                    SecurityContextHolder.clearContext();
                    done.countDown();
                }
            });
        }

        try {
            assertTrue(ready.await(30, TimeUnit.SECONDS), "并发任务未全部就绪");
            start.countDown();
            assertTrue(done.await(120, TimeUnit.SECONDS), "并发执行超时");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        pool.shutdownNow();
        assertTrue(errors.isEmpty(), "并发报名出现非业务异常：" + errors);
        return new int[]{success.get(), fail.get()};
    }

    @AfterEach
    void cleanup() {
        for (long aid : createdActivityIds) {
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long sid : createdStudentIds) {
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long uid : createdUserIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        createdActivityIds.clear();
        createdStudentIds.clear();
        createdUserIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 场景 B：0 人 → 50 人并发，max=10 ----------

    @Test
    void scenarioB_50并发_max10_不超额() {
        long activityId = createActivity(10);
        List<Long> userIds = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            userIds.add(createStudent());
        }
        int[] r = runConcurrent(userIds, 1, activityId);
        long finalCount = countValid(activityId);
        System.out.printf("[场景B] 请求=50, 成功=%d, 失败=%d, 最终有效=%d%n", r[0], r[1], finalCount);
        assertEquals(10, finalCount, "最终有效报名必须等于上限 10");
        assertEquals(10, r[0], "成功数应等于 10");
        assertEquals(40, r[1], "失败数应等于 40");
    }

    // ---------- 场景 A：已有 9 人 → 并发 2 人，max=10 ----------

    @Test
    void scenarioA_已有9人_并发2人() {
        long activityId = createActivity(10);
        List<Long> userIds = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            userIds.add(createStudent());
        }
        // 串行预报名 9 人
        for (int i = 0; i < 9; i++) {
            setAuth(userIds.get(i));
            registrationService.register(activityId);
            SecurityContextHolder.clearContext();
        }
        assertEquals(9, countValid(activityId));

        // 剩余 2 人并发抢最后一个名额
        int[] r = runConcurrent(userIds.subList(9, 11), 1, activityId);
        long finalCount = countValid(activityId);
        System.out.printf("[场景A] 成功=%d, 失败=%d, 最终有效=%d%n", r[0], r[1], finalCount);
        assertEquals(10, finalCount, "最终有效报名必须等于上限 10");
        assertEquals(1, r[0], "应恰有 1 人抢到");
        assertEquals(1, r[1], "应恰有 1 人失败");
    }

    // ---------- 场景 E：两个待确认报名并发确认，max=1 ----------

    @Test
    void scenarioE_并发确认待确认报名_max1_仅一人成功且不超额() {
        long activityId = createActivity(1);
        long userA = createStudent();
        long userB = createStudent();
        // 待确认报名不占名额：直接构造 2 条 status=2 记录
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,2)",
                activityId, studentIdOf(userA));
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,2)",
                activityId, studentIdOf(userB));
        assertEquals(0, countValid(activityId), "夹具前提：待确认不占名额");

        List<String> failMsgs = Collections.synchronizedList(new ArrayList<>());
        int[] r = runConcurrentConfirm(List.of(userA, userB), activityId, failMsgs);
        System.out.printf("[场景E] 成功=%d, 失败=%d, 最终有效=%d, 待确认=%d, 总记录=%d%n",
                r[0], r[1], countValid(activityId), countPending(activityId), countTotal(activityId));

        assertEquals(1, r[0], "上限 1 时并发确认只能成功 1 人");
        assertEquals(1, r[1], "另一个确认必须失败");
        assertEquals(1, countValid(activityId), "最终有效报名必须等于上限 1");
        assertEquals(1, countPending(activityId), "失败者应保持待确认，不得丢失记录");
        assertEquals(2, countTotal(activityId), "确认必须复用原报名行，不得新增记录");
        assertTrue(failMsgs.stream().anyMatch(m -> m != null && m.contains("人数已满")),
                "失败原因应为人数已满，实际：" + failMsgs);
    }

    // ---------- 场景 C：同一学生并发 2 次报名 ----------

    @Test
    void scenarioC_同一学生并发2次() {
        long activityId = createActivity(10);
        long uid = createStudent();
        int[] r = runConcurrent(List.of(uid), 2, activityId);
        long finalCount = countValid(activityId);
        long totalCount = countTotal(activityId);
        System.out.printf("[场景C] 成功=%d, 失败=%d, 有效=%d, 总记录=%d%n", r[0], r[1], finalCount, totalCount);
        assertEquals(1, r[0], "同一学生最多 1 次成功");
        assertEquals(1, r[1], "另一次应失败");
        assertEquals(1, finalCount, "最多 1 条有效报名");
        assertEquals(1, totalCount, "最多 1 条 registration 记录（唯一约束兜底）");
    }

    // ---------- 场景 D：同一学生并发报名两个时间重叠的不同活动 ----------

    @Test
    void scenarioD_同一学生并发报名两个重叠活动_最多成功一个() {
        long activityA = createActivity(10);
        long activityB = createActivity(10);
        long uid = createStudent();

        int[] r = runConcurrentForActivities(uid, activityA, activityB);
        long validA = countValid(activityA);
        long validB = countValid(activityB);
        System.out.printf("[场景D] 成功=%d, 失败=%d, A有效=%d, B有效=%d%n", r[0], r[1], validA, validB);
        assertEquals(1, r[0], "同一学生不得同时有效报名两个时间重叠的活动");
        assertEquals(1, r[1], "另一个活动应因冲突失败");
        assertEquals(1, validA + validB, "最终只能保留 1 条有效报名");
    }
}
