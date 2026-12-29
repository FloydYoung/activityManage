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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 管理员/负责人处理待确认报名：代确认、代取消、日志、回滚与并发。
 */
@SpringBootTest
class RegistrationPendingManagerTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private RegistrationService registrationService;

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
        String majorName = "待确认专业" + s;
        String gradeName = "待确认年级" + s;
        String className = "待确认班级" + s;
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "rpm" + s, majorName);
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
        String studentNo = "RPM" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,?)",
                userId, studentNo, classId);
        Long studentId = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(studentId);
        return studentId;
    }

    private long createActivity(long creatorId, int status, LocalDateTime start, LocalDateTime end, int max) {
        int s = SEQ.incrementAndGet();
        String name = "待确认测试活动" + s;
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'待确认测试','测试地点',?,?,NULL,?,?,?,?)",
                name, FMT.format(start), FMT.format(end), FMT.format(start.minusDays(1)), max, status, creatorId);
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

    private void setAuth(long userId, String role) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("pending-test");
        loginUser.setRoles(List.of(role));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    private LocalDateTime futureStart() {
        return LocalDateTime.of(2026, 12, 20, 9, 0);
    }

    private LocalDateTime futureEnd() {
        return LocalDateTime.of(2026, 12, 20, 11, 0);
    }

    @AfterEach
    void cleanup() {
        for (Long registrationId : registrationIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id=?", registrationId);
            jdbcTemplate.update("DELETE FROM evaluation WHERE registration_id=?", registrationId);
        }
        for (Long activityId : activityIds) {
            jdbcTemplate.update("DELETE FROM activity_change_log WHERE activity_id=?", activityId);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?", activityId);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='GRADE' AND activity_id=?", activityId);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='CLASS' AND activity_id=?", activityId);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='SKILL' AND activity_id=?", activityId);
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", activityId);
        }
        for (Long studentId : studentIds) {
            jdbcTemplate.update("DELETE FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", studentId);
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

    private Integer status(long registrationId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE id=?", Integer.class, registrationId);
    }

    private int logCount(long activityId, String type) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type=?",
                Integer.class, activityId, type);
    }

    @Test
    void 管理员和当前负责人代确认成功并写日志() {
        long classId = createOrg();
        long studentId = createStudent(classId, "confirmA");
        long ownerId = createUser("confirmOwner");
        long activityAdmin = createActivity(1L, 2, futureStart(), futureEnd(), 10);
        long regAdmin = register(activityAdmin, studentId, 2);
        jdbcTemplate.update("UPDATE registration SET cancel_time=NOW(), cancel_reason='旧数据' WHERE id=?", regAdmin);
        setAuth(1L, "ADMIN");

        registrationService.confirmByManager(activityAdmin, regAdmin);

        assertEquals(1, status(regAdmin));
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT confirm_time FROM registration WHERE id=?", LocalDateTime.class, regAdmin));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT cancel_time FROM registration WHERE id=?", LocalDateTime.class, regAdmin));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM registration WHERE id=?", String.class, regAdmin));
        java.util.Map<String, Object> log = jdbcTemplate.queryForMap(
                "SELECT change_type,field_name,old_value,new_value,reason,operator_id "
                        + "FROM activity_change_log WHERE activity_id=?", activityAdmin);
        assertEquals("REGISTRATION_CONFIRM", log.get("change_type"));
        assertEquals("registration_status", log.get("field_name"));
        assertEquals("registrationId=" + regAdmin + ",status=2", log.get("old_value"));
        assertEquals("status=1", log.get("new_value"));
        assertEquals(1L, ((Number) log.get("operator_id")).longValue());

        long ownerStudent = createStudent(classId, "confirmOwnerStudent");
        long activityOwner = createActivity(ownerId, 2, futureStart(), futureEnd(), 10);
        long regOwner = register(activityOwner, ownerStudent, 2);
        setAuth(ownerId, "ACTIVITY_OWNER");
        registrationService.confirmByManager(activityOwner, regOwner);
        assertEquals(1, status(regOwner));
        assertEquals(1, logCount(activityOwner, "REGISTRATION_CONFIRM"));
    }

    @Test
    void 代确认权限和状态及活动状态校验() {
        long classId = createOrg();
        long studentId = createStudent(classId, "confirmReject");
        long registeredStudent = createStudent(classId, "confirmRegistered");
        long cancelledStudent = createStudent(classId, "confirmCancelled");
        long ownerId = createUser("rejectOwner");
        long otherOwner = createUser("rejectOther");
        long activity = createActivity(ownerId, 2, futureStart(), futureEnd(), 10);
        long pending = register(activity, studentId, 2);
        long registered = register(activity, registeredStudent, 1);
        long cancelled = register(activity, cancelledStudent, 0);

        setAuth(otherOwner, "ACTIVITY_OWNER");
        assertThrows(BusinessException.class,
                () -> registrationService.confirmByManager(activity, pending));
        setAuth(studentId, "STUDENT");
        assertThrows(BusinessException.class,
                () -> registrationService.confirmByManager(activity, pending));
        setAuth(1L, "ADMIN");
        assertThrows(BusinessException.class,
                () -> registrationService.confirmByManager(99999999L, pending));
        assertThrows(BusinessException.class,
                () -> registrationService.confirmByManager(activity, 99999999L));
        assertThrows(BusinessException.class,
                () -> registrationService.confirmByManager(activity, registered));
        assertThrows(BusinessException.class,
                () -> registrationService.confirmByManager(activity, cancelled));

        long ended = createActivity(1L, 4, LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(1), 10);
        long endedReg = register(ended, studentId, 2);
        long cancelledActivity = createActivity(1L, 5, futureStart(), futureEnd(), 10);
        long cancelledReg = register(cancelledActivity, studentId, 2);
        long archived = createActivity(1L, 6, futureStart(), futureEnd(), 10);
        long archivedReg = register(archived, studentId, 2);
        assertThrows(BusinessException.class, () -> registrationService.confirmByManager(ended, endedReg));
        assertThrows(BusinessException.class,
                () -> registrationService.confirmByManager(cancelledActivity, cancelledReg));
        assertThrows(BusinessException.class, () -> registrationService.confirmByManager(archived, archivedReg));
    }

    @Test
    void 代确认重新执行资格容量课表和活动冲突校验() {
        long classId = createOrg();
        long studentId = createStudent(classId, "confirmRules");
        long activity = createActivity(1L, 2, LocalDateTime.of(2026, 12, 7, 9, 0),
                LocalDateTime.of(2026, 12, 7, 11, 0), 10);
        long pending = register(activity, studentId, 2);
        setAuth(1L, "ADMIN");

        // 资格不符
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO major(major_code,major_name) VALUES(?,?)", "other" + s, "其他专业" + s);
        Long otherMajor = jdbcTemplate.queryForObject(
                "SELECT id FROM major WHERE major_name=?", Long.class, "其他专业" + s);
        majorIds.add(otherMajor);
        jdbcTemplate.update("INSERT INTO activity_requirement(activity_id,major_id) VALUES(?,?)",
                activity, otherMajor);
        assertThrows(BusinessException.class, () -> registrationService.confirmByManager(activity, pending));
        jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?", activity);
        assertEquals(2, status(pending));

        // 容量已满
        long fullActivity = createActivity(1L, 2, futureStart(), futureEnd(), 1);
        long fullPending = register(fullActivity, studentId, 2);
        long otherStudent = createStudent(classId, "capacityOther");
        register(fullActivity, otherStudent, 1);
        assertThrows(BusinessException.class,
                () -> registrationService.confirmByManager(fullActivity, fullPending));

        // 课表冲突（测试学期 2026-09-07 起，12-07 星期一 09:00-11:00）
        jdbcTemplate.update("INSERT INTO sys_file(original_name,storage_name,storage_path,uploader_id) SELECT 'course','course','course',user_id FROM student WHERE id=?",studentId);
        Long fileId=jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        jdbcTemplate.update("INSERT INTO schedule_import(student_id,file_id) VALUES(?,?)",studentId,fileId);
        Long importId=jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        jdbcTemplate.update(
                "INSERT INTO schedule_course(import_id, course_name, weekday, start_section, "
                        + "end_section, start_week, end_week, week_type) VALUES(?,'冲突课程',1,2,3,1,30,0)",
                importId);
        assertThrows(BusinessException.class, () -> registrationService.confirmByManager(activity, pending));
        jdbcTemplate.update("DELETE FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", studentId);
        jdbcTemplate.update("DELETE FROM schedule_import WHERE id=?",importId);
        jdbcTemplate.update("DELETE FROM sys_file WHERE id=?",fileId);

        // 其他有效活动冲突
        long otherActivity = createActivity(1L, 2, LocalDateTime.of(2026, 12, 7, 10, 0),
                LocalDateTime.of(2026, 12, 7, 12, 0), 10);
        register(otherActivity, studentId, 1);
        assertThrows(BusinessException.class, () -> registrationService.confirmByManager(activity, pending));
        assertEquals(2, status(pending));
    }

    @Test
    void 代确认日志失败整体回滚() {
        long classId = createOrg();
        long studentId = createStudent(classId, "confirmRollback");
        long activity = createActivity(1L, 2, futureStart(), futureEnd(), 10);
        long pending = register(activity, studentId, 2);
        setAuth(99999999L, "ADMIN");

        assertThrows(Exception.class, () -> registrationService.confirmByManager(activity, pending));

        assertEquals(2, status(pending));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT confirm_time FROM registration WHERE id=?", LocalDateTime.class, pending));
        assertEquals(0, logCount(activity, "REGISTRATION_CONFIRM"));
    }

    @Test
    void 学生确认逻辑保持可用且不写管理日志() {
        long classId = createOrg();
        long studentId = createStudent(classId, "studentConfirm");
        long userId = jdbcTemplate.queryForObject(
                "SELECT user_id FROM student WHERE id=?", Long.class, studentId);
        long activity = createActivity(1L, 2, futureStart(), futureEnd(), 10);
        long pending = register(activity, studentId, 2);
        setAuth(userId, "STUDENT");

        registrationService.confirm(activity);

        assertEquals(1, status(pending));
        assertEquals(0, logCount(activity, "REGISTRATION_CONFIRM"));
    }

    @Test
    void 管理员和负责人代取消待确认成功及活动结束场景() {
        long classId = createOrg();
        long studentId = createStudent(classId, "cancelPending");
        long ownerId = createUser("pendingOwner");
        long activity = createActivity(ownerId, 4,
                LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(1), 10);
        long pending = register(activity, studentId, 2);
        setAuth(ownerId, "ACTIVITY_OWNER");

        registrationService.cancelPendingByManager(activity, pending, " 负责人清理待确认 ");
        assertEquals(0, status(pending));
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT cancel_time FROM registration WHERE id=?", LocalDateTime.class, pending));
        assertEquals("负责人清理待确认", jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM registration WHERE id=?", String.class, pending));
        java.util.Map<String, Object> log = jdbcTemplate.queryForMap(
                "SELECT change_type,field_name,old_value,new_value,operator_id "
                        + "FROM activity_change_log WHERE activity_id=?", activity);
        assertEquals("REGISTRATION_PENDING_CANCEL", log.get("change_type"));
        assertEquals("registration_status", log.get("field_name"));
        assertEquals("registrationId=" + pending + ",status=2", log.get("old_value"));
        assertEquals("status=0", log.get("new_value"));
        assertEquals(ownerId, ((Number) log.get("operator_id")).longValue());

        // 活动结束仍允许；管理员可操作
        long adminActivity = createActivity(1L, 4,
                LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(1), 10);
        long adminPending = register(adminActivity, studentId, 2);
        setAuth(1L, "ADMIN");
        registrationService.cancelPendingByManager(adminActivity, adminPending, "管理员清理");
        assertEquals(0, status(adminPending));
    }

    @Test
    void 代取消待确认权限状态原因与活动状态校验() {
        long classId = createOrg();
        long studentId = createStudent(classId, "cancelReject");
        long validStudent = createStudent(classId, "cancelValidStudent");
        long cancelledStudent = createStudent(classId, "cancelCancelledStudent");
        long ownerId = createUser("cancelOwner");
        long otherOwner = createUser("cancelOther");
        long activity = createActivity(ownerId, 2, futureStart(), futureEnd(), 10);
        long pending = register(activity, studentId, 2);
        long valid = register(activity, validStudent, 1);
        long cancelled = register(activity, cancelledStudent, 0);

        setAuth(otherOwner, "ACTIVITY_OWNER");
        assertThrows(BusinessException.class,
                () -> registrationService.cancelPendingByManager(activity, pending, "越权"));
        setAuth(studentId, "STUDENT");
        assertThrows(BusinessException.class,
                () -> registrationService.cancelPendingByManager(activity, pending, "学生"));
        setAuth(1L, "ADMIN");
        assertThrows(BusinessException.class,
                () -> registrationService.cancelPendingByManager(activity, valid, "状态1"));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelPendingByManager(activity, cancelled, "状态0"));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelPendingByManager(activity, pending, "   "));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelPendingByManager(activity, pending, "a".repeat(501)));
        assertEquals(2, status(pending));

        long cancelledActivity = createActivity(1L, 5, futureStart(), futureEnd(), 10);
        long cancelledReg = register(cancelledActivity, studentId, 2);
        long archived = createActivity(1L, 6, futureStart(), futureEnd(), 10);
        long archivedReg = register(archived, studentId, 2);
        assertThrows(BusinessException.class,
                () -> registrationService.cancelPendingByManager(cancelledActivity, cancelledReg, "已取消"));
        assertThrows(BusinessException.class,
                () -> registrationService.cancelPendingByManager(archived, archivedReg, "已归档"));
    }

    @Test
    void 有效报名代取消原有规则不受影响() {
        long classId = createOrg();
        long studentId = createStudent(classId, "validUnaffected");
        long activity = createActivity(1L, 2, futureStart(), futureEnd(), 10);
        long valid = register(activity, studentId, 1);
        setAuth(1L, "ADMIN");

        assertThrows(BusinessException.class,
                () -> registrationService.cancelPendingByManager(activity, valid, "不能用待确认接口"));
        registrationService.cancelByManager(activity, valid, "有效报名代取消");
        assertEquals(0, status(valid));
        assertEquals(0, logCount(activity, "REGISTRATION_PENDING_CANCEL"));
        assertEquals(1, logCount(activity, "REGISTRATION_CANCEL"));
    }

    @Test
    void 代取消日志失败整体回滚() {
        long classId = createOrg();
        long studentId = createStudent(classId, "cancelRollback");
        long activity = createActivity(1L, 4, LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(1), 10);
        long pending = register(activity, studentId, 2);
        setAuth(99999999L, "ADMIN");

        assertThrows(Exception.class,
                () -> registrationService.cancelPendingByManager(activity, pending, "回滚测试"));

        assertEquals(2, status(pending));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT cancel_time FROM registration WHERE id=?", LocalDateTime.class, pending));
        assertEquals(0, logCount(activity, "REGISTRATION_PENDING_CANCEL"));
    }

    @Test
    void 并发代确认与学生确认只有一次状态变更() throws Exception {
        long classId = createOrg();
        long studentId = createStudent(classId, "raceConfirm");
        long userId = jdbcTemplate.queryForObject(
                "SELECT user_id FROM student WHERE id=?", Long.class, studentId);
        long activity = createActivity(1L, 2, futureStart(), futureEnd(), 10);
        long pending = register(activity, studentId, 2);

        int[] outcome = runTwo(
                () -> { setAuth(1L, "ADMIN"); registrationService.confirmByManager(activity, pending); },
                () -> { setAuth(userId, "STUDENT"); registrationService.confirm(activity); });

        assertEquals(1, outcome[0]);
        assertEquals(1, status(pending));
        assertEquals(0, logCount(activity, "REGISTRATION_PENDING_CANCEL"));
    }

    @Test
    void 并发代取消与学生取消只有一次状态变更() throws Exception {
        long classId = createOrg();
        long studentId = createStudent(classId, "raceCancel");
        long userId = jdbcTemplate.queryForObject(
                "SELECT user_id FROM student WHERE id=?", Long.class, studentId);
        long activity = createActivity(1L, 4, LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(1), 10);
        long pending = register(activity, studentId, 2);

        int[] outcome = runTwo(
                () -> { setAuth(1L, "ADMIN"); registrationService.cancelPendingByManager(activity, pending, "并发代取消"); },
                () -> { setAuth(userId, "STUDENT"); registrationService.cancel(activity); });

        assertEquals(1, outcome[0]);
        assertEquals(0, status(pending));
    }

    @Test
    void 并发代确认与代取消只有一次状态变更() throws Exception {
        long classId = createOrg();
        long studentId = createStudent(classId, "raceBoth");
        long activity = createActivity(1L, 2, futureStart(), futureEnd(), 10);
        long pending = register(activity, studentId, 2);

        int[] outcome = runTwo(
                () -> { setAuth(1L, "ADMIN"); registrationService.confirmByManager(activity, pending); },
                () -> { setAuth(1L, "ADMIN"); registrationService.cancelPendingByManager(activity, pending, "并发取消"); });

        assertEquals(1, outcome[0]);
        Integer finalStatus = status(pending);
        assertTrue(finalStatus == 1 || finalStatus == 0);
        assertEquals(1, logCount(activity, finalStatus == 1 ? "REGISTRATION_CONFIRM" : "REGISTRATION_PENDING_CANCEL"));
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
