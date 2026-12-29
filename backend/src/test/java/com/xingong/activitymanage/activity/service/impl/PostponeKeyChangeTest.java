package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.dto.ActivityCancelDTO;
import com.xingong.activitymanage.activity.dto.ActivityKeyChangeDTO;
import com.xingong.activitymanage.activity.dto.ActivityPostponeDTO;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.activity.vo.RegistrationStatsVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 活动延期（待确认 / 自动取消 / 名额）与关键信息变更（影响评估 / 历史 / 通知）。
 */
@SpringBootTest
class PostponeKeyChangeTest {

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
    private final List<Long> fileIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p18post" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P18延期测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)",
                userId, "P18P" + s);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    /** 已发布活动（历史夹具默认 status=2） */
    private long createActivity(long creatorId, LocalDateTime start, int maxParticipants) {
        return createActivity(creatorId, ActivityStatus.PUBLISHED, start, start.plusHours(2), maxParticipants);
    }

    private long createActivity(long creatorId, int status, LocalDateTime start, LocalDateTime end,
                                int maxParticipants) {
        int s = SEQ.incrementAndGet();
        String name = "P18延期活动" + s;
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','慈溪校区',?,?,?,?,?,?,?)",
                name, start.format(FMT), end.format(FMT),
                LocalDateTime.now().minusDays(1).format(FMT), start.minusMinutes(1).format(FMT),
                maxParticipants, status, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private long register(long activityId, long studentId, int status) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,?)",
                activityId, studentId, status);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?", Long.class,
                activityId, studentId);
    }

    /** 为学生导入一条覆盖目标日期全天的课程，制造真实课程冲突 */
    private void importFullDayCourse(long ownerId, long studentId, LocalDate date, String courseName) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update(
                "INSERT INTO sys_file(original_name, storage_name, storage_path, content_type, file_size, uploader_id) "
                        + "VALUES(?,?,?,?,0,?)",
                "p18.csv", "p18-" + s + ".csv", "test/p18-" + s + ".csv", "text/csv", ownerId);
        Long fileId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_file WHERE storage_name=?", Long.class, "p18-" + s + ".csv");
        fileIds.add(fileId);
        jdbcTemplate.update(
                "INSERT INTO schedule_import(student_id, file_id, import_status, total_count, success_count) "
                        + "VALUES(?,?,2,1,1)", studentId, fileId);
        Long importId = jdbcTemplate.queryForObject(
                "SELECT id FROM schedule_import WHERE student_id=? AND file_id=?", Long.class, studentId, fileId);
        jdbcTemplate.update(
                "INSERT INTO schedule_course(import_id, course_name, weekday, start_section, end_section, "
                        + "start_week, end_week, week_type, classroom) VALUES(?,?,?,1,12,1,60,0,'慈溪1-101')",
                importId, courseName, date.getDayOfWeek().getValue());
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p18post");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private ActivityPostponeDTO postponeDTO(LocalDateTime start, String reason) {
        return postponeDTO(start, start.plusHours(2), reason);
    }

    private ActivityPostponeDTO postponeDTO(LocalDateTime start, LocalDateTime end, String reason) {
        ActivityPostponeDTO dto = new ActivityPostponeDTO();
        dto.setStartTime(start);
        dto.setEndTime(end);
        dto.setReason(reason);
        return dto;
    }

    private LocalDateTime activityTime(long activityId, String column) {
        return jdbcTemplate.queryForObject(
                "SELECT " + column + " FROM activity WHERE id=?",
                (rs, rowNum) -> rs.getTimestamp(column).toLocalDateTime(), activityId);
    }

    private int registrationStatus(long activityId, long studentId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE activity_id=? AND student_id=?",
                Integer.class, activityId, studentId);
    }

    private String registrationCancelReason(long activityId, long studentId) {
        return jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM registration WHERE activity_id=? AND student_id=?",
                String.class, activityId, studentId);
    }

    /** 直接写入一条签到记录，用于模拟「实际参与」的报名 */
    private void signIn(long registrationId, long operatorId) {
        jdbcTemplate.update("INSERT INTO attendance(registration_id, operator_id) VALUES(?,?)",
                registrationId, operatorId);
    }

    private java.sql.Timestamp registrationConfirmTime(long activityId, long studentId) {
        return jdbcTemplate.queryForObject(
                "SELECT confirm_time FROM registration WHERE activity_id=? AND student_id=?",
                java.sql.Timestamp.class, activityId, studentId);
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

    private long noticeTotal(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=?", Long.class, userId);
    }

    private int noticeCharLength(long userId, String type) {
        return jdbcTemplate.queryForObject(
                "SELECT CHAR_LENGTH(content) FROM sys_notice WHERE user_id=? AND notice_type=? "
                        + "ORDER BY id DESC LIMIT 1",
                Integer.class, userId, type);
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_change_log WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='GRADE' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='CLASS' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='SKILL' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", sid);
            jdbcTemplate.update("DELETE FROM schedule_import WHERE student_id=?", sid);
        }
        for (long fid : fileIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE id=?", fid);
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
        fileIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 延期：无冲突 → 待确认 ----------

    @Test
    void 延期无冲突_有效报名转待确认_学生确认后恢复() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);
        LocalDateTime newStart = LocalDateTime.now().plusDays(20).withHour(9).withMinute(0).withSecond(0).withNano(0);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.postpone(activityId, postponeDTO(newStart, "主讲人时间调整"));

        assertEquals(2, registrationStatus(activityId, studentId), "无冲突报名应转为待确认");
        assertEquals(1L, noticeCount(studentUserId, "REGISTRATION_PENDING_CONFIRM"));
        assertEquals(1L, noticeTotal(studentUserId), "D5：延期每名学生只收到一条通知");
        assertEquals(2L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='POSTPONE'",
                Long.class, activityId), "开始/结束时间各应记录一条变更历史");

        setAuth(studentUserId, "STUDENT");
        registrationService.confirm(activityId);
        assertEquals(1, registrationStatus(activityId, studentId), "确认后恢复有效报名");
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT confirm_time FROM registration WHERE activity_id=? AND student_id=?",
                java.sql.Timestamp.class, activityId, studentId));
    }

    @Test
    void 学生未导入课表_延期不伪造冲突_报名转待确认() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", Long.class, studentId),
                "夹具前提：该学生没有课表");

        LocalDateTime newStart = LocalDateTime.now().plusDays(20).withHour(9).withMinute(0).withSecond(0).withNano(0);
        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.postpone(activityId, postponeDTO(newStart, "场地调整"));

        assertEquals(2, registrationStatus(activityId, studentId),
                "无课表时应按真实数据判定为无冲突，转待确认而不是伪造冲突自动取消");
        assertEquals(1L, noticeCount(studentUserId, "REGISTRATION_PENDING_CONFIRM"));
        assertEquals(0L, noticeCount(studentUserId, "REGISTRATION_AUTO_CANCELLED"));
    }

    @Test
    void 延期后待确认不占名额_确认时重新检查人数() {
        long ownerId = createUser();
        long userA = createUser();
        long userB = createUser();
        long studentA = createStudent(userA);
        long studentB = createStudent(userB);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 1);
        register(activityId, studentA, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.postpone(activityId,
                postponeDTO(LocalDateTime.now().plusDays(20), "延期"));
        assertEquals(2, registrationStatus(activityId, studentA), "原有效报名转待确认");
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND status=1", Long.class, activityId));

        setAuth(userB, "STUDENT");
        registrationService.register(activityId);
        assertEquals(1, registrationStatus(activityId, studentB), "待确认不占名额，其他学生可报名");

        setAuth(userA, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> registrationService.confirm(activityId));
        assertTrue(ex.getMessage().contains("人数已满"), "确认必须重新检查人数上限");
        assertEquals(2, registrationStatus(activityId, studentA), "确认失败应保持待确认");

        registrationService.cancel(activityId);
        assertEquals(0, registrationStatus(activityId, studentA), "取消待确认报名应释放记录");
        assertTrue(registrationCancelReason(activityId, studentA).contains("待确认"));
    }

    @Test
    void 延期课程冲突_自动取消并通知() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);

        LocalDateTime newStart = LocalDateTime.now().plusDays(20).withHour(10).withMinute(30)
                .withSecond(0).withNano(0);
        importFullDayCourse(ownerId, studentId, newStart.toLocalDate(), "数据库原理");

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.postpone(activityId, postponeDTO(newStart, "场地调整"));

        assertEquals(0, registrationStatus(activityId, studentId), "课程冲突应自动取消");
        assertTrue(registrationCancelReason(activityId, studentId).contains("课程"));
        assertEquals(1L, noticeCount(studentUserId, "REGISTRATION_AUTO_CANCELLED"));
        assertTrue(noticeContent(studentUserId, "REGISTRATION_AUTO_CANCELLED").contains("数据库原理"));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND student_id=?",
                Long.class, activityId, studentId), "自动取消必须保留原报名行，不得删除重建");

        setAuth(studentUserId, "STUDENT");
        BusinessException reRegister = assertThrows(BusinessException.class,
                () -> registrationService.register(activityId));
        assertTrue(reRegister.getMessage().contains("冲突"), "冲突仍存在时不得重新报名");
    }

    @Test
    void 延期与已报名活动冲突_自动取消() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        LocalDateTime newStart = LocalDateTime.now().plusDays(20).withHour(14).withMinute(0)
                .withSecond(0).withNano(0);
        long otherActivity = createActivity(ownerId, newStart.plusMinutes(30), 100);
        register(activityId, studentId, 1);
        register(otherActivity, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.postpone(activityId, postponeDTO(newStart, "时间调整"));

        assertEquals(0, registrationStatus(activityId, studentId), "与已报名活动冲突应自动取消");
        assertTrue(registrationCancelReason(activityId, studentId).contains("已报名活动"));
    }

    @Test
    void 重复延期_不重复翻转报名与通知() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.postpone(activityId, postponeDTO(LocalDateTime.now().plusDays(20), "第一次延期"));
        assertEquals(2, registrationStatus(activityId, studentId));
        assertEquals(1L, noticeCount(studentUserId, "REGISTRATION_PENDING_CONFIRM"));

        activityService.postpone(activityId, postponeDTO(LocalDateTime.now().plusDays(25), "第二次延期"));
        assertEquals(2, registrationStatus(activityId, studentId), "待确认报名不应被重复翻转");
        assertEquals(1L, noticeCount(studentUserId, "REGISTRATION_PENDING_CONFIRM"),
                "重复延期不得重复发送待确认通知");
        assertEquals(0L, noticeCount(studentUserId, "REGISTRATION_AUTO_CANCELLED"));
    }

    @Test
    void 再次延期转待确认_清除上一次确认时间() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.postpone(activityId, postponeDTO(LocalDateTime.now().plusDays(20), "第一次延期"));
        assertEquals(2, registrationStatus(activityId, studentId));

        setAuth(studentUserId, "STUDENT");
        registrationService.confirm(activityId);
        assertEquals(1, registrationStatus(activityId, studentId));
        assertNotNull(registrationConfirmTime(activityId, studentId), "确认后应记录确认时间");

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.postpone(activityId, postponeDTO(LocalDateTime.now().plusDays(25), "第二次延期"));

        assertEquals(2, registrationStatus(activityId, studentId), "第二次延期应再次转待确认");
        assertNull(registrationConfirmTime(activityId, studentId),
                "转为待确认后不得保留上一次的确认时间");
    }

    @Test
    void 已取消活动不再阻塞其他活动报名() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        LocalDateTime start = LocalDateTime.now().plusDays(10);
        long cancelledActivity = createActivity(ownerId, start, 100);
        long otherActivity = createActivity(ownerId, start.plusMinutes(30), 100);
        register(cancelledActivity, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityCancelDTO cancel = new ActivityCancelDTO();
        cancel.setCancelReason("场地被临时征用");
        activityService.cancel(cancelledActivity, cancel);

        setAuth(studentUserId, "STUDENT");
        assertDoesNotThrow(() -> registrationService.register(otherActivity),
                "已取消活动的历史报名（status=1）不得继续参与时间冲突判定");
        assertEquals(1, registrationStatus(otherActivity, studentId));
    }

    // ---------- D4：进行中活动的时间调整 ----------

    @Test
    void 进行中活动_修改开始时间被拒绝() {
        long ownerId = createUser();
        long studentId = createStudent(createUser());
        LocalDateTime start = LocalDateTime.now().minusHours(1).withNano(0);
        LocalDateTime end = start.plusHours(2);
        long activityId = createActivity(ownerId, ActivityStatus.IN_PROGRESS, start, end, 100);
        register(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.postpone(activityId,
                        postponeDTO(start.plusMinutes(30), end, "推迟开始")));

        assertTrue(ex.getMessage().contains("开始时间不可修改"), "实际：" + ex.getMessage());
        assertEquals(start, activityTime(activityId, "start_time"));
        assertEquals(end, activityTime(activityId, "end_time"));
        assertEquals(1, registrationStatus(activityId, studentId), "拒绝修改不得翻转报名状态");
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='POSTPONE'",
                Long.class, activityId), "拒绝修改不得写入变更历史");
    }

    @Test
    void 进行中活动_缩短结束时间被拒绝() {
        long ownerId = createUser();
        long studentId = createStudent(createUser());
        LocalDateTime start = LocalDateTime.now().minusHours(1).withNano(0);
        LocalDateTime end = start.plusHours(2);
        long activityId = createActivity(ownerId, ActivityStatus.IN_PROGRESS, start, end, 100);
        register(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.postpone(activityId,
                        postponeDTO(start, end.minusMinutes(30), "提前结束")));

        assertTrue(ex.getMessage().contains("结束时间只能延长"), "实际：" + ex.getMessage());
        assertEquals(start, activityTime(activityId, "start_time"));
        assertEquals(end, activityTime(activityId, "end_time"));
        assertEquals(1, registrationStatus(activityId, studentId));
    }

    @Test
    void 进行中活动_延长结束时间成功_有效报名转待确认() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        LocalDateTime start = LocalDateTime.now().minusHours(1).withNano(0);
        LocalDateTime end = start.plusHours(2);
        long activityId = createActivity(ownerId, ActivityStatus.IN_PROGRESS, start, end, 100);
        register(activityId, studentId, 1);
        LocalDateTime extended = end.plusHours(1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.postpone(activityId, postponeDTO(start, extended, "活动延长"));

        assertEquals(start, activityTime(activityId, "start_time"), "开始时间必须保持原值");
        assertEquals(extended, activityTime(activityId, "end_time"));
        assertEquals(2, registrationStatus(activityId, studentId),
                "时间调整后有效报名应转待确认");
        assertEquals(1L, noticeCount(studentUserId, "REGISTRATION_PENDING_CONFIRM"));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='POSTPONE' "
                        + "AND field_name='end_time'", Long.class, activityId));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='POSTPONE' "
                        + "AND field_name='start_time'", Long.class, activityId),
                "开始时间未变化时不得记录变更历史");
    }

    @Test
    void 已到开始时间但状态仍为已发布_修改开始时间同样被拒绝() {
        long ownerId = createUser();
        LocalDateTime start = LocalDateTime.now().minusHours(1).withNano(0);
        LocalDateTime end = start.plusHours(2);
        // 定时任务尚未把状态改为 3，但开始时间已到：不能借状态延迟窗口修改开始时间
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED, start, end, 100);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.postpone(activityId,
                        postponeDTO(start.plusMinutes(30), end, "推迟开始")));
        assertTrue(ex.getMessage().contains("开始时间不可修改"), "实际：" + ex.getMessage());
        assertEquals(start, activityTime(activityId, "start_time"));
    }

    @Test
    void 已发布活动_仍可修改开始时间() {
        long ownerId = createUser();
        long studentId = createStudent(createUser());
        LocalDateTime start = LocalDateTime.now().plusDays(10).withNano(0);
        long activityId = createActivity(ownerId, ActivityStatus.PUBLISHED, start, start.plusHours(2), 100);
        register(activityId, studentId, 1);
        LocalDateTime newStart = start.plusDays(5);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertDoesNotThrow(() -> activityService.postpone(activityId,
                postponeDTO(newStart, newStart.plusHours(2), "与考试错开")));

        assertEquals(newStart, activityTime(activityId, "start_time"),
                "未开始的活动不受进行中时间规则限制");
        assertEquals(2, registrationStatus(activityId, studentId));
    }

    @Test
    void 进行中活动_延长结束时间不得翻转已签到报名() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        LocalDateTime start = LocalDateTime.now().minusHours(1).withNano(0);
        LocalDateTime end = start.plusHours(2);
        long activityId = createActivity(ownerId, ActivityStatus.IN_PROGRESS, start, end, 100);
        long registrationId = register(activityId, studentId, 1);
        signIn(registrationId, ownerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.postpone(activityId, postponeDTO(start, end.plusHours(2), "活动延长"));

        assertEquals(1, registrationStatus(activityId, studentId),
                "已签到是实际参与记录，不得因时间调整被回退为待确认");
        assertEquals(0L, noticeCount(studentUserId, "REGISTRATION_PENDING_CONFIRM"));
        assertEquals(0L, noticeCount(studentUserId, "REGISTRATION_AUTO_CANCELLED"));
        assertEquals(0L, noticeCount(studentUserId, "ACTIVITY_CHANGED"),
                "延期接口不发送关键信息变更通知；已签到报名状态不变，不应产生状态通知");
        assertEquals(0L, noticeTotal(studentUserId),
                "D5：同一业务操作每名学生最多一条通知，已签到学生本条业务操作无需通知");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, registrationId),
                "签到撤销仍须走负责人显式撤销流程");
    }

    @Test
    void 进行中活动关键信息变更_修改开始时间被拒绝() {
        long ownerId = createUser();
        LocalDateTime start = LocalDateTime.now().minusHours(1).withNano(0);
        long activityId = createActivity(ownerId, ActivityStatus.IN_PROGRESS, start, start.plusHours(2), 100);

        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setStartTime(start.plusMinutes(30));
        dto.setEndTime(start.plusHours(3));
        dto.setReason("调整开始时间");

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.changeKeyInfo(activityId, dto));
        assertTrue(ex.getMessage().contains("开始时间不可修改"), "实际：" + ex.getMessage());
        assertEquals(start, activityTime(activityId, "start_time"));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=?", Long.class, activityId));
    }

    @Test
    void 延长结束时间同时降低人数上限_按变更前有效报名拒绝并整体回滚() {
        long ownerId = createUser();
        long studentA = createStudent(createUser());
        long studentB = createStudent(createUser());
        LocalDateTime start = LocalDateTime.now().minusHours(1).withNano(0);
        LocalDateTime end = start.plusHours(2);
        long activityId = createActivity(ownerId, ActivityStatus.IN_PROGRESS, start, end, 100);
        register(activityId, studentA, 1);
        register(activityId, studentB, 1);

        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setEndTime(end.plusHours(1));
        dto.setMaxParticipants(1);
        dto.setReason("延长结束并缩小规模");

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.changeKeyInfo(activityId, dto),
                "时间调整把有效报名转待确认后，人数上限校验仍必须按变更前有效报名计算");
        assertTrue(ex.getMessage().contains("不能小于当前有效报名人数"), "实际：" + ex.getMessage());

        assertEquals(end, activityTime(activityId, "end_time"), "失败后结束时间必须回滚");
        assertEquals(1, registrationStatus(activityId, studentA), "失败后报名不得停留在待确认");
        assertEquals(1, registrationStatus(activityId, studentB), "失败后报名不得停留在待确认");
        assertEquals(100, jdbcTemplate.queryForObject(
                "SELECT max_participants FROM activity WHERE id=?", Integer.class, activityId));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=?", Long.class, activityId),
                "变更历史必须整体回滚");
    }

    // ---------- 关键信息变更 ----------

    @Test
    void 变更地点_记录历史并通知已报名学生() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);

        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setLocation("新校区 2-305");
        dto.setReason("原教室设备故障");

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.changeKeyInfo(activityId, dto);

        assertEquals("新校区 2-305", jdbcTemplate.queryForObject(
                "SELECT location FROM activity WHERE id=?", String.class, activityId));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='KEY_CHANGE' "
                        + "AND field_name='location'", Long.class, activityId));
        assertEquals(1L, noticeCount(studentUserId, "ACTIVITY_CHANGED"));
        assertTrue(noticeContent(studentUserId, "ACTIVITY_CHANGED").contains("新校区 2-305"));
        assertEquals(1, registrationStatus(activityId, studentId),
                "仅地点变更不得迁移报名状态");
        assertEquals(0L, noticeCount(studentUserId, "REGISTRATION_PENDING_CONFIRM"),
                "仅地点变更不得发送待确认通知");
        assertEquals(0L, noticeCount(studentUserId, "REGISTRATION_AUTO_CANCELLED"),
                "仅地点变更不得自动取消报名");
    }

    @Test
    void 人数上限低于有效报名人数_拒绝() {
        long ownerId = createUser();
        long studentA = createStudent(createUser());
        long studentB = createStudent(createUser());
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentA, 1);
        register(activityId, studentB, 1);

        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setMaxParticipants(1);
        dto.setReason("场地缩小");

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.changeKeyInfo(activityId, dto));
        assertTrue(ex.getMessage().contains("不能小于当前有效报名人数"));
        assertEquals(100, jdbcTemplate.queryForObject(
                "SELECT max_participants FROM activity WHERE id=?", Integer.class, activityId));
    }

    @Test
    void 条件收紧导致已报名学生失去资格_拒绝且回滚() {
        long ownerId = createUser();
        long studentId = createStudent(createUser());
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);
        Long myMajor = jdbcTemplate.queryForObject(
                "SELECT g.major_id FROM student_class c INNER JOIN grade g ON g.id=c.grade_id WHERE c.id=3",
                Long.class);
        Long otherMajor = jdbcTemplate.queryForObject(
                "SELECT id FROM major WHERE id<>? ORDER BY id LIMIT 1", Long.class, myMajor);

        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setMajorIds(List.of(otherMajor));
        dto.setReason("缩小报名范围");

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.changeKeyInfo(activityId, dto));
        assertTrue(ex.getMessage().contains("不再符合条件"));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?",
                Long.class, activityId), "条件变更失败必须整体回滚");
    }

    @Test
    void 原样回传报名条件_不误判条件变更且不阻断地点变更() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);
        Long skillTagId = jdbcTemplate.queryForObject(
                "SELECT id FROM tag WHERE tag_type=2 ORDER BY id LIMIT 1", Long.class);
        // 夹具：活动已有技能条件，且该学生不满足；用于证明“条件原样回传”不应触发复核
        jdbcTemplate.update("INSERT INTO activity_requirement(activity_id, tag_id) VALUES(?,?)",
                activityId, skillTagId);

        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setLocation("新校区 3-101");
        dto.setSkillIds(List.of(skillTagId));
        dto.setReason("教室调整");

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertDoesNotThrow(() -> activityService.changeKeyInfo(activityId, dto),
                "条件列表内容未变化时不得因条件收紧校验被拒绝");

        assertEquals("新校区 3-101", jdbcTemplate.queryForObject(
                "SELECT location FROM activity WHERE id=?", String.class, activityId));
        assertEquals(1, registrationStatus(activityId, studentId), "报名状态不得变化");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_requirement WHERE requirement_type='SKILL' AND activity_id=?",
                Long.class, activityId), "条件记录应保持不变");
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='KEY_CHANGE' "
                        + "AND field_name='skill_condition'", Long.class, activityId),
                "条件未变化不得写入条件变更历史");
        String content = noticeContent(studentUserId, "ACTIVITY_CHANGED");
        assertTrue(content.contains("新校区 3-101"));
        assertFalse(content.contains("报名条件已调整"),
                "条件未变化时通知摘要不得谎称报名条件已调整");
    }

    @Test
    void 时间与条件同时变更_条件校验失败时时间报名历史通知整体回滚() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);
        LocalDateTime oldStart = jdbcTemplate.queryForObject(
                "SELECT start_time FROM activity WHERE id=?",
                (rs, rowNum) -> rs.getTimestamp("start_time").toLocalDateTime(), activityId);
        LocalDateTime oldEnd = jdbcTemplate.queryForObject(
                "SELECT end_time FROM activity WHERE id=?",
                (rs, rowNum) -> rs.getTimestamp("end_time").toLocalDateTime(), activityId);
        Long myMajor = jdbcTemplate.queryForObject(
                "SELECT g.major_id FROM student_class c INNER JOIN grade g ON g.id=c.grade_id WHERE c.id=3",
                Long.class);
        Long otherMajor = jdbcTemplate.queryForObject(
                "SELECT id FROM major WHERE id<>? ORDER BY id LIMIT 1", Long.class, myMajor);

        LocalDateTime newStart = LocalDateTime.now().plusDays(20).withHour(9)
                .withMinute(0).withSecond(0).withNano(0);
        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setStartTime(newStart);
        dto.setEndTime(newStart.plusHours(2));
        dto.setMajorIds(List.of(otherMajor));
        dto.setReason("时间与报名范围同时调整");

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.changeKeyInfo(activityId, dto),
                "时间调整后再做条件收紧，仍必须校验变更前的有效报名");
        assertTrue(ex.getMessage().contains("不再符合条件"));

        assertEquals(oldStart, jdbcTemplate.queryForObject(
                "SELECT start_time FROM activity WHERE id=?",
                (rs, rowNum) -> rs.getTimestamp("start_time").toLocalDateTime(), activityId),
                "失败后活动开始时间必须回滚");
        assertEquals(oldEnd, jdbcTemplate.queryForObject(
                "SELECT end_time FROM activity WHERE id=?",
                (rs, rowNum) -> rs.getTimestamp("end_time").toLocalDateTime(), activityId),
                "失败后活动结束时间必须回滚");
        assertEquals(1, registrationStatus(activityId, studentId),
                "失败后报名不得停留在待确认");
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?",
                Long.class, activityId), "条件写入必须回滚");
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=?",
                Long.class, activityId), "变更历史必须整体回滚");
        assertEquals(0L, noticeCount(studentUserId, "REGISTRATION_PENDING_CONFIRM"));
        assertEquals(0L, noticeCount(studentUserId, "REGISTRATION_AUTO_CANCELLED"));
        assertEquals(0L, noticeCount(studentUserId, "ACTIVITY_CHANGED"),
                "事务回滚后不得投递任何通知");
    }

    @Test
    void 时间变更导致已报名学生课程冲突_按延期规则自动取消并通知() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);

        LocalDateTime newStart = LocalDateTime.now().plusDays(20).withHour(10).withMinute(30)
                .withSecond(0).withNano(0);
        importFullDayCourse(ownerId, studentId, newStart.toLocalDate(), "操作系统");

        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setStartTime(newStart);
        dto.setEndTime(newStart.plusHours(2));
        dto.setReason("时间调整");

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.changeKeyInfo(activityId, dto);

        assertEquals(0, registrationStatus(activityId, studentId),
                "关键信息变更中的时间调整必须与延期共用冲突处理逻辑");
        assertTrue(registrationCancelReason(activityId, studentId).contains("课程"));
        assertEquals(1L, noticeCount(studentUserId, "REGISTRATION_AUTO_CANCELLED"));
        assertEquals(0L, noticeCount(studentUserId, "ACTIVITY_CHANGED"),
                "D5：自动取消通知已包含时间调整信息，不得再发第二条关键信息变更通知");
        assertEquals(1L, noticeTotal(studentUserId), "D5：同一业务操作每名学生最多一条通知");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM registration WHERE activity_id=? AND student_id=?",
                Long.class, activityId, studentId), "自动取消必须保留原报名行");
        assertEquals(2L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='KEY_CHANGE'",
                Long.class, activityId), "开始/结束时间各一条历史");
    }

    @Test
    void 时间变更无冲突_报名转待确认并通知() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);

        LocalDateTime newStart = LocalDateTime.now().plusDays(30).withHour(15).withMinute(0)
                .withSecond(0).withNano(0);
        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setStartTime(newStart);
        dto.setEndTime(newStart.plusHours(2));
        dto.setReason("与讲座时间错开");

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.changeKeyInfo(activityId, dto);

        assertEquals(newStart, jdbcTemplate.queryForObject(
                "SELECT start_time FROM activity WHERE id=?",
                (rs, rowNum) -> rs.getTimestamp("start_time").toLocalDateTime(), activityId));
        assertEquals(2, registrationStatus(activityId, studentId),
                "时间调整与延期共用同一逻辑：无冲突报名应转待确认");
        assertEquals(1L, noticeCount(studentUserId, "REGISTRATION_PENDING_CONFIRM"));
        assertEquals(0L, noticeCount(studentUserId, "ACTIVITY_CHANGED"),
                "D5：转待确认通知已包含时间调整信息，不得再发第二条关键信息变更通知");
        assertEquals(1L, noticeTotal(studentUserId), "D5：同一业务操作每名学生最多一条通知");
        assertTrue(noticeContent(studentUserId, "REGISTRATION_PENDING_CONFIRM")
                .contains("与讲座时间错开"));
        assertEquals(2L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='KEY_CHANGE'",
                Long.class, activityId), "开始/结束时间各一条历史");

        // 学生确认后恢复有效报名，确认时间落库
        setAuth(studentUserId, "STUDENT");
        registrationService.confirm(activityId);
        assertEquals(1, registrationStatus(activityId, studentId));
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT confirm_time FROM registration WHERE activity_id=? AND student_id=?",
                java.sql.Timestamp.class, activityId, studentId));
    }

    @Test
    void 时间与地点同时变更_转待确认学生只收到一条合并通知() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);

        LocalDateTime newStart = LocalDateTime.now().plusDays(30).withHour(15).withMinute(0)
                .withSecond(0).withNano(0);
        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setStartTime(newStart);
        dto.setEndTime(newStart.plusHours(2));
        dto.setLocation("新校区 4-201");
        dto.setReason("时间与地点同时调整");

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.changeKeyInfo(activityId, dto);

        assertEquals(2, registrationStatus(activityId, studentId));
        assertEquals(1L, noticeTotal(studentUserId), "D5：同一业务操作每名学生最多一条通知");
        assertEquals(1L, noticeCount(studentUserId, "REGISTRATION_PENDING_CONFIRM"));
        assertEquals(0L, noticeCount(studentUserId, "ACTIVITY_CHANGED"));
        String content = noticeContent(studentUserId, "REGISTRATION_PENDING_CONFIRM");
        assertTrue(content.contains("新校区 4-201"), "合并通知必须包含地点变更，实际：" + content);
        assertTrue(content.contains("待确认"), "实际：" + content);
        assertTrue(content.contains("时间与地点同时调整"), "实际：" + content);
    }

    @Test
    void 时间与地点同时变更_课程冲突自动取消学生只收到一条合并通知() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);

        LocalDateTime newStart = LocalDateTime.now().plusDays(30).withHour(10).withMinute(30)
                .withSecond(0).withNano(0);
        importFullDayCourse(ownerId, studentId, newStart.toLocalDate(), "计算机网络");
        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setStartTime(newStart);
        dto.setEndTime(newStart.plusHours(2));
        dto.setLocation("新校区 5-301");
        dto.setReason("时间与地点同时调整");

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.changeKeyInfo(activityId, dto);

        assertEquals(0, registrationStatus(activityId, studentId));
        assertEquals(1L, noticeTotal(studentUserId), "D5：同一业务操作每名学生最多一条通知");
        assertEquals(1L, noticeCount(studentUserId, "REGISTRATION_AUTO_CANCELLED"));
        assertEquals(0L, noticeCount(studentUserId, "ACTIVITY_CHANGED"));
        String content = noticeContent(studentUserId, "REGISTRATION_AUTO_CANCELLED");
        assertTrue(content.contains("计算机网络"), "实际：" + content);
        assertTrue(content.contains("新校区 5-301"), "合并通知必须包含地点变更，实际：" + content);
    }

    @Test
    void 时间变更_原有效与原本待确认学生各只收到一条通知() {
        long ownerId = createUser();
        long validUserId = createUser();
        long pendingUserId = createUser();
        long validStudentId = createStudent(validUserId);
        long pendingStudentId = createStudent(pendingUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, validStudentId, 1);
        register(activityId, pendingStudentId, 2);

        LocalDateTime newStart = LocalDateTime.now().plusDays(30).withHour(14).withMinute(0)
                .withSecond(0).withNano(0);
        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setStartTime(newStart);
        dto.setEndTime(newStart.plusHours(2));
        dto.setReason("统一调整时间");

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.changeKeyInfo(activityId, dto);

        assertEquals(2, registrationStatus(activityId, validStudentId));
        assertEquals(2, registrationStatus(activityId, pendingStudentId));
        assertEquals(1L, noticeTotal(validUserId),
                "原有效报名学生只收到一条转待确认通知");
        assertEquals(1L, noticeCount(validUserId, "REGISTRATION_PENDING_CONFIRM"));
        assertEquals(0L, noticeCount(validUserId, "ACTIVITY_CHANGED"));
        assertEquals(1L, noticeTotal(pendingUserId),
                "原本待确认学生只收到一条关键信息变更通知");
        assertEquals(1L, noticeCount(pendingUserId, "ACTIVITY_CHANGED"));
        assertEquals(0L, noticeCount(pendingUserId, "REGISTRATION_PENDING_CONFIRM"));
    }

    @Test
    void 时间地点人数与长原因同时变更_合并通知超长仍只一条且安全截断() {
        long ownerId = createUser();
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, studentId, 1);

        String longName = "长".repeat(200);
        jdbcTemplate.update("UPDATE activity SET activity_name=? WHERE id=?", longName, activityId);

        LocalDateTime newStart = LocalDateTime.now().plusDays(30).withHour(15).withMinute(0)
                .withSecond(0).withNano(0);
        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setStartTime(newStart);
        dto.setEndTime(newStart.plusHours(2));
        dto.setLocation("地".repeat(200));
        dto.setMaxParticipants(200);
        dto.setReason("因".repeat(500));

        setAuth(ownerId, "ACTIVITY_OWNER");
        activityService.changeKeyInfo(activityId, dto);

        assertEquals(1L, noticeTotal(studentUserId), "D5：合并后仍只能有一条通知");
        assertEquals(1L, noticeCount(studentUserId, "REGISTRATION_PENDING_CONFIRM"));
        assertEquals(0L, noticeCount(studentUserId, "ACTIVITY_CHANGED"));
        assertEquals(990, noticeCharLength(studentUserId, "REGISTRATION_PENDING_CONFIRM"),
                "合并正文必须经过统一长度保护");
        String content = noticeContent(studentUserId, "REGISTRATION_PENDING_CONFIRM");
        assertTrue(content.startsWith("活动《" + longName + "》"), "应保留正文开头的活动信息");
        assertTrue(content.endsWith("…"), "超长正文应带截断标记");
    }

    // ---------- 名单统计 ----------

    @Test
    void 报名名单统计_有效待确认已取消分别计数() {
        long ownerId = createUser();
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);
        register(activityId, createStudent(createUser()), 1);
        register(activityId, createStudent(createUser()), 1);
        register(activityId, createStudent(createUser()), 2);
        register(activityId, createStudent(createUser()), 0);

        setAuth(ownerId, "ACTIVITY_OWNER");
        RegistrationStatsVO stats = registrationService.stats(activityId);
        assertEquals(4, stats.getTotal());
        assertEquals(2, stats.getRegistered());
        assertEquals(1, stats.getPending());
        assertEquals(1, stats.getCancelled());
    }

    @Test
    void 未提供任何变更_拒绝() {
        long ownerId = createUser();
        long activityId = createActivity(ownerId, LocalDateTime.now().plusDays(10), 100);

        ActivityKeyChangeDTO dto = new ActivityKeyChangeDTO();
        dto.setReason("无实际变更");

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.changeKeyInfo(activityId, dto));
        assertEquals("未检测到关键信息变更", ex.getMessage());
    }
}
