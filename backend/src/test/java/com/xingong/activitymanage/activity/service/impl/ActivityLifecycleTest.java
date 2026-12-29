package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.dto.ActivityAuditDTO;
import com.xingong.activitymanage.activity.dto.ActivityCancelDTO;
import com.xingong.activitymanage.activity.dto.ActivityUpdateDTO;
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
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 活动全生命周期：提交/审核/驳回/归档 + 通知 + 变更历史 + 统计。
 */
@SpringBootTest
class ActivityLifecycleTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private ActivityService activityService;
    @Autowired
    private RegistrationService registrationService;
    @Autowired
    private AttendanceService attendanceService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p18life" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P18生命周期测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)",
                userId, "P18L" + s);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private long createActivity(long creatorId, int status, LocalDateTime start, int maxParticipants) {
        int s = SEQ.incrementAndGet();
        String name = "P18生命周期活动" + s;
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','慈溪校区',?,?,?,?,?,?,?)",
                name, start.format(FMT), start.plusHours(2).format(FMT),
                start.minusDays(3).format(FMT), start.minusHours(1).format(FMT),
                maxParticipants, status, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private long createRegistration(long activityId, long studentId, int status) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,?)",
                activityId, studentId, status);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?", Long.class,
                activityId, studentId);
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p18life");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private int statusOf(long activityId) {
        return jdbcTemplate.queryForObject("SELECT status FROM activity WHERE id=?", Integer.class, activityId);
    }

    private String activityName(long activityId) {
        return jdbcTemplate.queryForObject("SELECT activity_name FROM activity WHERE id=?", String.class, activityId);
    }

    private long noticeCount(long userId, String noticeType) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND notice_type=?",
                Long.class, userId, noticeType);
    }

    private String noticeContent(long userId, String noticeType) {
        return jdbcTemplate.queryForObject(
                "SELECT content FROM sys_notice WHERE user_id=? AND notice_type=? ORDER BY id DESC LIMIT 1",
                String.class, userId, noticeType);
    }

    private ActivityAuditDTO auditDTO(boolean approved, String remark) {
        ActivityAuditDTO dto = new ActivityAuditDTO();
        dto.setApproved(approved);
        dto.setRemark(remark);
        return dto;
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM evaluation WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_audit WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_change_log WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='GRADE' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='CLASS' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='SKILL' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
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
        SecurityContextHolder.clearContext();
    }

    // ---------- 提交 / 审核 ----------

    @Test
    void 提交审核_审核通过_状态发布并通知负责人() {
        long ownerId = createUser();
        long adminId = createUser();
        long activityId = createActivity(ownerId, ActivityStatus.DRAFT, LocalDateTime.now().plusDays(5), 100);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.submit(activityId);
        assertEquals(ActivityStatus.PENDING, statusOf(activityId));

        setAuth(adminId, "ADMIN");
        activityService.audit(activityId, auditDTO(true, null));

        assertEquals(ActivityStatus.PUBLISHED, statusOf(activityId));
        Long auditor = jdbcTemplate.queryForObject(
                "SELECT auditor_id FROM activity_audit WHERE activity_id=?", Long.class, activityId);
        assertEquals(adminId, auditor, "审核人必须落库");
        assertEquals(1L, noticeCount(ownerId, "ACTIVITY_APPROVED"), "审核通过应通知负责人");
        assertTrue(noticeContent(ownerId, "ACTIVITY_APPROVED").contains(activityName(activityId)));
    }

    @Test
    void 审核驳回_原因必填_并通知负责人() {
        long ownerId = createUser();
        long adminId = createUser();
        long activityId = createActivity(ownerId, ActivityStatus.PENDING, LocalDateTime.now().plusDays(5), 100);

        setAuth(adminId, "ADMIN");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.audit(activityId, auditDTO(false, "  ")));
        assertEquals("驳回原因不能为空", ex.getMessage());
        assertEquals(ActivityStatus.PENDING, statusOf(activityId), "驳回失败不得改变状态");

        activityService.audit(activityId, auditDTO(false, "材料不完整"));
        assertEquals(ActivityStatus.DRAFT, statusOf(activityId));
        assertEquals(1L, noticeCount(ownerId, "ACTIVITY_REJECTED"));
        assertTrue(noticeContent(ownerId, "ACTIVITY_REJECTED").contains("材料不完整"));
    }

    @Test
    void 重复审核_第二次拒绝() {
        long ownerId = createUser();
        long adminId = createUser();
        long activityId = createActivity(ownerId, ActivityStatus.PENDING, LocalDateTime.now().plusDays(5), 100);

        setAuth(adminId, "ADMIN");
        activityService.audit(activityId, auditDTO(true, null));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.audit(activityId, auditDTO(true, null)));
        assertTrue(ex.getMessage().contains("仅待审核状态"));
        Long audits = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_audit WHERE activity_id=?", Long.class, activityId);
        assertEquals(1L, audits, "重复审核不得产生第二条审核记录");
    }

    @Test
    void 并发审核_同一活动仅一次成功() throws Exception {
        long ownerId = createUser();
        long admin1 = createUser();
        long admin2 = createUser();
        long activityId = createActivity(ownerId, ActivityStatus.PENDING, LocalDateTime.now().plusDays(5), 100);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger failure = new AtomicInteger();
        for (long adminId : List.of(admin1, admin2)) {
            pool.submit(() -> {
                try {
                    start.await();
                    setAuth(adminId, "ADMIN");
                    activityService.audit(activityId, auditDTO(true, null));
                    success.incrementAndGet();
                } catch (BusinessException e) {
                    failure.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
        }
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(20, TimeUnit.SECONDS), "审核任务应在超时前结束");

        assertEquals(1, success.get(), "只能有一个管理员审核成功");
        assertEquals(1, failure.get(), "后到的管理员必须被拒绝");
        Long audits = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_audit WHERE activity_id=?", Long.class, activityId);
        assertEquals(1L, audits, "并发审核只能产生一条审核记录");
        assertEquals(ActivityStatus.PUBLISHED, statusOf(activityId));
    }

    // ---------- 归档 ----------

    @Test
    void 已结束活动可归档_归档后只读且禁止报名签到() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        LocalDateTime start = LocalDateTime.now().minusDays(2);
        long activityId = createActivity(ownerId, ActivityStatus.ENDED, start, 100);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.archive(activityId);
        assertEquals(ActivityStatus.ARCHIVED, statusOf(activityId));
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT archive_time FROM activity WHERE id=?", java.sql.Timestamp.class, activityId));
        Long logs = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='ARCHIVE'",
                Long.class, activityId);
        assertEquals(1L, logs, "归档必须记录变更历史");

        BusinessException again = assertThrows(BusinessException.class,
                () -> activityService.archive(activityId));
        assertTrue(again.getMessage().contains("仅已结束或已取消"));

        ActivityUpdateDTO dto = new ActivityUpdateDTO();
        dto.setDescription("归档后修改");
        BusinessException update = assertThrows(BusinessException.class,
                () -> activityService.update(activityId, dto));
        assertTrue(update.getMessage().contains("已归档"));

        setAuth(studentUserId, "STUDENT");
        BusinessException register = assertThrows(BusinessException.class,
                () -> registrationService.register(activityId));
        assertTrue(register.getMessage().contains("归档"));

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException signIn = assertThrows(BusinessException.class,
                () -> attendanceService.manualSignIn(activityId, registrationId, "现场核实到场"));
        assertTrue(signIn.getMessage().contains("暂不可签到"));
    }

    @Test
    void 已发布活动不可归档() {
        long ownerId = createUser();
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED, LocalDateTime.now().plusDays(5), 100);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.archive(activityId));
        assertTrue(ex.getMessage().contains("仅已结束或已取消"));
        assertEquals(ActivityStatus.PUBLISHED, statusOf(activityId));
    }

    // ---------- 取消 ----------

    @Test
    void 取消活动_原因必填_通知有效与待确认学生_记录历史() {
        long ownerId = createUser();
        long studentUserId1 = createUser();
        long studentUserId2 = createUser();
        long studentId1 = createStudent(studentUserId1);
        long studentId2 = createStudent(studentUserId2);
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED, LocalDateTime.now().plusDays(5), 100);
        long registrationId1 = createRegistration(activityId, studentId1, 1);
        createRegistration(activityId, studentId2, 2);

        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityCancelDTO blank = new ActivityCancelDTO();
        blank.setCancelReason("  ");
        assertThrows(BusinessException.class, () -> activityService.cancel(activityId, blank));
        assertEquals(ActivityStatus.PUBLISHED, statusOf(activityId));

        ActivityCancelDTO dto = new ActivityCancelDTO();
        dto.setCancelReason("场地被临时征用");
        activityService.cancel(activityId, dto);

        assertEquals(ActivityStatus.CANCELLED, statusOf(activityId));
        assertEquals("场地被临时征用", jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM activity WHERE id=?", String.class, activityId));
        Long statusLogs = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='CANCEL' "
                        + "AND field_name='status'", Long.class, activityId);
        assertEquals(1L, statusLogs, "活动状态变更应记录一条 CANCEL 历史");
        Long pendingLogs = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='CANCEL' "
                        + "AND field_name='pending_registration_status'", Long.class, activityId);
        assertEquals(1L, pendingLogs, "待确认报名自动取消应记录影响人数历史");
        assertEquals(1L, noticeCount(studentUserId1, "ACTIVITY_CANCELLED"), "有效报名学生应收到活动取消通知");
        assertEquals(0L, noticeCount(studentUserId2, "ACTIVITY_CANCELLED"),
                "待确认学生不应再收到普通活动取消通知");
        assertEquals(1L, noticeCount(studentUserId2, "REGISTRATION_AUTO_CANCELLED"),
                "待确认学生应收到报名自动取消通知");
        assertTrue(noticeContent(studentUserId1, "ACTIVITY_CANCELLED").contains("场地被临时征用"));
        assertTrue(noticeContent(studentUserId2, "REGISTRATION_AUTO_CANCELLED")
                .contains("待确认报名已自动取消"));

        // 待确认报名自动取消：保留原记录，写入取消时间与原因；有效报名不受影响
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE id=?", Integer.class, registrationId1),
                "有效报名不得被误改为已取消");
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE activity_id=? AND student_id=?",
                Integer.class, activityId, studentId2), "待确认报名应自动取消");
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT cancel_time FROM registration WHERE activity_id=? AND student_id=?",
                java.sql.Timestamp.class, activityId, studentId2), "自动取消必须记录取消时间");
        String pendingReason = jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM registration WHERE activity_id=? AND student_id=?",
                String.class, activityId, studentId2);
        assertTrue(pendingReason.contains("活动已取消") && pendingReason.contains("场地被临时征用"),
                "自动取消原因应包含活动取消原因，实际：" + pendingReason);

        // 重复取消：状态校验拒绝，且不产生重复历史/通知
        assertThrows(BusinessException.class, () -> activityService.cancel(activityId, dto));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='CANCEL' "
                        + "AND field_name='status'", Long.class, activityId));
        assertEquals(1L, noticeCount(studentUserId1, "ACTIVITY_CANCELLED"));
        assertEquals(1L, noticeCount(studentUserId2, "REGISTRATION_AUTO_CANCELLED"));

        // 取消后：新报名与签到均被后端阻止，历史报名记录仍可查
        long newStudentUserId = createUser();
        long newStudentId = createStudent(newStudentUserId);
        setAuth(newStudentUserId, "STUDENT");
        BusinessException registerEx = assertThrows(BusinessException.class,
                () -> registrationService.register(activityId));
        assertTrue(registerEx.getMessage().contains("不可报名"));

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException signInEx = assertThrows(BusinessException.class,
                () -> attendanceService.manualSignIn(activityId, registrationId1, "现场核实到场"));
        assertTrue(signInEx.getMessage().contains("不可签到"));
        assertEquals(2L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=?",
                Long.class, activityId), "取消活动不得删除既有报名记录");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND status=1",
                Long.class, activityId), "有效报名历史必须保留");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND status=0",
                Long.class, activityId), "待确认报名应转为已取消历史");

        setAuth(newStudentUserId, "STUDENT");
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND student_id=?",
                Long.class, activityId, newStudentId));
    }

    // ---------- 基础编辑边界 ----------

    @Test
    void 已发布活动_基础编辑不得直接改地点() {
        long ownerId = createUser();
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED, LocalDateTime.now().plusDays(5), 100);

        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityUpdateDTO location = new ActivityUpdateDTO();
        location.setLocation("新的地点");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.update(activityId, location));
        assertTrue(ex.getMessage().contains("关键信息变更"));

        ActivityUpdateDTO description = new ActivityUpdateDTO();
        description.setDescription("仅修改简介");
        assertDoesNotThrow(() -> activityService.update(activityId, description));
        assertEquals("仅修改简介", jdbcTemplate.queryForObject(
                "SELECT description FROM activity WHERE id=?", String.class, activityId));
    }

    // ---------- 统计 ----------

    @Test
    void 统计_负责人仅统计自己创建的活动() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        createActivity(ownerId, ActivityStatus.DRAFT, LocalDateTime.now().plusDays(5), 100);
        createActivity(ownerId, ActivityStatus.PUBLISHED, LocalDateTime.now().plusDays(5), 100);
        long ended = createActivity(ownerId, ActivityStatus.ENDED, LocalDateTime.now().minusDays(1), 100);
        createActivity(otherOwnerId, ActivityStatus.PUBLISHED, LocalDateTime.now().plusDays(5), 100);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.archive(ended);

        var stats = activityService.stats();
        assertEquals(3, stats.getTotal(), "负责人只统计自己的活动");
        assertEquals(1, stats.getDraft());
        assertEquals(1, stats.getPublished());
        assertEquals(1, stats.getArchived());
        assertEquals(0, stats.getEnded());
    }
}
