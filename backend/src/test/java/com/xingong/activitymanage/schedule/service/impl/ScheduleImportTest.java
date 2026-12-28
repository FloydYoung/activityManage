package com.xingong.activitymanage.schedule.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.entity.ScheduleImportError;
import com.xingong.activitymanage.schedule.service.ScheduleService;
import com.xingong.activitymanage.schedule.vo.ScheduleImportVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 课表导入 + 导入错误明细查询测试（Phase 12 补充，本模块此前无测试覆盖）。
 *
 * <p>用内联 HTML 夹具模拟教务系统导出的课表（真实文件虽为 .xls 后缀，内容实为 HTML 表格），
 * 通过 @TestPropertySource 把上传目录重定向到 target/p12-schedule，避免污染正式 upload/schedule。</p>
 */
@SpringBootTest
@TestPropertySource(properties = "file.upload-dir=target/p12-schedule")
class ScheduleImportTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final Path UPLOAD_DIR = Paths.get("target", "p12-schedule");

    /** 第 1 行表头 + 12 行节次；周一 1-4 节一门课，周二 7-8 节一门课，其余为空 */
    private static final String GOOD_HTML = """
            <html><body>
            <div>学号：2023001 学生姓名：测试学生 所属班级：计科2301 总学分：10</div>
            <table id="manualArrangeCourseTable">
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th><th>星期四</th><th>星期五</th><th>星期六</th><th>星期日</th></tr>
              <tr><td>1</td><td rowspan="4">大型网络应用与开发 (B0300123) (胡旭昶) (1-16 慈溪校区8号楼305)</td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>2</td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>3</td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>4</td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>5</td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>6</td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>7</td><td></td><td rowspan="2">形势与政策2 (B0300456) (卞佳玉) (3-15单 1号楼2楼阶3)</td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>8</td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>9</td><td></td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>10</td><td></td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>11</td><td></td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>12</td><td></td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
            </table>
            </body></html>
            """;

    /** 同上，但周三第 1 节放一个无法解析的单元格 */
    private static final String PARTIAL_HTML = GOOD_HTML.replace(
            "<tr><td>1</td><td rowspan=\"4\">",
            "<tr><td>1</td><td></td><td></td><td>坏数据没有括号</td><td rowspan=\"4\">");

    @Autowired
    private ScheduleService scheduleService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();

    // ---------- 数据准备 ----------

    private long createUser(String prefix) {
        int s = SEQ.incrementAndGet();
        String username = prefix + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "课表测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId, String prefix) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)", userId, prefix + s);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private void setAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p12s");
        loginUser.setRoles(List.of("STUDENT"));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private MockMultipartFile file(String content) {
        return new MockMultipartFile("file", "课表.xls", "application/vnd.ms-excel",
                content.getBytes(StandardCharsets.UTF_8));
    }

    private long courseCount(long studentId) {
        Long c = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", Long.class, studentId);
        return c == null ? 0 : c;
    }

    // ---------- 清理 ----------

    @AfterEach
    void cleanup() {
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM schedule_import_error WHERE import_id IN "
                    + "(SELECT id FROM schedule_import WHERE student_id=?)", sid);
            jdbcTemplate.update("DELETE FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", sid);
            jdbcTemplate.update("DELETE FROM schedule_import WHERE student_id=?", sid);
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE uploader_id=?", uid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        studentIds.clear();
        userIds.clear();
        deleteDir();
        SecurityContextHolder.clearContext();
    }

    private void deleteDir() {
        if (!Files.exists(UPLOAD_DIR)) {
            return;
        }
        try (var stream = Files.walk(UPLOAD_DIR)) {
            stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    // ---------- 导入成功 ----------

    @Test
    void 导入成功_课程落库() {
        long uid = createUser("p12su");
        long sid = createStudent(uid, "P12S");
        setAuth(uid);

        ScheduleImportVO vo = scheduleService.importSchedule(file(GOOD_HTML));

        assertEquals(2, vo.getImportStatus(), "全部成功");
        assertEquals("成功", vo.getStatusName());
        assertEquals(2, vo.getSuccessCount());
        assertEquals(0, vo.getFailCount());
        assertEquals(2L, courseCount(sid));

        List<ScheduleCourse> courses = scheduleService.getMySchedule();
        assertEquals(2, courses.size());
        // 跨节次 rowspan 还原：周一第 1-4 节
        ScheduleCourse first = courses.get(0);
        assertEquals(1, first.getWeekday());
        assertEquals(1, first.getStartSection());
        assertEquals(4, first.getEndSection());
        assertEquals("大型网络应用与开发", first.getCourseName());
        assertEquals("8号楼305", first.getClassroom());
        assertEquals("慈溪校区", first.getCampus());
        // 单周课程
        ScheduleCourse second = courses.get(1);
        assertEquals(2, second.getWeekday());
        assertEquals(7, second.getStartSection());
        assertEquals(8, second.getEndSection());
        assertEquals(1, second.getWeekType(), "单周");
    }

    @Test
    void 重新导入_整体替换旧课表() {
        long uid = createUser("p12su");
        long sid = createStudent(uid, "P12S");
        setAuth(uid);

        scheduleService.importSchedule(file(GOOD_HTML));
        assertEquals(2L, courseCount(sid));

        // 第二次导入只有 1 门课（把周二那门去掉）
        String oneCourse = GOOD_HTML.replace(
                "<td rowspan=\"2\">形势与政策2 (B0300456) (卞佳玉) (3-15单 1号楼2楼阶3)</td>", "<td></td>");
        ScheduleImportVO vo = scheduleService.importSchedule(file(oneCourse));

        assertEquals(1, vo.getSuccessCount());
        assertEquals(1L, courseCount(sid), "旧课表应被整体替换，而非累加");
    }

    // ---------- 部分成功 + 错误明细 ----------

    @Test
    void 部分成功_错误明细可查询() {
        long uid = createUser("p12su");
        createStudent(uid, "P12S");
        setAuth(uid);

        ScheduleImportVO vo = scheduleService.importSchedule(file(PARTIAL_HTML));

        assertEquals(3, vo.getImportStatus(), "部分成功");
        assertEquals("部分成功", vo.getStatusName());
        assertEquals(2, vo.getSuccessCount());
        assertEquals(1, vo.getFailCount());
        assertEquals(3, vo.getTotalCount());

        List<ScheduleImportError> errors = scheduleService.listImportErrors(vo.getImportId());
        assertEquals(1, errors.size());
        ScheduleImportError err = errors.get(0);
        assertEquals("无法解析课程信息", err.getErrorType());
        assertEquals("坏数据没有括号", err.getRawData());
        assertTrue(err.getErrorMessage().contains("星期三"), "错误信息应指出星期：" + err.getErrorMessage());
        assertEquals(1, err.getRowNum(), "错误发生在第 1 节");
    }

    @Test
    void 非课表文件_抛业务异常() {
        long uid = createUser("p12su");
        createStudent(uid, "P12S");
        setAuth(uid);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> scheduleService.importSchedule(file("<html><body><p>随便一个网页</p></body></html>")));
        assertEquals("不是课表：无法识别课程表", ex.getMessage());
    }

    // ---------- 越权 ----------

    @Test
    void 查看他人导入明细_视为不存在() {
        long ownerUid = createUser("p12so");
        createStudent(ownerUid, "P12SO");
        setAuth(ownerUid);
        ScheduleImportVO vo = scheduleService.importSchedule(file(PARTIAL_HTML));
        Long importId = vo.getImportId();

        long otherUid = createUser("p12sx");
        createStudent(otherUid, "P12SX");
        setAuth(otherUid);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> scheduleService.listImportErrors(importId));
        assertEquals("导入记录不存在", ex.getMessage());
    }

    @Test
    void 导入记录不存在_抛业务异常() {
        long uid = createUser("p12su");
        createStudent(uid, "P12S");
        setAuth(uid);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> scheduleService.listImportErrors(-1L));
        assertEquals("导入记录不存在", ex.getMessage());
    }
}
