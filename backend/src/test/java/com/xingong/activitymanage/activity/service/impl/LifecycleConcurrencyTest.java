package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.dto.ActivityCancelDTO;
import com.xingong.activitymanage.activity.service.ActivityResultService;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.service.AttendanceService;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 取消/归档与签到/成果上传的并发隔离测试。
 *
 * <p>用独立 JDBC 事务真实持有 activity 行锁，在业务线程进入锁等待后提交状态变更；
 * 业务线程取得锁后必须重新读取最新状态并拒绝写入，避免「取消后仍签到」「归档后仍上传成果」。</p>
 */
@SpringBootTest
@TestPropertySource(properties = "file.result-upload-dir=target/p19-lifecycle")
class LifecycleConcurrencyTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Path RESULT_DIR = Paths.get("target", "p19-lifecycle");

    @Autowired
    private AttendanceService attendanceService;

    @Autowired
    private ActivityService activityService;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private ActivityResultService activityResultService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> registrationIds = new ArrayList<>();

    @FunctionalInterface
    private interface SqlAction {
        void run(Connection conn) throws Exception;
    }

    @FunctionalInterface
    private interface ServiceAction {
        void run() throws Exception;
    }

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p19lcu" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P19生命周期并发用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)",
                userId, "P19LC" + s);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private long createActivity(int status, LocalDateTime start, LocalDateTime end, long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P19生命周期并发活动" + s;
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'并发','慈溪校区',?,?,NULL,?,100,?,?)",
                name, start.format(FMT), end.format(FMT), start.minusDays(1).format(FMT), status, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private long createRegistration(long activityId, long studentId) {
        return createRegistration(activityId, studentId, 1);
    }

    private long createRegistration(long activityId, long studentId, int status) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,?)",
                activityId, studentId, status);
        Long rid = jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?", Long.class, activityId, studentId);
        registrationIds.add(rid);
        return rid;
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p19lc");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private MockMultipartFile image() {
        return new MockMultipartFile("file", "p19.png", "image/png", new byte[]{1, 2, 3});
    }

    /**
     * 独立真实事务先锁住活动行，再启动业务线程；业务线程进入锁等待后提交并发状态变更。
     * 返回业务线程结果：成功 "SUCCESS"，业务异常 "BIZ:<message>"。
     */
    private String runServiceWhileConcurrentCommit(long activityId, SqlAction concurrentCommit,
                                                   ServiceAction serviceAction) throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        CountDownLatch workerStarted = new CountDownLatch(1);
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement lock = conn.prepareStatement(
                    "SELECT id FROM activity WHERE id=? FOR UPDATE")) {
                lock.setLong(1, activityId);
                try (ResultSet rs = lock.executeQuery()) {
                    assertTrue(rs.next(), "夹具活动应存在");
                }
            }

            Future<String> future = pool.submit(() -> {
                workerStarted.countDown();
                try {
                    serviceAction.run();
                    return "SUCCESS";
                } catch (BusinessException e) {
                    return "BIZ:" + e.getMessage();
                } catch (Exception e) {
                    return "ERROR:" + e;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });

            assertTrue(workerStarted.await(10, TimeUnit.SECONDS), "业务线程未启动");
            // 确保业务线程已完成前置读取并阻塞在活动行锁上
            Thread.sleep(1500);
            concurrentCommit.run(conn);
            conn.commit();
            return future.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    /** 业务线程：设置线程内登录态后执行服务调用，返回 SUCCESS / BIZ:原因 / ERROR:异常 */
    private Future<String> submitService(ExecutorService pool, CountDownLatch started,
                                         long userId, String role, ServiceAction action) {
        return pool.submit(() -> {
            started.countDown();
            try {
                setAuth(userId, role);
                action.run();
                return "SUCCESS";
            } catch (BusinessException e) {
                return "BIZ:" + e.getMessage();
            } catch (Exception e) {
                return "ERROR:" + e;
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    /** 独立事务持有活动行锁，模拟「另一个事务已先进入业务临界区」 */
    private void lockActivity(Connection conn, long activityId) throws Exception {
        try (PreparedStatement lock = conn.prepareStatement(
                "SELECT id FROM activity WHERE id=? FOR UPDATE")) {
            lock.setLong(1, activityId);
            try (ResultSet rs = lock.executeQuery()) {
                assertTrue(rs.next(), "夹具活动应存在");
            }
        }
    }

    private ActivityCancelDTO cancelDTO(String reason) {
        ActivityCancelDTO dto = new ActivityCancelDTO();
        dto.setCancelReason(reason);
        return dto;
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity_result WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_change_log WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE uploader_id=?", uid);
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
        deleteDir(RESULT_DIR);
    }

    private void deleteDir(Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    // ---------- 场景：活动取消与负责人代签到并发 ----------

    @Test
    void 活动在签到等待锁期间被取消_不得写入签到记录() throws Exception {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(2, LocalDateTime.now().minusHours(1),
                LocalDateTime.now().plusHours(1), ownerId);
        long registrationId = createRegistration(activityId, studentId);

        String outcome = runServiceWhileConcurrentCommit(activityId,
                conn -> {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE activity SET status=5, cancel_reason='并发取消' WHERE id=?")) {
                        ps.setLong(1, activityId);
                        assertEquals(1, ps.executeUpdate());
                    }
                },
                () -> {
                    setAuth(ownerId, "ACTIVITY_OWNER");
                    attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");
                });

        assertTrue(outcome.startsWith("BIZ:"), "活动已取消时签到必须失败，实际：" + outcome);
        assertTrue(outcome.contains("暂不可签到"), "失败原因应为活动状态不可签到，实际：" + outcome);
        assertEquals(5, jdbcTemplate.queryForObject(
                "SELECT status FROM activity WHERE id=?", Integer.class, activityId));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, registrationId),
                "取消提交后不得再写入签到记录");
    }

    // ---------- 场景：活动归档与成果上传并发 ----------

    @Test
    void 活动在上传等待锁期间被归档_不得写入成果与文件() throws Exception {
        long ownerId = createUser();
        long activityId = createActivity(4, LocalDateTime.now().minusDays(2),
                LocalDateTime.now().minusDays(1), ownerId);

        String outcome = runServiceWhileConcurrentCommit(activityId,
                conn -> {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE activity SET status=6, archive_time=NOW() WHERE id=?")) {
                        ps.setLong(1, activityId);
                        assertEquals(1, ps.executeUpdate());
                    }
                },
                () -> {
                    setAuth(ownerId, "ACTIVITY_OWNER");
                    activityResultService.upload(activityId, image());
                });

        assertTrue(outcome.startsWith("BIZ:"), "活动已归档时上传必须失败，实际：" + outcome);
        assertTrue(outcome.contains("已归档"), "失败原因应为活动已归档，实际：" + outcome);
        assertEquals(6, jdbcTemplate.queryForObject(
                "SELECT status FROM activity WHERE id=?", Integer.class, activityId));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_result WHERE activity_id=?", Long.class, activityId),
                "归档提交后不得写入成果记录");
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_file WHERE uploader_id=?", Long.class, ownerId),
                "归档提交后不得写入文件记录");
        assertFalse(hasFiles(RESULT_DIR), "归档提交后不得落盘成果文件");
    }

    // ---------- 场景：活动取消与报名确认的锁顺序 ----------

    @Test
    void 取消先获得活动锁_随后确认报名失败() throws Exception {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        LocalDateTime start = LocalDateTime.now().plusDays(1).withNano(0);
        long activityId = createActivity(2, start, start.plusHours(2), ownerId);
        createRegistration(activityId, studentId, 2);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            lockActivity(conn, activityId);

            // 先提交取消线程：它在活动行锁上排队，取得锁后按 D1 自动取消待确认报名
            CountDownLatch cancelStarted = new CountDownLatch(1);
            Future<String> cancelFuture = submitService(pool, cancelStarted, ownerId, "ACTIVITY_OWNER",
                    () -> activityService.cancel(activityId, cancelDTO("并发取消")));
            assertTrue(cancelStarted.await(10, TimeUnit.SECONDS), "取消线程未启动");
            Thread.sleep(1000);

            // 后提交确认线程：排在取消之后，取得锁时应读到已取消状态
            CountDownLatch confirmStarted = new CountDownLatch(1);
            Future<String> confirmFuture = submitService(pool, confirmStarted, studentUserId, "STUDENT",
                    () -> registrationService.confirm(activityId));
            assertTrue(confirmStarted.await(10, TimeUnit.SECONDS), "确认线程未启动");
            Thread.sleep(1000);

            conn.commit();

            assertEquals("SUCCESS", cancelFuture.get(30, TimeUnit.SECONDS),
                    "先获得锁的取消操作应成功");
            String confirmOutcome = confirmFuture.get(30, TimeUnit.SECONDS);
            assertTrue(confirmOutcome.startsWith("BIZ:"), "取消提交后确认必须失败，实际：" + confirmOutcome);
            assertTrue(confirmOutcome.contains("已取消"), "失败原因应为活动已取消，实际：" + confirmOutcome);
        } finally {
            pool.shutdownNow();
        }

        assertEquals(5, jdbcTemplate.queryForObject(
                "SELECT status FROM activity WHERE id=?", Integer.class, activityId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE activity_id=? AND student_id=?", Integer.class,
                activityId, studentId), "取消活动时待确认报名应自动取消，确认不得把它改回有效");
    }

    @Test
    void 确认先获得活动锁_取消随后成功且已确认报名历史保留() throws Exception {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        LocalDateTime start = LocalDateTime.now().plusDays(1).withNano(0);
        long activityId = createActivity(2, start, start.plusHours(2), ownerId);
        createRegistration(activityId, studentId, 2);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            lockActivity(conn, activityId);

            // 先提交确认线程：它在活动行锁上排队，取得锁后把报名 2→1
            CountDownLatch confirmStarted = new CountDownLatch(1);
            Future<String> confirmFuture = submitService(pool, confirmStarted, studentUserId, "STUDENT",
                    () -> registrationService.confirm(activityId));
            assertTrue(confirmStarted.await(10, TimeUnit.SECONDS), "确认线程未启动");
            Thread.sleep(1000);

            // 后提交取消线程：应读到确认后的有效报名，取消活动但保留报名历史
            CountDownLatch cancelStarted = new CountDownLatch(1);
            Future<String> cancelFuture = submitService(pool, cancelStarted, ownerId, "ACTIVITY_OWNER",
                    () -> activityService.cancel(activityId, cancelDTO("确认后取消")));
            assertTrue(cancelStarted.await(10, TimeUnit.SECONDS), "取消线程未启动");
            Thread.sleep(1000);

            conn.commit();

            assertEquals("SUCCESS", confirmFuture.get(30, TimeUnit.SECONDS),
                    "先获得锁的确认操作应成功");
            assertEquals("SUCCESS", cancelFuture.get(30, TimeUnit.SECONDS),
                    "确认已提交后，取消活动仍应成功");
        } finally {
            pool.shutdownNow();
        }

        assertEquals(5, jdbcTemplate.queryForObject(
                "SELECT status FROM activity WHERE id=?", Integer.class, activityId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE activity_id=? AND student_id=?", Integer.class,
                activityId, studentId), "已确认的有效报名是历史记录，取消活动不得改写");
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT confirm_time FROM registration WHERE activity_id=? AND student_id=?",
                java.sql.Timestamp.class, activityId, studentId), "确认时间必须保留");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND notice_type='ACTIVITY_CANCELLED'",
                Long.class, studentUserId), "有效报名学生应收到活动取消通知");
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='CANCEL' "
                        + "AND field_name='pending_registration_status'", Long.class, activityId),
                "取消时已无待确认报名，不得记录待确认自动取消历史");
    }

    private boolean hasFiles(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return false;
        }
        try (var stream = Files.list(dir)) {
            return stream.findAny().isPresent();
        }
    }
}
