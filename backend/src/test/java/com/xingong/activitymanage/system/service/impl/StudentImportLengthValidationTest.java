package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.util.XlsxUtils;
import com.xingong.activitymanage.system.service.StudentImportService;
import com.xingong.activitymanage.system.vo.StudentImportPreviewVO;
import com.xingong.activitymanage.system.vo.StudentImportRowVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学生名单导入字段长度边界测试。
 *
 * <p>使用 Spring 测试事务包裹：预览/确认写入的批次、明细和测试组织均在同一事务中，
 * 测试结束自动回滚，不污染 activity_manage 开发库。</p>
 *
 * <p>当前导入入口仅支持 .xlsx；CSV 不是既有功能，本用例不对未实现格式造测试通过。</p>
 */
@SpringBootTest(properties = "student.import.credential-key=BwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwc=")
@Transactional
class StudentImportLengthValidationTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final String[] HEADERS = {"学号", "姓名", "手机号", "专业", "年级", "班级"};

    @Autowired
    private StudentImportService importService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setAuth() {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(1L);
        loginUser.setUsername("import-length-admin");
        loginUser.setRoles(List.of("ADMIN"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 超长字段预览不返回500并完整记录字段错误() {
        String suffix = String.valueOf(SEQ.incrementAndGet());
        String majorName = "长度测试专业" + suffix;
        String gradeName = "长度测试年级" + suffix;
        String className = "长度测试班级" + suffix;
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "len" + suffix, majorName);
        Long majorId = jdbcTemplate.queryForObject("SELECT id FROM major WHERE major_name=?", Long.class, majorName);
        jdbcTemplate.update("INSERT INTO grade(major_id, grade_name) VALUES(?,?)", majorId, gradeName);
        Long gradeId = jdbcTemplate.queryForObject(
                "SELECT id FROM grade WHERE major_id=? AND grade_name=?", Long.class, majorId, gradeName);
        jdbcTemplate.update("INSERT INTO student_class(grade_id, class_name) VALUES(?,?)", gradeId, className);

        String tooLongStudentNo = "S".repeat(31);
        String tooLongRealName = "姓".repeat(51);
        String tooLongPhone = "1".repeat(21);
        String tooLongMajor = "专".repeat(101);
        String tooLongGrade = "级".repeat(51);
        String tooLongClass = "班".repeat(101);

        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{"VALID" + suffix, "合法学生", "13800000000", majorName, gradeName, className});
        rows.add(new Object[]{tooLongStudentNo, "学号超长", "", majorName, gradeName, className});
        rows.add(new Object[]{"NAME" + suffix, tooLongRealName, "", majorName, gradeName, className});
        rows.add(new Object[]{"PHONE" + suffix, "手机号超长", tooLongPhone, majorName, gradeName, className});
        rows.add(new Object[]{"MAJOR" + suffix, "专业超长", "", tooLongMajor, gradeName, className});
        rows.add(new Object[]{"GRADE" + suffix, "年级超长", "", majorName, tooLongGrade, className});
        rows.add(new Object[]{"CLASS" + suffix, "班级超长", "", majorName, gradeName, tooLongClass});
        rows.add(new Object[]{tooLongStudentNo + "X", tooLongRealName, tooLongPhone,
                tooLongMajor, tooLongGrade, tooLongClass});

        StudentImportPreviewVO preview = importService.preview(file("长度边界.xlsx", rows));

        assertEquals(8, preview.getTotal());
        assertEquals(1, preview.getImportable());
        assertEquals(7, preview.getInvalid());
        assertEquals(0, preview.getSkipped());
        assertEquals(0, preview.getConflict());

        List<StudentImportRowVO> previewRows = preview.getRows();
        assertTrue(previewRows.get(0).getStatus().equals("IMPORTABLE"));
        for (int i = 1; i < previewRows.size(); i++) {
            assertEquals("INVALID", previewRows.get(i).getStatus());
        }

        assertTrue(previewRows.get(1).getMessage().contains("学号长度不能超过30位"));
        assertTrue(previewRows.get(2).getMessage().contains("姓名长度不能超过50位"));
        assertTrue(previewRows.get(3).getMessage().contains("手机号长度不能超过20位"));
        assertTrue(previewRows.get(4).getMessage().contains("专业长度不能超过100位"));
        assertTrue(previewRows.get(5).getMessage().contains("年级长度不能超过50位"));
        assertTrue(previewRows.get(6).getMessage().contains("班级长度不能超过100位"));
        assertTrue(previewRows.get(7).getMessage().contains("学号长度不能超过30位"));
        assertTrue(previewRows.get(7).getMessage().contains("姓名长度不能超过50位"));
        assertTrue(previewRows.get(7).getMessage().contains("手机号长度不能超过20位"));
        assertTrue(previewRows.get(7).getMessage().contains("专业长度不能超过100位"));
        assertTrue(previewRows.get(7).getMessage().contains("年级长度不能超过50位"));
        assertTrue(previewRows.get(7).getMessage().contains("班级长度不能超过100位"));

        Long batchId = jdbcTemplate.queryForObject(
                "SELECT id FROM student_import_batch WHERE batch_no=?", Long.class, preview.getSessionId());
        List<Map<String, Object>> stored = jdbcTemplate.queryForList(
                "SELECT row_num, student_no, real_name, phone, major_name, grade_name, class_name, status, message "
                        + "FROM student_import_row WHERE batch_id=? ORDER BY row_num", batchId);
        assertEquals(8, stored.size());
        Map<String, Object> valid = stored.get(0);
        assertEquals("VALID" + suffix, valid.get("student_no"));
        assertEquals("合法学生", valid.get("real_name"));
        assertEquals(majorName, valid.get("major_name"));

        assertNull(stored.get(1).get("student_no"));
        assertNull(stored.get(2).get("real_name"));
        assertNull(stored.get(3).get("phone"));
        assertNull(stored.get(4).get("major_name"));
        assertNull(stored.get(5).get("grade_name"));
        assertNull(stored.get(6).get("class_name"));
        Map<String, Object> all = stored.get(7);
        assertNull(all.get("student_no"));
        assertNull(all.get("real_name"));
        assertNull(all.get("phone"));
        assertNull(all.get("major_name"));
        assertNull(all.get("grade_name"));
        assertNull(all.get("class_name"));
        assertEquals("INVALID", all.get("status"));
        assertTrue(String.valueOf(all.get("message")).contains("学号长度不能超过30位"));
    }

    @Test
    void 合法与超长行混合时只导入合法行() {
        String suffix = String.valueOf(SEQ.incrementAndGet());
        String majorName = "混合长度专业" + suffix;
        String gradeName = "混合长度年级" + suffix;
        String className = "混合长度班级" + suffix;
        jdbcTemplate.update("INSERT INTO major(major_code, major_name) VALUES(?,?)", "mix" + suffix, majorName);
        Long majorId = jdbcTemplate.queryForObject("SELECT id FROM major WHERE major_name=?", Long.class, majorName);
        jdbcTemplate.update("INSERT INTO grade(major_id, grade_name) VALUES(?,?)", majorId, gradeName);
        Long gradeId = jdbcTemplate.queryForObject(
                "SELECT id FROM grade WHERE major_id=? AND grade_name=?", Long.class, majorId, gradeName);
        jdbcTemplate.update("INSERT INTO student_class(grade_id, class_name) VALUES(?,?)", gradeId, className);

        String validNo = "MIXOK" + suffix;
        String tooLongNo = "M".repeat(31);
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{validNo, "混合合法学生", "", majorName, gradeName, className});
        rows.add(new Object[]{tooLongNo, "混合超长学生", "", majorName, gradeName, className});

        StudentImportPreviewVO preview = importService.preview(file("混合长度.xlsx", rows));
        assertEquals(1, preview.getImportable());
        assertEquals(1, preview.getInvalid());
        var result = importService.confirm(preview.getSessionId());
        assertEquals(1, result.getSuccess());
        assertEquals(1, result.getFailed());
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username=?", Long.class, validNo));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username=?", Long.class, tooLongNo));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student WHERE student_no=?", Long.class, validNo));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student WHERE student_no=?", Long.class, tooLongNo));
    }

    @Test
    void 全部为非法超长行时正式确认不创建账号或学籍() {
        String suffix = String.valueOf(SEQ.incrementAndGet());
        String tooLongStudentNo = "X".repeat(31);
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{tooLongStudentNo, "超长学生", "", "不存在的专业", "不存在的年级", "不存在的班级"});

        StudentImportPreviewVO preview = importService.preview(file("全部非法.xlsx", rows));
        assertEquals(1, preview.getTotal());
        assertEquals(0, preview.getImportable());
        assertEquals(1, preview.getInvalid());

        assertThrows(BusinessException.class, () -> importService.confirm(preview.getSessionId()));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username=?", Long.class, tooLongStudentNo));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student WHERE student_no=?", Long.class, tooLongStudentNo));
        assertEquals("FAILED", jdbcTemplate.queryForObject(
                "SELECT status FROM student_import_batch WHERE batch_no=?", String.class, preview.getSessionId()));
    }

    private MockMultipartFile file(String filename, List<Object[]> rows) {
        byte[] bytes = XlsxUtils.writeSheet("学生名单", HEADERS, rows);
        return new MockMultipartFile("file", filename,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
    }
}
