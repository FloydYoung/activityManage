package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.dto.ActivityCancelDTO;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 第三阶段第 1 批规则：D1（取消活动的待确认报名）、D3/D7（结束后报名操作）、归档兼容。
 */
@SpringBootTest
class LifecycleRulesBatch1Test {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private ActivityService activityService;
    @Autowired
    private RegistrationService registrationService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p20life" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P20生命周期规则测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)",
                userId, "P20L" + s);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private long createActivity(long creatorId, int status, LocalDateTime start, LocalDateTime end) {
        int s = SEQ.incrementAndGet();
        String name = "P20生命周期规则活动" + s;
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','慈溪校区',?,?,?,?,100,?,?)",
                name, start.format(FMT), end.format(FMT),
                start.minusDays(3).format(FMT), start.minusMinutes(1).format(FMT), status, creatorId);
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

    private void signIn(long registrationId, long operatorId) {
        jdbcTemplate.update("INSERT INTO attendance(registration_id, operator_id) VALUES(?,?)",
                registrationId, operatorId);
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p20life");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private int registrationStatus(long activityId, long studentId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE activity_id=? AND student_id=?",
                Integer.class, activityId, studentId);
    }

    private String registrationReason(long activityId, long studentId) {
        return jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM registration WHERE activity_id=? AND student_id=?",
                String.class, activityId, studentId);
    }

    private long noticeTotal(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=?", Long.class, userId);
    }

    private long noticeCount(long userId, String type) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND notice_type=?",
                Long.class, userId, type);
    }

    private String noticeContent(long userId, String type) {
        return jdbcTemplate.queryForObject(
                "SELECT content FROM sys_notice WHERE user_id=? AND notice_type=? ORDER BY id DESC LIMIT 1",
                String.class, userId, type);
    }

    private long insertNotice(long userId, String title, String content) {
        jdbcTemplate.update(
                "INSERT INTO sys_notice(user_id, notice_type, title, content, biz_type, biz_id, read_status) "
                        + "VALUES(?,?,?,?,?,?,0)",
                userId, "ACTIVITY_CHANGED", title, content, "ACTIVITY", 1L);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM sys_notice WHERE user_id=? AND title=?", Long.class, userId, title);
    }

    private String activityStatusLabel(long activityId) {
        return String.valueOf(jdbcTemplate.queryForObject(
                "SELECT status FROM activity WHERE id=?", Integer.class, activityId));
    }

    private ActivityCancelDTO cancelDTO(String reason) {
        ActivityCancelDTO dto = new ActivityCancelDTO();
        dto.setCancelReason(reason);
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
            jdbcTemplate.update("DELETE FROM activity_change_log WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_audit WHERE activity_id=?", aid);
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

    // ---------- D1：取消活动 ----------

    @Test
    void 取消活动_自动取消全部待确认报名_保留有效报名历史() {
        long ownerId = createUser();
        long user1 = createUser();
        long user2 = createUser();
        long user3 = createUser();
        long student1 = createStudent(user1);
        long student2 = createStudent(user2);
        long student3 = createStudent(user3);
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED,
                LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusHours(2));
        createRegistration(activityId, student1, 1);
        createRegistration(activityId, student2, 2);
        createRegistration(activityId, student3, 2);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.cancel(activityId, cancelDTO("场地被临时征用"));

        assertEquals("5", activityStatusLabel(activityId));
        assertEquals(1, registrationStatus(activityId, student1), "有效报名不得被误改");
        assertEquals(0, registrationStatus(activityId, student2), "待确认报名应自动取消");
        assertEquals(0, registrationStatus(activityId, student3), "待确认报名应自动取消");
        assertTrue(registrationReason(activityId, student2).contains("活动已取消：场地被临时征用"));
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT cancel_time FROM registration WHERE activity_id=? AND student_id=?", Timestamp.class,
                activityId, student2), "自动取消必须记录取消时间");
        assertEquals(3L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=?", Long.class, activityId),
                "自动取消必须保留报名行，不得删除历史");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='CANCEL' "
                        + "AND field_name='status'", Long.class, activityId));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='CANCEL' "
                        + "AND field_name='pending_registration_status'", Long.class, activityId));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND notice_type='ACTIVITY_CANCELLED'",
                Long.class, user1));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND notice_type='ACTIVITY_CANCELLED'",
                Long.class, user2), "待确认学生不应收到普通取消通知");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND notice_type='REGISTRATION_AUTO_CANCELLED'",
                Long.class, user2));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND notice_type='REGISTRATION_AUTO_CANCELLED'",
                Long.class, user3));
    }

    // ---------- D6：取消他人活动时通知创建人 ----------

    @Test
    void 管理员取消他人活动_通知真实创建人且不误发操作管理员() {
        long ownerId = createUser();
        long adminId = createUser();
        long validUserId = createUser();
        long pendingUserId = createUser();
        long validStudentId = createStudent(validUserId);
        long pendingStudentId = createStudent(pendingUserId);
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED,
                LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusHours(2));
        createRegistration(activityId, validStudentId, 1);
        createRegistration(activityId, pendingStudentId, 2);

        setAuth(adminId, "ADMIN");
        activityService.cancel(activityId, cancelDTO("管理员取消他人活动"));

        assertEquals(1L, noticeCount(ownerId, "ACTIVITY_CANCELLED"),
                "真实创建人必须收到取消通知");
        assertTrue(noticeContent(ownerId, "ACTIVITY_CANCELLED").contains("您创建的活动"));
        assertEquals(0L, noticeTotal(adminId),
                "创建人通知不得误发给当前操作管理员");
        assertEquals(1L, noticeCount(validUserId, "ACTIVITY_CANCELLED"));
        assertEquals(1L, noticeCount(pendingUserId, "REGISTRATION_AUTO_CANCELLED"));
        assertEquals(1L, noticeTotal(validUserId));
        assertEquals(1L, noticeTotal(pendingUserId));
    }

    @Test
    void 创建人同时是有效报名学生_取消时只收到一条合并通知() {
        long bothUserId = createUser();
        long adminId = createUser();
        long studentId = createStudent(bothUserId);
        long activityId = createActivity(bothUserId, ActivityStatus.PUBLISHED,
                LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusHours(2));
        createRegistration(activityId, studentId, 1);

        setAuth(adminId, "ADMIN");
        activityService.cancel(activityId, cancelDTO("管理员取消活动"));

        assertEquals(1L, noticeTotal(bothUserId),
                "同一人兼具创建人与学生身份时，同一次操作只能收到一条通知");
        assertEquals(1L, noticeCount(bothUserId, "ACTIVITY_CANCELLED"));
        String content = noticeContent(bothUserId, "ACTIVITY_CANCELLED");
        assertTrue(content.contains("已取消"));
        assertTrue(content.contains("您创建的活动"), "合并正文必须保留创建人身份信息，实际：" + content);
    }

    @Test
    void 负责人取消自己的活动_不发送创建人通知() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED,
                LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusHours(2));
        createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.cancel(activityId, cancelDTO("负责人自行取消"));

        assertEquals(0L, noticeTotal(ownerId),
                "操作人就是创建人时，不得额外发送创建人通知");
        assertEquals(1L, noticeCount(studentUserId, "ACTIVITY_CANCELLED"));
        assertEquals(1L, noticeTotal(studentUserId));
    }

    @Test
    void 管理员取消无报名活动_仍通知真实创建人() {
        long ownerId = createUser();
        long adminId = createUser();
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED,
                LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusHours(2));

        setAuth(adminId, "ADMIN");
        activityService.cancel(activityId, cancelDTO("活动计划取消"));

        assertEquals(1L, noticeTotal(ownerId), "即使没有报名学生，创建人仍须收到取消通知");
        assertEquals(1L, noticeCount(ownerId, "ACTIVITY_CANCELLED"));
        assertEquals(0L, noticeTotal(adminId));
    }

    @Test
    void 管理员取消他人活动_创建人同时是待确认学生_只合并为一条通知() {
        long ownerId = createUser();
        long adminId = createUser();
        long studentId = createStudent(ownerId);
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED,
                LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusHours(2));
        createRegistration(activityId, studentId, 2);

        setAuth(adminId, "ADMIN");
        activityService.cancel(activityId, cancelDTO("管理员取消活动"));

        assertEquals(1L, noticeTotal(ownerId),
                "创建人兼具待确认学生身份时，同一次操作只能收到一条通知");
        assertEquals(1L, noticeCount(ownerId, "REGISTRATION_AUTO_CANCELLED"));
        assertEquals(0L, noticeCount(ownerId, "ACTIVITY_CANCELLED"));
        String content = noticeContent(ownerId, "REGISTRATION_AUTO_CANCELLED");
        assertTrue(content.contains("待确认报名已自动取消"), "实际：" + content);
        assertTrue(content.contains("您创建的活动"), "合并后必须保留创建人信息，实际：" + content);
        // 既有实现合并后沿用学生侧标题「活动取消，报名自动取消」；是否优先表达创建人事件
        // 属于待业务确认事项，本次回归不改变标题策略。
        assertEquals(0L, noticeTotal(adminId), "不得误发当前操作管理员");
    }

    @Test
    void 活动取消后_遗留待确认报名不得再确认() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, ActivityStatus.CANCELLED,
                LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusHours(2));
        createRegistration(activityId, studentId, 2);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> registrationService.confirm(activityId));
        assertTrue(ex.getMessage().contains("已取消"), "实际：" + ex.getMessage());
        assertEquals(2, registrationStatus(activityId, studentId), "拒绝确认不得改写报名状态");
    }

    // ---------- D7：归档 ----------

    @Test
    void 归档活动_自动取消待确认报名_保留有效报名并记录历史() {
        long ownerId = createUser();
        long studentUser1 = createUser();
        long studentUser2 = createUser();
        long student1 = createStudent(studentUser1);
        long student2 = createStudent(studentUser2);
        long activityId = createActivity(ownerId, ActivityStatus.ENDED,
                LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(2).plusHours(2));
        createRegistration(activityId, student1, 1);
        createRegistration(activityId, student2, 2);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.archive(activityId);

        assertEquals("6", activityStatusLabel(activityId));
        assertEquals(1, registrationStatus(activityId, student1), "有效报名历史不得被归档改写");
        assertEquals(0, registrationStatus(activityId, student2), "遗留待确认报名应自动取消");
        assertEquals("活动已归档，待确认报名自动取消",
                registrationReason(activityId, student2));
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT cancel_time FROM registration WHERE activity_id=? AND student_id=?", Timestamp.class,
                activityId, student2));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='ARCHIVE' "
                        + "AND field_name='status'", Long.class, activityId));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='ARCHIVE' "
                        + "AND field_name='pending_registration_status'", Long.class, activityId));
        assertEquals(0L, noticeTotal(studentUser1), "D9：归档不得通知有效报名学生");
        assertEquals(0L, noticeTotal(studentUser2),
                "D9：归档触发的待确认自动取消也不得发送通知");
        assertEquals(0L, noticeCount(studentUser2, "REGISTRATION_AUTO_CANCELLED"));
        assertEquals(0L, noticeCount(studentUser2, "ACTIVITY_CANCELLED"));
        assertEquals(0L, noticeCount(studentUser2, "ACTIVITY_CHANGED"));
    }

    @Test
    void 已取消活动归档_遗留待确认报名也自动取消() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, ActivityStatus.CANCELLED,
                LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusHours(2));
        // 模拟历史遗留：活动取消早于本次规则上线，待确认报名仍停留在 status=2
        createRegistration(activityId, studentId, 2);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.archive(activityId);

        assertEquals("6", activityStatusLabel(activityId));
        assertEquals(0, registrationStatus(activityId, studentId));
        assertEquals("活动已归档，待确认报名自动取消",
                registrationReason(activityId, studentId));
        assertEquals(0L, noticeTotal(studentUserId),
                "D9：已取消活动归档同样不得新增学生通知");
    }

    @Test
    void 归档_既有通知不得删除或覆盖() {
        long ownerId = createUser();
        long validUserId = createUser();
        long pendingUserId = createUser();
        long validStudentId = createStudent(validUserId);
        long pendingStudentId = createStudent(pendingUserId);
        long activityId = createActivity(ownerId, ActivityStatus.ENDED,
                LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(2).plusHours(2));
        createRegistration(activityId, validStudentId, 1);
        createRegistration(activityId, pendingStudentId, 2);
        long validNoticeId = insertNotice(validUserId, "归档前通知-有效", "归档前已存在的内容-有效");
        long pendingNoticeId = insertNotice(pendingUserId, "归档前通知-待确认", "归档前已存在的内容-待确认");

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.archive(activityId);

        assertEquals("归档前已存在的内容-有效", jdbcTemplate.queryForObject(
                "SELECT content FROM sys_notice WHERE id=?", String.class, validNoticeId));
        assertEquals("归档前已存在的内容-待确认", jdbcTemplate.queryForObject(
                "SELECT content FROM sys_notice WHERE id=?", String.class, pendingNoticeId));
        assertEquals(1L, noticeTotal(validUserId), "归档不得新增有效报名学生通知");
        assertEquals(1L, noticeTotal(pendingUserId), "归档不得新增待确认学生通知");
    }

    // ---------- D3：活动结束后的报名操作 ----------

    @Test
    void 活动已结束_有效报名不可取消() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, ActivityStatus.ENDED,
                LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(2).plusHours(2));
        createRegistration(activityId, studentId, 1);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> registrationService.cancel(activityId));
        assertTrue(ex.getMessage().contains("活动已结束"), "实际：" + ex.getMessage());
        assertEquals(1, registrationStatus(activityId, studentId));
    }

    @Test
    void 结束时间已过但状态未更新_有效报名仍不可取消() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        // 定时任务尚未把状态改为 4，但 end_time 已过：不得凭状态绕过结束边界
        long activityId = createActivity(ownerId, ActivityStatus.IN_PROGRESS,
                LocalDateTime.now().minusHours(3), LocalDateTime.now().minusHours(1));
        createRegistration(activityId, studentId, 1);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> registrationService.cancel(activityId));
        assertTrue(ex.getMessage().contains("活动已结束"), "实际：" + ex.getMessage());
        assertEquals(1, registrationStatus(activityId, studentId));
    }

    @Test
    void 活动已结束_待确认报名可主动取消() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, ActivityStatus.ENDED,
                LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(2).plusHours(2));
        createRegistration(activityId, studentId, 2);

        setAuth(studentUserId, "STUDENT");
        registrationService.cancel(activityId);

        assertEquals(0, registrationStatus(activityId, studentId));
        assertTrue(registrationReason(activityId, studentId).contains("待确认"));
    }

    @Test
    void 结束时间已过但状态未更新_待确认报名可主动取消() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, ActivityStatus.IN_PROGRESS,
                LocalDateTime.now().minusHours(3), LocalDateTime.now().minusHours(1));
        createRegistration(activityId, studentId, 2);

        setAuth(studentUserId, "STUDENT");
        registrationService.cancel(activityId);

        assertEquals(0, registrationStatus(activityId, studentId));
        assertTrue(registrationReason(activityId, studentId).contains("待确认"));
    }

    @Test
    void 结束时间已过但状态未更新_待确认报名不得再确认() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, ActivityStatus.IN_PROGRESS,
                LocalDateTime.now().minusHours(3), LocalDateTime.now().minusHours(1));
        createRegistration(activityId, studentId, 2);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> registrationService.confirm(activityId));
        assertTrue(ex.getMessage().contains("活动已结束"), "实际：" + ex.getMessage());
        assertEquals(2, registrationStatus(activityId, studentId));
    }

    @Test
    void 已签到报名_仍按签到撤销规则拒绝取消() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, ActivityStatus.IN_PROGRESS,
                LocalDateTime.now().minusHours(1), LocalDateTime.now().plusHours(1));
        long registrationId = createRegistration(activityId, studentId, 1);
        signIn(registrationId, ownerId);

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> registrationService.cancel(activityId));
        assertTrue(ex.getMessage().contains("已签到"), "实际：" + ex.getMessage());
        assertEquals(1, registrationStatus(activityId, studentId));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, registrationId),
                "取消被拒不得影响既有签到记录");
    }

    // ---------- 越权 ----------

    @Test
    void 未授权用户_不得取消他人活动且不得影响他人报名() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long studentUserId = createUser();
        long otherStudentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createStudent(otherStudentUserId);
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED,
                LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusHours(2));
        createRegistration(activityId, studentId, 1);

        setAuth(otherOwnerId, "ACTIVITY_OWNER");
        BusinessException ownerEx = assertThrows(BusinessException.class,
                () -> activityService.cancel(activityId, cancelDTO("越权取消")));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ownerEx.getCode());
        assertTrue(ownerEx.getMessage().contains("无权操作该活动"));
        assertEquals("2", activityStatusLabel(activityId), "越权取消不得改变活动状态");
        assertEquals(1, registrationStatus(activityId, studentId));

        setAuth(otherStudentUserId, "STUDENT");
        BusinessException studentEx = assertThrows(BusinessException.class,
                () -> registrationService.cancel(activityId));
        assertTrue(studentEx.getMessage().contains("尚未报名"), "实际：" + studentEx.getMessage());
        assertEquals(1, registrationStatus(activityId, studentId), "他人取消不得影响原报名");
    }
}
