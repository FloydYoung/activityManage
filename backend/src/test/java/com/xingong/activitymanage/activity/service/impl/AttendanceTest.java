package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.service.AttendanceService;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.activity.vo.AttendanceCandidateVO;
import com.xingong.activitymanage.activity.vo.AttendanceStatsVO;
import com.xingong.activitymanage.activity.vo.MyAttendanceVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 10 签到模块测试。
 *
 * <p>Phase 12 (D1=B)：签到模式改为「负责人/管理员代签到」，学生端仅可查询本人签到状态，
 * 故本类所有签到动作由活动 creator（或 ADMIN）调用 manualSignIn 触发。</p>
 */
@SpringBootTest
class AttendanceTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private AttendanceService attendanceService;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> registrationIds = new ArrayList<>();

    // ---------- 数据准备 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p10u" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P10测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        String no = "P10" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)", userId, no);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private long createActivity(int status, String start, String end, long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P10活动" + s;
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

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p10");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private String inProgressStart() {
        return LocalDateTime.now().minusDays(1).format(FMT);
    }

    private String inProgressEnd() {
        return LocalDateTime.now().plusDays(1).format(FMT);
    }

    // ---------- 清理 ----------

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM evaluation WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_change_log WHERE activity_id=?", aid);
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

    // ---------- 代签到场景（D1=B：负责人操作） ----------

    @Test
    void 负责人代签到() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, registrationId);
        assertEquals(1L, count, "签到记录应存在");
        Long operatorId = jdbcTemplate.queryForObject(
                "SELECT operator_id FROM attendance WHERE registration_id=?", Long.class, registrationId);
        assertEquals(ownerId, operatorId, "签到操作人应为负责人");
    }

    @Test
    void admin代签到() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);
        long adminId = createUser();

        setAuth(adminId, "ADMIN");
        attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, registrationId);
        assertEquals(1L, count);
    }

    @Test
    void 重复签到() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> attendanceService.manualSignIn(activityId, registrationId, "现场核实到场"));
        assertEquals("该学生已签到", ex.getMessage());
        AttendanceStatsVO stats = attendanceService.stats(activityId);
        assertEquals(1, stats.getSigned(), "重复签到不能重复计数");
    }

    @Test
    void 非负责人代签到失败() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), otherOwnerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertThrows(BusinessException.class, () -> attendanceService.manualSignIn(activityId, registrationId, "现场核实到场"));
    }

    @Test
    void 学生代签到失败() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(studentUserId, "STUDENT");
        assertThrows(BusinessException.class, () -> attendanceService.manualSignIn(activityId, registrationId, "现场核实到场"));
    }

    @Test
    void 报名记录不存在() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> attendanceService.manualSignIn(activityId, -1L, "现场核实到场"));
        assertEquals("报名记录不存在", ex.getMessage());
    }

    @Test
    void 跨活动报名记录失败() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long otherActivityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long otherRegistrationId = createRegistration(otherActivityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> attendanceService.manualSignIn(activityId, otherRegistrationId, "现场核实到场"));
        assertEquals("报名记录不存在", ex.getMessage());
    }

    @Test
    void 取消报名签到() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 0);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> attendanceService.manualSignIn(activityId, registrationId, "现场核实到场"));
        assertEquals("该学生报名已取消，无法签到", ex.getMessage());
    }

    @Test
    void 活动未开始签到() {
        long ownerId = createUser();
        String start = LocalDateTime.now().plusDays(10).format(FMT);
        String end = LocalDateTime.now().plusDays(11).format(FMT);
        long activityId = createActivity(2, start, end, ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> attendanceService.manualSignIn(activityId, registrationId, "现场核实到场"));
        assertEquals("活动尚未开始，无法签到", ex.getMessage());
    }

    @Test
    void 活动已结束_允许补签() {
        long ownerId = createUser();
        String start = LocalDateTime.now().minusDays(3).format(FMT);
        String end = LocalDateTime.now().minusDays(2).format(FMT);
        long activityId = createActivity(2, start, end, ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, registrationId);
        assertEquals(1L, count, "活动结束后应允许负责人补签");
    }

    @Test
    void 活动归档签到_拒绝() {
        long ownerId = createUser();
        String start = LocalDateTime.now().minusDays(3).format(FMT);
        String end = LocalDateTime.now().minusDays(2).format(FMT);
        long activityId = createActivity(6, start, end, ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> attendanceService.manualSignIn(activityId, registrationId, "现场核实到场"));
        assertEquals("当前活动暂不可签到", ex.getMessage());
    }

    @Test
    void 待确认报名签到_拒绝() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 2);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> attendanceService.manualSignIn(activityId, registrationId, "现场核实到场"));
        assertEquals("该学生报名待确认，无法签到", ex.getMessage());
    }

    @Test
    void 撤销签到_删除记录并写入变更日志() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");
        attendanceService.revokeSignIn(activityId, registrationId, "学生本人未到场，误签");

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, registrationId);
        assertEquals(0L, count, "撤销后签到记录应删除");
        Long logs = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_change_log WHERE activity_id=? AND change_type='ATTENDANCE_CORRECTION'",
                Long.class, activityId);
        assertEquals(1L, logs, "撤销签到必须记录操作日志");
    }

    @Test
    void 已签到报名_学生不可直接取消() {
        long ownerId = createUser();
        long activityId = createActivity(3, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");

        setAuth(studentUserId, "STUDENT");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> registrationService.cancel(activityId));
        assertTrue(ex.getMessage().contains("已签到"));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT status FROM registration WHERE id=?", Integer.class, registrationId),
                "取消失败后报名必须仍为已报名");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, registrationId),
                "取消失败不得删除签到记录");
    }

    @Test
    void 撤销签到原因为空_拒绝且保留签到() {
        long ownerId = createUser();
        long activityId = createActivity(3, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> attendanceService.revokeSignIn(activityId, registrationId, "   "));
        assertEquals("撤销签到原因不能为空", ex.getMessage());
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance WHERE registration_id=?", Long.class, registrationId),
                "撤销失败后签到记录必须保留");
    }

    @Test
    void 活动取消签到() {
        long ownerId = createUser();
        long activityId = createActivity(5, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> attendanceService.manualSignIn(activityId, registrationId, "现场核实到场"));
        assertEquals("当前活动暂不可签到", ex.getMessage());
    }

    @Test
    void 草稿活动签到() {
        long ownerId = createUser();
        long activityId = createActivity(0, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> attendanceService.manualSignIn(activityId, registrationId, "现场核实到场"));
        assertEquals("当前活动暂不可签到", ex.getMessage());
    }

    @Test
    void 本人签到查询() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");

        setAuth(studentUserId, "STUDENT");
        MyAttendanceVO vo = attendanceService.getMy(activityId);
        assertTrue(vo.getSigned(), "应已签到");
        assertNotNull(vo.getCheckTime(), "应有签到时间");
    }

    // ---------- 代签到候选人列表 ----------

    @Test
    void 候选人为全部已报名学生() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId1 = createUser();
        long studentId1 = createStudent(studentUserId1);
        long studentUserId2 = createUser();
        long studentId2 = createStudent(studentUserId2);
        createRegistration(activityId, studentId1, 1);
        createRegistration(activityId, studentId2, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        List<AttendanceCandidateVO> candidates = attendanceService.listCandidates(activityId, null);
        assertEquals(2, candidates.size(), "应返回 2 名已报名学生");
        assertTrue(candidates.stream().noneMatch(AttendanceCandidateVO::getSigned), "初始均未签到");
    }

    @Test
    void 候选人已签到标记() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        long registrationId = createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        attendanceService.manualSignIn(activityId, registrationId, "现场核实到场");

        List<AttendanceCandidateVO> candidates = attendanceService.listCandidates(activityId, null);
        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).getSigned(), "应标记为已签到");
        assertNotNull(candidates.get(0).getCheckTime());
    }

    @Test
    void 候选人关键字搜索() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 1);
        String studentNo = jdbcTemplate.queryForObject(
                "SELECT student_no FROM student WHERE id=?", String.class, studentId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertEquals(1, attendanceService.listCandidates(activityId, studentNo).size(), "学号精确搜索应命中");
        assertEquals(1, attendanceService.listCandidates(activityId, "P10").size(), "学号前缀搜索应命中");
        assertEquals(0, attendanceService.listCandidates(activityId, "ZZZ不存在").size(), "无匹配应返回空");
    }

    @Test
    void 候选人排除已取消报名() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId1 = createUser();
        long studentId1 = createStudent(studentUserId1);
        long studentUserId2 = createUser();
        long studentId2 = createStudent(studentUserId2);
        createRegistration(activityId, studentId1, 1);
        createRegistration(activityId, studentId2, 0);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertEquals(1, attendanceService.listCandidates(activityId, null).size(), "已取消报名的学生不应出现");
    }

    @Test
    void 非负责人查看候选人失败() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), otherOwnerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertThrows(BusinessException.class, () -> attendanceService.listCandidates(activityId, null));
    }

    // ---------- 签到名单权限 ----------

    @Test
    void owner查看自己活动签到() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        com.xingong.activitymanage.activity.dto.AttendanceQuery query =
                new com.xingong.activitymanage.activity.dto.AttendanceQuery();
        query.setActivityId(activityId);
        PageResult<?> page = attendanceService.page(query);
        assertEquals(0, page.getTotal());
    }

    @Test
    void owner查看别人活动失败() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), otherOwnerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        com.xingong.activitymanage.activity.dto.AttendanceQuery query =
                new com.xingong.activitymanage.activity.dto.AttendanceQuery();
        query.setActivityId(activityId);
        assertThrows(BusinessException.class, () -> attendanceService.page(query));
    }

    @Test
    void admin查看任意活动() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long adminId = createUser();

        setAuth(adminId, "ADMIN");
        com.xingong.activitymanage.activity.dto.AttendanceQuery query =
                new com.xingong.activitymanage.activity.dto.AttendanceQuery();
        query.setActivityId(activityId);
        PageResult<?> page = attendanceService.page(query);
        assertEquals(0, page.getTotal());
    }

    @Test
    void 学生查看签到名单失败() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        createStudent(studentUserId);

        setAuth(studentUserId, "STUDENT");
        com.xingong.activitymanage.activity.dto.AttendanceQuery query =
                new com.xingong.activitymanage.activity.dto.AttendanceQuery();
        query.setActivityId(activityId);
        assertThrows(BusinessException.class, () -> attendanceService.page(query));
    }

    @Test
    void 签到统计() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long studentUserId = createUser();
        long studentId = createStudent(studentUserId);
        createRegistration(activityId, studentId, 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        AttendanceStatsVO stats = attendanceService.stats(activityId);
        assertEquals(1, stats.getRegistered(), "有效报名人数");
        assertEquals(0, stats.getSigned(), "已签到人数");
        assertEquals(1, stats.getUnsigned(), "未签到人数");
        assertEquals("0.0", stats.getRate().toPlainString(), "全部未签到签到率为 0");
    }

    @Test
    void 签到统计_全部签到_签到率100() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long r1 = createRegistration(activityId, createStudent(createUser()), 1);
        long r2 = createRegistration(activityId, createStudent(createUser()), 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        attendanceService.manualSignIn(activityId, r1, "现场核实到场");
        attendanceService.manualSignIn(activityId, r2, "现场核实到场");

        AttendanceStatsVO stats = attendanceService.stats(activityId);
        assertEquals(2, stats.getRegistered());
        assertEquals(2, stats.getSigned());
        assertEquals(0, stats.getUnsigned());
        assertEquals("100.0", stats.getRate().toPlainString());
    }

    @Test
    void 签到统计_部分签到_签到率保留一位小数() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long r1 = createRegistration(activityId, createStudent(createUser()), 1);
        createRegistration(activityId, createStudent(createUser()), 1);
        createRegistration(activityId, createStudent(createUser()), 1);

        setAuth(ownerId, "ACTIVITY_OWNER");
        attendanceService.manualSignIn(activityId, r1, "现场核实到场");

        AttendanceStatsVO stats = attendanceService.stats(activityId);
        assertEquals(3, stats.getRegistered());
        assertEquals(1, stats.getSigned());
        assertEquals(2, stats.getUnsigned());
        assertEquals("33.3", stats.getRate().toPlainString());
    }

    @Test
    void 签到统计_零有效报名_不出现除零且排除已取消报名() {
        long ownerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);
        long cancelledRegistrationId = createRegistration(activityId, createStudent(createUser()), 0);
        // 历史异常数据：已取消报名仍残留签到记录。统计必须按有效报名口径排除。
        jdbcTemplate.update("INSERT INTO attendance(registration_id, check_time, operator_id) VALUES(?, NOW(), ?)",
                cancelledRegistrationId, ownerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        AttendanceStatsVO stats = attendanceService.stats(activityId);
        assertEquals(0, stats.getRegistered());
        assertEquals(0, stats.getSigned());
        assertEquals(0, stats.getUnsigned());
        assertEquals("0.0", stats.getRate().toPlainString());
    }

    @Test
    void 签到统计_仅负责人或管理员可查看() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(2, inProgressStart(), inProgressEnd(), ownerId);

        setAuth(otherOwnerId, "ACTIVITY_OWNER");
        assertThrows(BusinessException.class, () -> attendanceService.stats(activityId));

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertNotNull(attendanceService.stats(activityId));

        setAuth(1L, "ADMIN");
        assertNotNull(attendanceService.stats(activityId));
    }
}
