package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.service.AttendanceService;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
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
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 管理员/负责人代取消报名：权限、状态、日志、事务回滚与并发不变量。
 */
@SpringBootTest
class RegistrationCancelByManagerTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private AttendanceService attendanceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> majorIds = new ArrayList<>();
    private final List<Long> gradeIds = new ArrayList<>();
    private final List<Long> classIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> registrationIds = new ArrayList<>();

    private long createOrg() {
        int s = SEQ.incrementAndGet();
        String majorName = "代取消失败专业" + s;
        String gradeName = "代取消年级" + s;
        String className = "代取消班级" + s;
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "rcm" + s, majorName);
        Long majorId = jdbcTemplate.queryForObject("SELECT id FROM major WHERE major_name=?", Long.class, majorName);
        majorIds.add(majorId);
        jdbcTemplate.update("INSERT INTO grade(major_id, grade_name) VALUES(?,?)", majorId, gradeName);
        Long gradeId = jdbcTemplate.queryForObject(
                "SELECT id FROM grade WHERE major_id=? AND grade_name=?", Long.class, majorId, gradeName);
        gradeIds.add(gradeId);
        jdbcTemplate.update("INSERT INTO student_class(grade_id, class_name) VALUES(?,?)", gradeId, className);
        Long classId = jdbcTemplate.queryForObject(
                "SELECT id FROM student_class WHERE grade_id=? AND class_name=?", Long.class, gradeId, className);
        classIds.add(classId);
        return classId;
    }

    private long createUser(String prefix) {
        int s = SEQ.incrementAndGet();
        String username = prefix + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", prefix + "学生");
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(userId);
        return userId;
    }

    private long createStudent(long classId, String prefix) {
        long userId = createUser(prefix);
        int s = SEQ.incrementAndGet();
        String studentNo = "RCM" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,?)",
                userId, studentNo, classId);
        Long studentId = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(studentId);
        return studentId;
    }

    private long createActivity(long creatorId, int status, LocalDateTime start, LocalDateTime end) {
        int s = SEQ.incrementAndGet();
        String name = "代取消测试活动" + s;
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'代取消测试','测试地点',?,?,NULL,?,10,?,?)",
                name, FMT.format(start), FMT.format(end), FMT.format(start.minusDays(1)), status, creatorId);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(id);
        return id;
    }

    private long register(long activityId, long studentId, int status) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,?)",
                activityId, studentId, status);
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?", Long.class, activityId, studentId);
        registrationIds.add(id);
        return id;
    }

    private void checkIn(long registrationId) {
        jdbcTemplate.update("INSERT INTO attendance(registration_id, check_time, operator_id) VALUES(?,NOW(),1)",
                registrationId);
    }

    private void setAuth(long userId, String role) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("cancel-test");
        loginUser.setRoles(List.of(role));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    private LocalDateTime futureStart() {
        return LocalDateTime.now().plusDays(10);
    }

    private LocalDateTime futureEnd() {
        return LocalDateTime.now().plusDays(11);
    }

    @AfterEach
    void cleanup() {
        for (Long registrationId : registrationIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id=?", registrationId);
            jdbcTemplate.update("DELETE FROM evaluation WHERE registration_id=?", registrationId);
        }
        for (Long activityId : activityIds) {
            jdbcTemplate.update("DELETE FROM activity_change_log WHERE activity_id=?", activityId);
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", activityId);
        }
        for (Long activityId : activityIds) {
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", activityId);
        }
        for (Long studentId : studentIds) {
            jdbcTemplate.update("DELETE FROM student WHERE id=?", studentId);
        }
        for (Long userId : userIds) {
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", userId);
        }
        for (Long classId : classIds) {
            jdbcTemplate.update("DELETE FROM student_class WHERE id=?", classId);
        }
        for (Long gradeId : gradeIds) {
            jdbcTemplate.update("DELETE FROM grade WHERE id=?", gradeId);
        }
        for (Long majorId : majorIds) {
            jdbcTemplate.update("DELETE FROM major WHERE id=?", majorId);
        }
        majorIds.clear();
        gradeIds.clear();
        classIds.clear();
        userIds.clear();
        studentIds.clear();
        activityIds.clear();
        registrationIds.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void 管理员取消有效报名成功并写入日志和释放名额() {
        long classId = createOrg();
        long studentId = createStudent(classId, "adminCancel");
        long activityId = createActivity(1L, 2, futureStart(), futureEnd());
        long registrationId = register(activityId, studentId, 1);
        setAuth(1L, "ADMIN");

        registrationService.cancelByManager(activityId, registrationId, "  管理员代取消  ");

        Integer status = jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE id=?", Integer.class, registrationId);
        assertEquals(0, status);
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT cancel_time FROM registration WHERE id=?", LocalDateTime.class, registrationId));
        assertEquals("管理员代取消", jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM registration WHERE id=?", String.class, registrationId));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND status=1", Long.class, activityId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE id=?", Integer.class, registrationId), "报名行必须保留");

        java.util.Map<String, Object> log = jdbcTemplate.queryForMap(
                "SELECT change_type, field_name, old_value, new_value, reason, operator_id "
                        + "FROM activity_change_log WHERE activity_id=?", activityId);
        assertEquals("REGISTRATION_CANCEL", log.get("change_type"));
        assertEquals("registration_status", log.get("field_name"));
        assertEquals("registrationId=" + registrationId + ",status=1", log.get("old_value"));
        assertEquals("status=0", log.get("new_value"));
        assertEquals("管理员代取消", log.get("reason"));
        assertEquals(1L, ((Number) log.get("operator_id")).longValue());
    }

    @Test
    void 当前负责人可取消本人活动其他负责人越权被拒() {
        long classId = createOrg();
        long studentId = createStudent(classId, "ownerCancel");
        long ownerId = createUser("currentOwner");
        long otherOwnerId = createUser("otherOwner");
        long activityId = createActivity(ownerId, 2, futureStart(), futureEnd());
        long registrationId = register(activityId, studentId, 1);

        setAuth(otherOwnerId, "ACTIVITY_OWNER");
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(activityId, registrationId, "越权取消"));

        setAuth(ownerId, "ACTIVITY_OWNER");
        registrationService.cancelByManager(activityId, registrationId, "负责人取消本人活动");
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE id=?", Integer.class, registrationId));
        assertEquals(ownerId, ((Number) jdbcTemplate.queryForObject(
                "SELECT operator_id FROM activity_change_log WHERE activity_id=?", Long.class, activityId)).longValue());
    }

    @Test
    void 学生和不存在活动报名及其他活动报名均被拒绝() {
        long classId = createOrg();
        long studentId = createStudent(classId, "rejectStudent");
        long activityId = createActivity(1L, 2, futureStart(), futureEnd());
        long registrationId = register(activityId, studentId, 1);
        long otherActivity = createActivity(1L, 2, futureStart(), futureEnd());
        long otherRegistration = register(otherActivity, studentId, 1);

        setAuth(1L, "ADMIN");
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(99999999L, registrationId, "活动不存在"));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(activityId, 99999999L, "报名不存在"));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(activityId, otherRegistration, "报名不属于该活动"));

        setAuth(studentId, "STUDENT");
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(activityId, registrationId, "学生越权"));
    }

    @Test
    void 已取消待确认已签到和非法活动状态均被拒绝() {
        long classId = createOrg();
        long studentA = createStudent(classId, "stateA");
        long studentB = createStudent(classId, "stateB");
        long studentC = createStudent(classId, "stateC");
        long activityId = createActivity(1L, 2, futureStart(), futureEnd());
        long cancelled = register(activityId, studentA, 0);
        long pending = register(activityId, studentB, 2);
        long checked = register(activityId, studentC, 1);
        checkIn(checked);
        setAuth(1L, "ADMIN");

        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(activityId, cancelled, "已取消"));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(activityId, pending, "待确认"));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(activityId, checked, "已签到"));

        long endedActivity = createActivity(1L, 4, LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(1));
        long endedReg = register(endedActivity, studentA, 1);
        long cancelledActivity = createActivity(1L, 5, futureStart(), futureEnd());
        long cancelledReg = register(cancelledActivity, studentA, 1);
        long archivedActivity = createActivity(1L, 6, futureStart(), futureEnd());
        long archivedReg = register(archivedActivity, studentA, 1);

        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(endedActivity, endedReg, "已结束"));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(cancelledActivity, cancelledReg, "已取消活动"));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(archivedActivity, archivedReg, "已归档活动"));
    }

    @Test
    void 空原因超长原因和重复请求被拒绝() {
        long classId = createOrg();
        long studentId = createStudent(classId, "reasonStudent");
        long activityId = createActivity(1L, 2, futureStart(), futureEnd());
        long registrationId = register(activityId, studentId, 1);
        setAuth(1L, "ADMIN");

        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(activityId, registrationId, null));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(activityId, registrationId, "   "));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(activityId, registrationId, "a".repeat(501)));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE id=?", Integer.class, registrationId));

        registrationService.cancelByManager(activityId, registrationId, "正常原因");
        assertThrows(BusinessException.class,
                () -> registrationService.cancelByManager(activityId, registrationId, "重复取消"));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=?", Integer.class, activityId));
    }

    @Test
    void 取消原因1字可完整保存() {
        long classId = createOrg();
        long studentId = createStudent(classId, "reason1");
        long activityId = createActivity(1L, 2, futureStart(), futureEnd());
        long registrationId = register(activityId, studentId, 1);
        String reason = "原";
        setAuth(1L, "ADMIN");

        registrationService.cancelByManager(activityId, registrationId, reason);

        assertEquals(reason, jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM registration WHERE id=?", String.class, registrationId));
    }

    @Test
    void 取消原因200字可完整保存() {
        long classId = createOrg();
        long studentId = createStudent(classId, "reason200");
        long activityId = createActivity(1L, 2, futureStart(), futureEnd());
        long registrationId = register(activityId, studentId, 1);
        String reason = "原".repeat(200);
        setAuth(1L, "ADMIN");

        registrationService.cancelByManager(activityId, registrationId, reason);

        assertEquals(reason, jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM registration WHERE id=?", String.class, registrationId));
    }

    @Test
    void 取消原因201字可完整保存() {
        assumeCancelReasonColumnSupports500();
        long classId = createOrg();
        long studentId = createStudent(classId, "reason201");
        long ownerId = createUser("reasonOwner");
        long activityId = createActivity(ownerId, 2, futureStart(), futureEnd());
        long registrationId = register(activityId, studentId, 1);
        String reason = "原".repeat(201);
        setAuth(ownerId, "ACTIVITY_OWNER");

        registrationService.cancelByManager(activityId, registrationId, reason);

        assertEquals(reason, jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM registration WHERE id=?", String.class, registrationId));
    }

    @Test
    void 取消原因500字可完整保存() {
        assumeCancelReasonColumnSupports500();
        long classId = createOrg();
        long studentId = createStudent(classId, "reason500");
        long activityId = createActivity(1L, 2, futureStart(), futureEnd());
        long registrationId = register(activityId, studentId, 1);
        String reason = "原".repeat(500);
        setAuth(1L, "ADMIN");

        registrationService.cancelByManager(activityId, registrationId, reason);

        assertEquals(reason, jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM registration WHERE id=?", String.class, registrationId));
    }

    /** 201/500 字写入依赖手工执行 migration_v7；当前开发库未迁移时跳过，避免误判为通过。 */
    private void assumeCancelReasonColumnSupports500() {
        Long length = jdbcTemplate.queryForObject(
                "SELECT CHARACTER_MAXIMUM_LENGTH FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'registration' "
                        + "AND column_name = 'cancel_reason'", Long.class);
        Assumptions.assumeTrue(length != null && length >= 500,
                "registration.cancel_reason 尚未扩容到 500，请先执行 db/migration_v7_registration_cancel_reason_length.sql");
    }

    @Test
    void 日志写入失败时报名更新整体回滚() {
        long classId = createOrg();
        long studentId = createStudent(classId, "rollbackStudent");
        long activityId = createActivity(1L, 2, futureStart(), futureEnd());
        long registrationId = register(activityId, studentId, 1);
        // 数据库中不存在的操作人：更新成功后日志外键失败，事务必须回滚
        setAuth(99999999L, "ADMIN");

        assertThrows(Exception.class,
                () -> registrationService.cancelByManager(activityId, registrationId, "事务回滚测试"));

        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE id=?", Integer.class, registrationId));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT cancel_time FROM registration WHERE id=?", LocalDateTime.class, registrationId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=?", Integer.class, activityId));
    }

    @Test
    void 学生原有取消报名逻辑不受影响() {
        long classId = createOrg();
        long studentId = createStudent(classId, "legacyCancel");
        long userId = jdbcTemplate.queryForObject(
                "SELECT user_id FROM student WHERE id=?", Long.class, studentId);
        long activityId = createActivity(1L, 2, futureStart(), futureEnd());
        long registrationId = register(activityId, studentId, 1);
        setAuth(userId, "STUDENT");

        registrationService.cancel(activityId);

        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE id=?", Integer.class, registrationId));
        assertEquals("学生主动取消报名", jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM registration WHERE id=?", String.class, registrationId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=?", Integer.class, activityId));
    }

    @Test
    void 并发代取消与学生取消只会单边成功() throws Exception {
        long classId = createOrg();
        long studentId = createStudent(classId, "raceStudent");
        long userId = jdbcTemplate.queryForObject(
                "SELECT user_id FROM student WHERE id=?", Long.class, studentId);
        long activityId = createActivity(1L, 2, futureStart(), futureEnd());
        long registrationId = register(activityId, studentId, 1);

        int[] outcome = runTwo(
                () -> {
                    setAuth(1L, "ADMIN");
                    registrationService.cancelByManager(activityId, registrationId, "并发管理员取消");
                },
                () -> {
                    setAuth(userId, "STUDENT");
                    registrationService.cancel(activityId);
                });

        assertEquals(1, outcome[0], "只能有一个操作成功");
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE id=?", Integer.class, registrationId));
    }

    @Test
    void 并发代取消与签到不会产生已取消但仍有签到() throws Exception {
        long classId = createOrg();
        long studentId = createStudent(classId, "signRace");
        long activityId = createActivity(1L, 2,
                LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1));
        long registrationId = register(activityId, studentId, 1);

        int[] outcome = runTwo(
                () -> {
                    setAuth(1L, "ADMIN");
                    registrationService.cancelByManager(activityId, registrationId, "并发取消vs签到");
                },
                () -> {
                    setAuth(1L, "ADMIN");
                    attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");
                });

        assertEquals(1, outcome[0], "取消与签到只能有一个成功");
        Integer status = jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE id=?", Integer.class, registrationId);
        Integer attendance = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Integer.class, registrationId);
        assertFalse(status == 0 && attendance > 0, "不能出现已取消但仍签到的状态");
    }

    /** 两个并发任务：返回 [成功数, 失败数] */
    private int[] runTwo(Runnable first, Runnable second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger fail = new AtomicInteger();
        AtomicReference<Throwable> unexpected = new AtomicReference<>();

        for (Runnable task : List.of(first, second)) {
            pool.submit(() -> {
                try {
                    ready.countDown();
                    start.await();
                    task.run();
                    success.incrementAndGet();
                } catch (BusinessException e) {
                    fail.incrementAndGet();
                } catch (Throwable t) {
                    fail.incrementAndGet();
                    unexpected.compareAndSet(null, t);
                } finally {
                    SecurityContextHolder.clearContext();
                    done.countDown();
                }
            });
        }
        assertTrue(ready.await(30, TimeUnit.SECONDS));
        start.countDown();
        assertTrue(done.await(60, TimeUnit.SECONDS));
        pool.shutdownNow();
        if (unexpected.get() != null) {
            throw new AssertionError("并发任务出现非业务异常", unexpected.get());
        }
        return new int[]{success.get(), fail.get()};
    }
}
