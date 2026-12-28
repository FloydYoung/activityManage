package com.xingong.activitymanage.schedule.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.schedule.service.ScheduleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 文件写入失败路径：上传目录不可创建/不可用时，接口应返回明确业务错误且不留下半成品。
 *
 * <p>把上传目录配置为「一个普通文件」的子路径，使 {@code Files.createDirectories} 稳定失败，
 * 避免依赖操作系统权限差异。数据只写隔离测试库 activity_manage_test。</p>
 */
@SpringBootTest
@TestPropertySource(properties = "file.upload-dir=target/p-write-blocker/sub")
class ScheduleWriteFailureTest {

    private static final Path BLOCKER = Paths.get("target", "p-write-blocker");
    private static final Path UPLOAD_DIR = BLOCKER.resolve("sub");
    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final String ISOLATED_DB = "activity_manage_test";

    private static final String GOOD_HTML = """
            <html><body>
            <table id="manualArrangeCourseTable">
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th><th>星期四</th><th>星期五</th><th>星期六</th><th>星期日</th></tr>
              <tr><td>1</td><td>大型网络应用与开发 (B0300123) (胡旭昶) (1-16 慈溪校区8号楼305)</td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
              <tr><td>2</td><td></td><td></td><td></td><td></td><td></td><td></td><td></td></tr>
            </table>
            </body></html>
            """;

    @Autowired
    private ScheduleService scheduleService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long studentId;

    @BeforeEach
    void setUp() throws IOException {
        String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        Assumptions.assumeTrue(ISOLATED_DB.equals(database),
                "写库测试仅在 " + ISOLATED_DB + " 上运行，当前数据库为：" + database);

        // 用一个普通文件占住目标目录的父路径
        cleanupBlocker();
        Files.writeString(BLOCKER, "blocker");

        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                "pwfail" + s, "x", "写盘失败测试用户");
        userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, "pwfail" + s);
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)", userId, "PWFAIL" + s);
        studentId = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);

        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("pwfail");
        loginUser.setRoles(List.of("STUDENT"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    @AfterEach
    void tearDown() throws IOException {
        if (studentId != null) {
            jdbcTemplate.update("DELETE FROM schedule_import_error WHERE import_id IN "
                    + "(SELECT id FROM schedule_import WHERE student_id=?)", studentId);
            jdbcTemplate.update("DELETE FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", studentId);
            jdbcTemplate.update("DELETE FROM schedule_import WHERE student_id=?", studentId);
            jdbcTemplate.update("DELETE FROM student WHERE id=?", studentId);
        }
        if (userId != null) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE uploader_id=?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", userId);
        }
        SecurityContextHolder.clearContext();
        cleanupBlocker();
    }

    private void cleanupBlocker() throws IOException {
        if (!Files.exists(BLOCKER)) {
            return;
        }
        if (Files.isDirectory(BLOCKER)) {
            try (Stream<Path> stream = Files.walk(BLOCKER)) {
                List<Path> paths = stream.sorted(Comparator.reverseOrder()).toList();
                for (Path p : paths) {
                    Files.deleteIfExists(p);
                }
            }
        } else {
            Files.deleteIfExists(BLOCKER);
        }
    }

    @Test
    void 上传目录不可创建时返回保存失败且无残留() {
        BusinessException ex = assertThrows(BusinessException.class, () -> scheduleService.importSchedule(
                new MockMultipartFile("file", "课表.xls", "application/vnd.ms-excel",
                        GOOD_HTML.getBytes(StandardCharsets.UTF_8))));

        assertEquals("文件保存失败", ex.getMessage());
        assertFalse(Files.exists(UPLOAD_DIR), "上传目录不应被创建");
        Long files = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_file WHERE uploader_id=?", Long.class, userId);
        Long imports = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schedule_import WHERE student_id=?", Long.class, studentId);
        assertEquals(0L, files, "写盘失败不应留下 sys_file");
        assertEquals(0L, imports, "写盘失败不应留下导入记录");
    }
}
