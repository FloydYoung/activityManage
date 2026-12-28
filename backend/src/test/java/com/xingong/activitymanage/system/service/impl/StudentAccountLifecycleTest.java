package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.system.dto.StudentCreateDTO;
import com.xingong.activitymanage.system.dto.UserCreateDTO;
import com.xingong.activitymanage.system.dto.UserStatusDTO;
import com.xingong.activitymanage.system.service.AuthService;
import com.xingong.activitymanage.system.service.StudentService;
import com.xingong.activitymanage.system.service.UserService;
import com.xingong.activitymanage.system.vo.StudentConsistencyIssueVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学生账号停用与账号/学籍一致性检查测试。
 *
 * <p>全部夹具使用唯一账号/学号/组织，结束后按外键顺序清理；不修改现有 student3
 * 或其他存量账号。检查接口只读，断言不会改变业务数据。</p>
 */
@SpringBootTest
class StudentAccountLifecycleTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private StudentService studentService;

    @Autowired
    private UserService userService;

    @Autowired
    private AuthService authService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final List<Long> majorIds = new ArrayList<>();
    private final List<Long> gradeIds = new ArrayList<>();
    private final List<Long> classIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> registrationIds = new ArrayList<>();
    private final List<Long> importIds = new ArrayList<>();
    private final List<Long> fileIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createOrg() {
        int s = SEQ.incrementAndGet();
        String majorName = "生命周期测试专业" + s;
        String gradeName = "生命周期测试年级" + s;
        String className = "生命周期测试班级" + s;
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "life" + s, majorName);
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

    private long createStudent(long classId, String username, String studentNo) {
        StudentCreateDTO dto = new StudentCreateDTO();
        dto.setUsername(username);
        dto.setPassword("Pass1234");
        dto.setRealName("生命周期测试学生");
        dto.setStudentNo(studentNo);
        dto.setClassId(classId);
        Long studentId = studentService.create(dto);
        Long userId = jdbcTemplate.queryForObject("SELECT user_id FROM student WHERE id=?", Long.class, studentId);
        studentIds.add(studentId);
        userIds.add(userId);
        return studentId;
    }

    private long userIdOfStudent(long studentId) {
        return jdbcTemplate.queryForObject("SELECT user_id FROM student WHERE id=?", Long.class, studentId);
    }

    private long createUserWithRole(String username, String roleCode) {
        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM builtin_global_role WHERE role_code=?", Long.class, roleCode);
        UserCreateDTO dto = new UserCreateDTO();
        dto.setUsername(username);
        dto.setPassword("Pass1234");
        dto.setRealName("生命周期测试账号");
        dto.setRoleIds(List.of(roleId));
        Long userId = userService.create(dto);
        userIds.add(userId);
        return userId;
    }

    private long createActivity(long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "生命周期测试活动" + s;
        LocalDateTime start = LocalDateTime.of(2026, 10, 1, 9, 0);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'测试','测试地点',?,?,NULL,?,100,4,?)",
                name, start.format(FMT), start.plusHours(2).format(FMT), start.minusDays(1).format(FMT), creatorId);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(id);
        return id;
    }

    private long register(long activityId, long studentId) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,1)",
                activityId, studentId);
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?",
                Long.class, activityId, studentId);
        registrationIds.add(id);
        return id;
    }

    private void addTag(long studentId) {
        Long tagId = jdbcTemplate.queryForObject("SELECT id FROM tag ORDER BY id LIMIT 1", Long.class);
        jdbcTemplate.update("INSERT INTO student_tag(student_id, tag_id) VALUES(?,?)", studentId, tagId);
    }

    private void addSchedule(long studentId, long uploaderId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO sys_file(original_name, storage_name, storage_path, file_size, uploader_id) "
                + "VALUES(?,?,?,1,?)", "life" + s + ".xls", "life" + s + ".xls", "upload/life.xls", uploaderId);
        Long fileId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM sys_file", Long.class);
        fileIds.add(fileId);
        jdbcTemplate.update("INSERT INTO schedule_import(student_id, file_id, import_status, total_count, "
                + "success_count, fail_count) VALUES(?,?,2,1,1,0)", studentId, fileId);
        Long importId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM schedule_import", Long.class);
        importIds.add(importId);
        jdbcTemplate.update("INSERT INTO schedule_course(import_id, course_name, weekday, "
                + "start_section, end_section, start_week, end_week, week_type) VALUES(?,'测试课程',1,1,2,1,16,0)",
                importId);
    }

    private void setAuth(long userId, String role) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("lifecycle-admin");
        loginUser.setRoles(List.of(role));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private void setDisabled(long userId) {
        UserStatusDTO dto = new UserStatusDTO();
        dto.setStatus(0);
        userService.updateStatus(userId, dto);
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM attendance WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM evaluation WHERE registration_id IN "
                    + "(SELECT id FROM registration WHERE activity_id=?)", aid);
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", sid);
            jdbcTemplate.update("DELETE FROM schedule_import WHERE student_id=?", sid);
            jdbcTemplate.update("DELETE FROM student_tag WHERE student_id=?", sid);
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long fid : fileIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE id=?", fid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", uid);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        for (long cid : classIds) {
            jdbcTemplate.update("DELETE FROM student_class WHERE id=?", cid);
        }
        for (long gid : gradeIds) {
            jdbcTemplate.update("DELETE FROM grade WHERE id=?", gid);
        }
        for (long mid : majorIds) {
            jdbcTemplate.update("DELETE FROM major WHERE id=?", mid);
        }
        activityIds.clear();
        registrationIds.clear();
        studentIds.clear();
        userIds.clear();
        classIds.clear();
        gradeIds.clear();
        majorIds.clear();
        importIds.clear();
        fileIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 停用 ----------

    @Test
    void 有学生档案和报名课表标签的账号可以停用且数据保留() {
        long classId = createOrg();
        long studentId = createStudent(classId, "life_student_" + SEQ.incrementAndGet(),
                "LIFE" + SEQ.incrementAndGet());
        long userId = userIdOfStudent(studentId);
        long activityId = createActivity(1L);
        register(activityId, studentId);
        addTag(studentId);
        addSchedule(studentId, userId);
        setAuth(1L, "ADMIN");

        int studentBefore = count("SELECT COUNT(*) FROM student WHERE id=?", studentId);
        int registrationBefore = count("SELECT COUNT(*) FROM registration WHERE student_id=?", studentId);
        int tagBefore = count("SELECT COUNT(*) FROM student_tag WHERE student_id=?", studentId);
        int scheduleBefore = count("SELECT COUNT(*) FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", studentId);

        assertDoesNotThrow(() -> setDisabled(userId));
        assertDoesNotThrow(() -> setDisabled(userId), "重复停用应幂等");

        assertEquals(0, count("SELECT status FROM sys_user WHERE id=?", userId));
        assertEquals(studentBefore, count("SELECT COUNT(*) FROM student WHERE id=?", studentId));
        assertEquals(registrationBefore, count("SELECT COUNT(*) FROM registration WHERE student_id=?", studentId));
        assertEquals(tagBefore, count("SELECT COUNT(*) FROM student_tag WHERE student_id=?", studentId));
        assertEquals(scheduleBefore, count("SELECT COUNT(*) FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", studentId));

        String username = jdbcTemplate.queryForObject("SELECT username FROM sys_user WHERE id=?", String.class, userId);
        String passwordHash = jdbcTemplate.queryForObject(
                "SELECT password FROM sys_user WHERE id=?", String.class, userId);
        assertTrue(passwordHash.startsWith("$2"), "密码必须保持 BCrypt 哈希");
        assertTrue(passwordEncoder.matches("Pass1234", passwordHash), "BCrypt 密码应可校验");
        BusinessException loginError = assertThrows(BusinessException.class,
                () -> authService.login(username, "Pass1234"));
        assertEquals("账号已被禁用", loginError.getMessage());
    }

    @Test
    void 无业务数据的学生账号也可以停用() {
        long classId = createOrg();
        long studentId = createStudent(classId, "life_plain_" + SEQ.incrementAndGet(),
                "LIFE" + SEQ.incrementAndGet());
        long userId = userIdOfStudent(studentId);
        setAuth(1L, "ADMIN");

        assertDoesNotThrow(() -> setDisabled(userId));
        assertEquals(0, count("SELECT status FROM sys_user WHERE id=?", userId));
        assertEquals(1, count("SELECT COUNT(*) FROM student WHERE id=?", studentId));
    }

    @Test
    void 只有STUDENT角色没有学生档案的账号可以停用() {
        long userId = createUserWithRole("life_role_" + SEQ.incrementAndGet(), "STUDENT");
        setAuth(1L, "ADMIN");

        assertDoesNotThrow(() -> setDisabled(userId));
        assertEquals(0, count("SELECT status FROM sys_user WHERE id=?", userId));
    }

    @Test
    void 非学生账号原有停用业务关联检查不受影响() {
        long ownerId = createUserWithRole("life_owner_" + SEQ.incrementAndGet(), "ACTIVITY_OWNER");
        createActivity(ownerId);
        setAuth(1L, "ADMIN");

        assertThrows(BusinessException.class, () -> setDisabled(ownerId));
        assertEquals(1, count("SELECT status FROM sys_user WHERE id=?", ownerId));
    }

    // ---------- 一致性检查 ----------

    @Test
    void 一致性检查识别异常且不修改业务数据() {
        long classId = createOrg();
        String token = String.valueOf(SEQ.incrementAndGet());

        long normalStudentId = createStudent(classId, "LIFE_OK_" + token, "LIFE_OK_" + token);
        long mismatchStudentId = createStudent(classId, "life_mismatch_" + token, "2026MISMATCH" + token);
        long roleMissingStudentId = createStudent(classId, "LIFE_NOROLE_" + token, "LIFE_NOROLE_" + token);
        long roleOnlyUserId = createUserWithRole("life_only_" + token, "STUDENT");

        long normalUserId = userIdOfStudent(normalStudentId);
        long roleMissingUserId = userIdOfStudent(roleMissingStudentId);

        // 构造「学生档案缺少 STUDENT 角色」异常
        jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", roleMissingUserId);

        int userCountBefore = count("SELECT COUNT(*) FROM sys_user");
        int studentRoleCountBefore = count("SELECT COUNT(*) FROM global_builtin_assignment");
        List<StudentConsistencyIssueVO> issues = studentService.checkConsistency();

        assertTrue(issues.stream().anyMatch(i -> "STUDENT_ROLE_WITHOUT_STUDENT".equals(i.getIssueType())
                && ("life_only_" + token).equals(i.getUsername())), "应识别有学生角色无档案");
        assertTrue(issues.stream().anyMatch(i -> "USERNAME_MISMATCH".equals(i.getIssueType())
                && ("life_mismatch_" + token).equals(i.getUsername())), "应识别账号/学号不一致");
        assertTrue(issues.stream().anyMatch(i -> "STUDENT_WITHOUT_STUDENT_ROLE".equals(i.getIssueType())
                && ("LIFE_NOROLE_" + token).equals(i.getUsername())), "应识别学生档案缺少学生角色");
        assertTrue(issues.stream().noneMatch(i -> ("LIFE_OK_" + token).equals(i.getUsername())),
                "正常学生账号不应产生异常");
        assertNotNull(issues.get(0).getIssueName());

        assertEquals(userCountBefore, count("SELECT COUNT(*) FROM sys_user"), "检查不能修改账号数据");
        assertEquals(studentRoleCountBefore, count("SELECT COUNT(*) FROM global_builtin_assignment"), "检查不能修改角色数据");
        assertEquals(1, count("SELECT status FROM sys_user WHERE id=?", normalUserId));
        assertEquals(0, count("SELECT COUNT(*) FROM student WHERE user_id=?", roleOnlyUserId));
        assertEquals(1, count("SELECT COUNT(*) FROM student WHERE id=?", mismatchStudentId));
    }

    private int count(String sql, Object... args) {
        Integer result = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return result == null ? 0 : result;
    }
}
