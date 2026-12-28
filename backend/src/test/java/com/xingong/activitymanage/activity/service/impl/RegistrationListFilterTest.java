package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.activity.vo.RegistrationVO;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 报名名单查询增强：关键字/报名状态/签到状态、LEFT JOIN、分页计数、导出与权限。
 */
@SpringBootTest
class RegistrationListFilterTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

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
        String majorName = "报名筛选专业" + s;
        String gradeName = "报名筛选年级" + s;
        String className = "报名筛选班级" + s;
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "rgf" + s, majorName);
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

    private long createStudent(long classId, String realName, String studentNo) {
        int s = SEQ.incrementAndGet();
        String username = "rgfstu" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", realName);
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(userId);
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,?)",
                userId, studentNo, classId);
        Long studentId = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(studentId);
        return studentId;
    }

    private long createActivity(long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "报名筛选活动" + s;
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'报名筛选测试','测试地点','2026-12-31 09:00:00','2026-12-31 11:00:00',"
                        + "'2026-12-30 18:00:00',50,2,?)",
                name, creatorId);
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
        loginUser.setUsername("registration-filter");
        loginUser.setRoles(List.of(role));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    @AfterEach
    void cleanup() {
        for (Long registrationId : registrationIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id=?", registrationId);
            jdbcTemplate.update("DELETE FROM evaluation WHERE registration_id=?", registrationId);
        }
        for (Long activityId : activityIds) {
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", activityId);
        }
        for (Long studentId : studentIds) {
            jdbcTemplate.update("DELETE FROM student WHERE id=?", studentId);
        }
        for (Long userId : userIds) {
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", userId);
        }
        for (Long activityId : activityIds) {
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", activityId);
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

    private RegistrationQuery query(Long activityId) {
        RegistrationQuery q = new RegistrationQuery();
        q.setActivityId(activityId);
        q.setPageNum(1);
        q.setPageSize(20);
        return q;
    }

    @Test
    void 无筛选返回全部报名且签到信息来自签到表() {
        long classId = createOrg();
        long studentA = createStudent(classId, "筛选学生甲", "RGF-A");
        long studentB = createStudent(classId, "筛选学生乙", "RGF-B");
        long studentC = createStudent(classId, "筛选学生丙", "RGF-C");
        long studentD = createStudent(classId, "筛选学生丁", "RGF-D");
        long activityId = createActivity(1L);
        long regA = register(activityId, studentA, 1);
        long regB = register(activityId, studentB, 1);
        checkIn(regB);
        register(activityId, studentC, 2);
        register(activityId, studentD, 0);

        setAuth(1L, "ADMIN");
        PageResult<RegistrationVO> page = registrationService.page(query(activityId));

        assertEquals(4, page.getTotal());
        assertEquals(4, page.getRows().size(), "LEFT JOIN 不能因签到缺少而过滤报名，也不能造成重复");
        RegistrationVO a = page.getRows().get(0);
        RegistrationVO b = page.getRows().get(1);
        assertEquals(regA, a.getId());
        assertFalse(a.getAttendanceStatus());
        assertNull(a.getCheckTime());
        assertTrue(b.getAttendanceStatus());
        assertNotNull(b.getCheckTime());
        assertNotNull(a.getMajorName());
        assertNotNull(a.getGradeName());
        assertNotNull(a.getClassName());
        assertEquals("已报名", a.getStatusName());
        assertEquals("待确认", page.getRows().get(2).getStatusName());
        assertEquals("已取消", page.getRows().get(3).getStatusName());
    }

    @Test
    void 关键字报名状态签到状态及组合筛选与COUNT一致() {
        long classId = createOrg();
        long studentA = createStudent(classId, "关键字甲", "KW-001");
        long studentB = createStudent(classId, "关键字乙", "KW-002");
        long studentC = createStudent(classId, "关键字丙", "KW-003");
        long studentD = createStudent(classId, "关键字丁", "KW-004");
        long activityId = createActivity(1L);
        register(activityId, studentA, 1);
        long regB = register(activityId, studentB, 1);
        checkIn(regB);
        register(activityId, studentC, 2);
        register(activityId, studentD, 0);
        setAuth(1L, "ADMIN");

        RegistrationQuery byName = query(activityId);
        byName.setKeyword("关键字乙");
        PageResult<RegistrationVO> namePage = registrationService.page(byName);
        assertEquals(1, namePage.getTotal());
        assertEquals("KW-002", namePage.getRows().get(0).getStudentNo());

        RegistrationQuery byNo = query(activityId);
        byNo.setKeyword("KW-003");
        assertEquals(1, registrationService.page(byNo).getTotal());

        RegistrationQuery emptyKeyword = query(activityId);
        emptyKeyword.setKeyword("   ");
        assertEquals(4, registrationService.page(emptyKeyword).getTotal());

        RegistrationQuery byStatus = query(activityId);
        byStatus.setStatus(1);
        assertEquals(2, registrationService.page(byStatus).getTotal());
        byStatus.setStatus(2);
        assertEquals(1, registrationService.page(byStatus).getTotal());
        byStatus.setStatus(0);
        assertEquals(1, registrationService.page(byStatus).getTotal());

        RegistrationQuery byAttendance = query(activityId);
        byAttendance.setAttendanceStatus(1);
        assertEquals(1, registrationService.page(byAttendance).getTotal());
        byAttendance.setAttendanceStatus(0);
        assertEquals(3, registrationService.page(byAttendance).getTotal());

        RegistrationQuery combo = query(activityId);
        combo.setStatus(1);
        combo.setAttendanceStatus(0);
        PageResult<RegistrationVO> comboPage = registrationService.page(combo);
        assertEquals(1, comboPage.getTotal());
        assertEquals("KW-001", comboPage.getRows().get(0).getStudentNo());

        combo.setAttendanceStatus(1);
        assertEquals(1, registrationService.page(combo).getTotal());

        RegistrationQuery paged = query(activityId);
        paged.setPageNum(2);
        paged.setPageSize(2);
        PageResult<RegistrationVO> second = registrationService.page(paged);
        assertEquals(4, second.getTotal());
        assertEquals(2, second.getRows().size());
    }

    @Test
    void 导出复用同一筛选条件并包含签到字段() {
        long classId = createOrg();
        long studentA = createStudent(classId, "导出甲", "EXP-001");
        long studentB = createStudent(classId, "导出乙", "EXP-002");
        long activityId = createActivity(1L);
        register(activityId, studentA, 1);
        long regB = register(activityId, studentB, 1);
        checkIn(regB);
        setAuth(1L, "ADMIN");

        RegistrationQuery exportQuery = query(activityId);
        exportQuery.setStatus(1);
        exportQuery.setAttendanceStatus(0);
        List<RegistrationVO> rows = registrationService.listForExport(exportQuery);

        assertEquals(1, rows.size());
        assertEquals("EXP-001", rows.get(0).getStudentNo());
        assertNull(rows.get(0).getCheckTime());
        assertNotNull(rows.get(0).getActivityName());
        assertNotNull(rows.get(0).getMajorName());
        assertNotNull(rows.get(0).getGradeName());
        assertNotNull(rows.get(0).getClassName());
    }

    @Test
    void 非法参数与不存在活动被明确拒绝() {
        long activityId = createActivity(1L);
        setAuth(1L, "ADMIN");

        RegistrationQuery badStatus = query(activityId);
        badStatus.setStatus(3);
        BusinessException statusError = assertThrows(BusinessException.class,
                () -> registrationService.page(badStatus));
        assertEquals(400, statusError.getCode());

        RegistrationQuery badAttendance = query(activityId);
        badAttendance.setAttendanceStatus(2);
        BusinessException attError = assertThrows(BusinessException.class,
                () -> registrationService.page(badAttendance));
        assertEquals(400, attError.getCode());

        RegistrationQuery missing = query(99999999L);
        assertThrows(BusinessException.class, () -> registrationService.page(missing));
    }

    @Test
    void 权限范围与原有名单权限一致() {
        long activityByAdmin = createActivity(1L);
        long activityByOwner = createActivity(3L);
        setAuth(1L, "ADMIN");
        assertNotNull(registrationService.page(query(activityByAdmin)));

        setAuth(3L, "ACTIVITY_OWNER");
        assertNotNull(registrationService.page(query(activityByOwner)));
        assertThrows(BusinessException.class, () -> registrationService.page(query(activityByAdmin)));
        assertThrows(BusinessException.class, () -> registrationService.listForExport(query(activityByAdmin)));

        setAuth(999999L, "STUDENT");
        assertThrows(BusinessException.class, () -> registrationService.page(query(activityByOwner)));
    }
}
