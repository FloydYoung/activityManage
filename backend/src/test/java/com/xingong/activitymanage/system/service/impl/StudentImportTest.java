package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.util.XlsxReader;
import com.xingong.activitymanage.common.util.XlsxUtils;
import com.xingong.activitymanage.system.dto.ResetPasswordDTO;
import com.xingong.activitymanage.system.dto.StudentCreateDTO;
import com.xingong.activitymanage.system.dto.UserCreateDTO;
import com.xingong.activitymanage.system.service.AuthService;
import com.xingong.activitymanage.system.service.StudentImportService;
import com.xingong.activitymanage.system.service.StudentService;
import com.xingong.activitymanage.system.service.UserService;
import com.xingong.activitymanage.system.vo.StudentImportPreviewVO;
import com.xingong.activitymanage.system.vo.StudentImportResultVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学生名单导入：xlsx 解析、预览、确认、凭据和首次改密闭环。
 * 所有夹具使用唯一值和独立组织，结束后清理；不触碰 student1/2/3。
 */
@SpringBootTest(properties = "student.import.credential-key=BwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwc=")
class StudentImportTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private StudentImportService importService;

    @Autowired
    private StudentService studentService;

    @Autowired
    private UserService userService;

    @Autowired
    private AuthService authService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> majorIds = new ArrayList<>();
    private final List<Long> gradeIds = new ArrayList<>();
    private final List<Long> classIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<String> batchNos = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createOrg() {
        int s = SEQ.incrementAndGet();
        String majorName = "导入测试专业" + s;
        String gradeName = "导入测试年级" + s;
        String className = "导入测试班级" + s;
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "imp" + s, majorName);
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
        dto.setRealName("导入测试学生" + studentNo);
        dto.setStudentNo(studentNo);
        dto.setClassId(classId);
        Long studentId = studentService.create(dto);
        Long userId = jdbcTemplate.queryForObject("SELECT user_id FROM student WHERE id=?", Long.class, studentId);
        studentIds.add(studentId);
        userIds.add(userId);
        return studentId;
    }

    private long createAccountOnly(String username) {
        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM builtin_global_role WHERE role_code='STUDENT'", Long.class);
        UserCreateDTO dto = new UserCreateDTO();
        dto.setUsername(username);
        dto.setPassword("Pass1234");
        dto.setRealName("导入测试无档案账号");
        dto.setRoleIds(List.of(roleId));
        Long userId = userService.create(dto);
        userIds.add(userId);
        return userId;
    }

    private MockMultipartFile file(String[] headers, List<Object[]> rows, String filename) {
        byte[] bytes = XlsxUtils.writeSheet("学生名单", headers, rows);
        return new MockMultipartFile("file", filename,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
    }

    private void setAuth(long userId, String role) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("import-admin");
        loginUser.setRoles(List.of(role));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    @AfterEach
    void cleanup() {
        for (String batchNo : batchNos) {
            jdbcTemplate.update("DELETE FROM student_import_batch WHERE batch_no=?", batchNo);
        }
        // 导入服务创建的学生不在测试夹具列表中：按测试组织反查并一并清理
        if (!classIds.isEmpty()) {
            String placeholders = String.join(",", Collections.nCopies(classIds.size(), "?"));
            List<Long> discovered = jdbcTemplate.queryForList(
                    "SELECT id FROM student WHERE class_id IN (" + placeholders + ")",
                    Long.class, classIds.toArray());
            for (Long sid : discovered) {
                if (!studentIds.contains(sid)) {
                    studentIds.add(sid);
                }
            }
            List<Long> discoveredUsers = jdbcTemplate.queryForList(
                    "SELECT user_id FROM student WHERE class_id IN (" + placeholders + ")",
                    Long.class, classIds.toArray());
            for (Long uid : discoveredUsers) {
                if (!userIds.contains(uid)) {
                    userIds.add(uid);
                }
            }
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM student_tag WHERE student_id=?", sid);
            jdbcTemplate.update("DELETE FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", sid);
            jdbcTemplate.update("DELETE FROM schedule_import WHERE student_id=?", sid);
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long uid : userIds) {
            authService.clearPasswordChangeRequired(uid);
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
        majorIds.clear();
        gradeIds.clear();
        classIds.clear();
        studentIds.clear();
        userIds.clear();
        batchNos.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 预览 + 确认 + 凭据 + 首次改密 ----------

    @Test
    void 完整导入闭环包含跳过冲突异常与临时密码交付() throws Exception {
        long classId = createOrg();
        String suffix = String.valueOf(SEQ.incrementAndGet());
        String majorName = jdbcTemplate.queryForObject(
                "SELECT major_name FROM major WHERE id=(SELECT major_id FROM grade WHERE id=(SELECT grade_id FROM student_class WHERE id=?))",
                String.class, classId);
        String gradeName = jdbcTemplate.queryForObject(
                "SELECT grade_name FROM grade WHERE id=(SELECT grade_id FROM student_class WHERE id=?)",
                String.class, classId);
        String className = jdbcTemplate.queryForObject(
                "SELECT class_name FROM student_class WHERE id=?", String.class, classId);

        String existingNo = "IMP_EXIST_" + suffix;
        String mismatchNo = "IMP_MISMATCH_" + suffix;
        String accountNo = "IMP_ACCOUNT_" + suffix;
        String newNo = "IMP_NEW_" + suffix;
        String duplicateNo = "IMP_DUP_" + suffix;
        String missingClassNo = "IMP_CLASS_" + suffix;
        createStudent(classId, existingNo, existingNo);
        createStudent(classId, "other_" + suffix, mismatchNo);
        createAccountOnly(accountNo);

        String[] headers = {"学号", "姓名", "手机号", "专业", "年级", "班级"};
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{newNo, "新学生", "13800000001", majorName, gradeName, className});
        rows.add(new Object[]{existingNo, "导入测试学生" + existingNo, "", majorName, gradeName, className});
        rows.add(new Object[]{mismatchNo, "学号不一致学生", "", majorName, gradeName, className});
        rows.add(new Object[]{accountNo, "无档案账号", "", majorName, gradeName, className});
        rows.add(new Object[]{duplicateNo, "重复一", "", majorName, gradeName, className});
        rows.add(new Object[]{duplicateNo, "重复二", "", majorName, gradeName, className});
        rows.add(new Object[]{missingClassNo, "班级不存在", "", majorName, gradeName, "不存在班级"});

        setAuth(1L, "ADMIN");
        MockMultipartFile upload = file(headers, rows, "学生名单.xlsx");
        StudentImportPreviewVO preview = importService.preview(upload);
        batchNos.add(preview.getSessionId());

        assertNotNull(preview.getSessionId());
        assertEquals(7, preview.getTotal());
        assertEquals(7, jdbcTemplate.queryForObject(
                "SELECT total_count FROM student_import_batch WHERE batch_no=?",
                Integer.class, preview.getSessionId()));
        assertEquals(7, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_import_row WHERE batch_id=(SELECT id FROM student_import_batch WHERE batch_no=?)",
                Integer.class, preview.getSessionId()));
        assertEquals(1, preview.getImportable());
        assertEquals(1, preview.getSkipped());
        assertEquals(2, preview.getConflict());
        assertEquals(3, preview.getInvalid());
        assertTrue(preview.getRows().stream().anyMatch(r -> newNo.equals(r.getStudentNo())
                && "IMPORTABLE".equals(r.getStatus())));
        assertTrue(preview.getRows().stream().anyMatch(r -> existingNo.equals(r.getStudentNo())
                && "SKIP".equals(r.getStatus())));
        assertTrue(preview.getRows().stream().anyMatch(r -> mismatchNo.equals(r.getStudentNo())
                && "CONFLICT".equals(r.getStatus())));
        assertTrue(preview.getRows().stream().anyMatch(r -> accountNo.equals(r.getStudentNo())
                && "CONFLICT".equals(r.getStatus())));
        assertTrue(preview.getRows().stream().filter(r -> duplicateNo.equals(r.getStudentNo()))
                .allMatch(r -> "INVALID".equals(r.getStatus())));

        StudentImportResultVO result = importService.confirm(preview.getSessionId());
        assertEquals(1, result.getSuccess());
        assertEquals(1, result.getSkipped());
        assertEquals(5, result.getFailed());
        assertEquals("COMPLETED", result.getStatus());
        assertTrue(result.isCredentialsAvailable());
        assertTrue(result.isFailuresAvailable());

        Long newUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username=?", Long.class, newNo);
        assertNotNull(newUserId);
        String hash = jdbcTemplate.queryForObject(
                "SELECT password FROM sys_user WHERE id=?", String.class, newUserId);
        assertTrue(hash.startsWith("$2"));
        assertFalse(hash.equals(newNo));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student WHERE user_id=?", Integer.class, newUserId));

        byte[] credentialsBytes = importService.credentials(preview.getSessionId());
        List<List<String>> credentialSheet = XlsxReader.readFirstSheet(credentialsBytes);
        assertEquals("学号", credentialSheet.get(0).get(0));
        assertEquals(newNo, credentialSheet.get(1).get(0));
        String password = credentialSheet.get(1).get(2);
        assertTrue(password.length() >= 12);
        // 重复下载不应提前销毁凭据
        assertTrue(importService.credentials(preview.getSessionId()).length > 0);

        String ciphertext = jdbcTemplate.queryForObject(
                "SELECT credential_ciphertext FROM student_import_row WHERE batch_id="
                        + "(SELECT id FROM student_import_batch WHERE batch_no=?) AND student_no=?",
                String.class, preview.getSessionId(), newNo);
        assertNotNull(ciphertext);
        assertFalse(ciphertext.contains(password), "数据库不能保存临时密码明文");
        assertEquals("COMPLETED", jdbcTemplate.queryForObject(
                "SELECT status FROM student_import_batch WHERE batch_no=?",
                String.class, preview.getSessionId()));

        setAuth(999999L, "ADMIN");
        assertThrows(BusinessException.class,
                () -> importService.credentials(preview.getSessionId()), "其他管理员不能下载凭据");
        setAuth(1L, "ADMIN");

        String token = authService.login(newNo, password);
        assertTrue(authService.isPasswordChangeRequired(token));

        setAuth(newUserId, "STUDENT");
        String newToken = authService.changePassword(password, "NewPass1234");
        assertFalse(authService.isPasswordChangeRequired(newToken));
        assertThrows(BusinessException.class, () -> authService.login(newNo, password));
        assertNotNull(authService.login(newNo, "NewPass1234"));

        setAuth(1L, "ADMIN");
        ResetPasswordDTO reset = new ResetPasswordDTO();
        reset.setPassword("Reset1234");
        userService.resetPassword(newUserId, reset);
        assertTrue(authService.isPasswordChangeRequired(newUserId));
        assertNotNull(authService.login(newNo, "Reset1234"));

        // 批次过期后凭据不可下载，清理任务/访问时删除批次和密文
        jdbcTemplate.update("UPDATE student_import_batch SET expires_at=DATE_SUB(NOW(), INTERVAL 1 MINUTE) WHERE batch_no=?",
                preview.getSessionId());
        assertThrows(BusinessException.class,
                () -> importService.credentials(preview.getSessionId()));
    }

    @Test
    void 空文件缺失表头和错误扩展名被拒绝() {
        setAuth(1L, "ADMIN");
        assertThrows(BusinessException.class, () -> importService.preview(
                new MockMultipartFile("file", "empty.xlsx", "application/vnd.ms-excel", new byte[0])));
        assertThrows(BusinessException.class, () -> importService.preview(
                new MockMultipartFile("file", "a.txt", "text/plain", "x".getBytes(StandardCharsets.UTF_8))));

        byte[] bytes = XlsxUtils.writeSheet("学生名单",
                new String[]{"学号", "姓名"}, List.<Object[]>of(new Object[]{"1", "张三"}));
        assertThrows(BusinessException.class, () -> importService.preview(
                new MockMultipartFile("file", "bad.xlsx",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes)));
    }

    @Test
    void 过期批次不能确认() {
        long classId = createOrg();
        String suffix = String.valueOf(SEQ.incrementAndGet());
        String majorName = jdbcTemplate.queryForObject(
                "SELECT major_name FROM major WHERE id=(SELECT major_id FROM grade WHERE id=(SELECT grade_id FROM student_class WHERE id=?))",
                String.class, classId);
        String gradeName = jdbcTemplate.queryForObject(
                "SELECT grade_name FROM grade WHERE id=(SELECT grade_id FROM student_class WHERE id=?)",
                String.class, classId);
        String className = jdbcTemplate.queryForObject(
                "SELECT class_name FROM student_class WHERE id=?", String.class, classId);
        String[] headers = {"学号", "姓名", "手机号", "专业", "年级", "班级"};
        MockMultipartFile upload = file(headers,
                List.<Object[]>of(new Object[]{"IMP_EXPIRE_" + suffix, "过期测试", "",
                        majorName, gradeName, className}), "学生名单.xlsx");
        setAuth(1L, "ADMIN");
        StudentImportPreviewVO preview = importService.preview(upload);
        batchNos.add(preview.getSessionId());
        jdbcTemplate.update("UPDATE student_import_batch SET expires_at=DATE_SUB(NOW(), INTERVAL 1 MINUTE) WHERE batch_no=?",
                preview.getSessionId());
        assertThrows(BusinessException.class, () -> importService.confirm(preview.getSessionId()));
    }

    @Test
    void 没有可导入行时确认会被拒绝() {
        long classId = createOrg();
        String suffix = String.valueOf(SEQ.incrementAndGet());
        String no = "IMP_NONE_" + suffix;
        String name = "无导入";
        String majorName = jdbcTemplate.queryForObject(
                "SELECT major_name FROM major WHERE id=(SELECT major_id FROM grade WHERE id=(SELECT grade_id FROM student_class WHERE id=?))",
                String.class, classId);
        String gradeName = jdbcTemplate.queryForObject(
                "SELECT grade_name FROM grade WHERE id=(SELECT grade_id FROM student_class WHERE id=?)",
                String.class, classId);
        String[] headers = {"学号", "姓名", "手机号", "专业", "年级", "班级"};
        MockMultipartFile upload = file(headers,
                List.<Object[]>of(new Object[]{no, name, "", majorName, gradeName, "不存在班级"}), "学生名单.xlsx");
        setAuth(1L, "ADMIN");
        StudentImportPreviewVO preview = importService.preview(upload);
        batchNos.add(preview.getSessionId());
        assertEquals(0, preview.getImportable());
        assertThrows(BusinessException.class, () -> importService.confirm(preview.getSessionId()));
    }
}
