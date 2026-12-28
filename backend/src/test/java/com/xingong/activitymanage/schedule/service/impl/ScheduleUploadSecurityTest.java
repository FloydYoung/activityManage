package com.xingong.activitymanage.schedule.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.schedule.service.ScheduleService;
import com.xingong.activitymanage.schedule.vo.ScheduleImportVO;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 课表上传安全加固测试。
 *
 * <p>上传目录重定向到 target/p-schedule-security，multipart 上限调小到 64KB
 * 以便验证超限拒绝；数据只写隔离测试库 activity_manage_test（见 requireIsolatedDatabase）。</p>
 */
@SpringBootTest
@TestPropertySource(properties = {
        "file.upload-dir=target/p-schedule-security",
        "spring.servlet.multipart.max-file-size=64KB"
})
class ScheduleUploadSecurityTest {

    private static final Path UPLOAD_DIR = Paths.get("target", "p-schedule-security");
    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final String ISOLATED_DB = "activity_manage_test";

    /** 第 1 行表头 + 12 行节次；周一 1-4 节、周二 7-8 节两门课 */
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

    @Autowired
    private ScheduleService scheduleService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();

    // ---------- 环境守卫（写库前确认隔离库） ----------

    @BeforeEach
    void requireIsolatedDatabase() {
        String database = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        Assumptions.assumeTrue(ISOLATED_DB.equals(database),
                "写库测试仅在 " + ISOLATED_DB + " 上运行，当前数据库为：" + database);
    }

    // ---------- 数据准备 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "psec" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "课表安全测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)", userId, "PSEC" + s);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private void setAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("psec");
        loginUser.setRoles(List.of("STUDENT"));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private MockMultipartFile file(String name, String contentType, byte[] content) {
        return new MockMultipartFile("file", name, contentType, content);
    }

    private MockMultipartFile htmlFile(String name) {
        return file(name, "application/vnd.ms-excel", GOOD_HTML.getBytes(StandardCharsets.UTF_8));
    }

    private List<Path> storedFiles() {
        if (!Files.exists(UPLOAD_DIR)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(UPLOAD_DIR)) {
            return stream.filter(Files::isRegularFile).toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    private long fileRows(long userId) {
        return count("SELECT COUNT(*) FROM sys_file WHERE uploader_id=?", userId);
    }

    private long importRows(long studentId) {
        return count("SELECT COUNT(*) FROM schedule_import WHERE student_id=?", studentId);
    }

    private long courseRows(long studentId) {
        return count("SELECT COUNT(*) FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", studentId);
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
        deleteUploadDir();
        SecurityContextHolder.clearContext();
    }

    private void deleteUploadDir() {
        if (!Files.exists(UPLOAD_DIR)) {
            return;
        }
        try (Stream<Path> stream = Files.walk(UPLOAD_DIR)) {
            stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    // ---------- 正常场景 ----------

    @Test
    void 四种白名单后缀均可导入且存储名由服务端生成() {
        for (String ext : List.of("xls", "xlsx", "html", "htm")) {
            long uid = createUser();
            long sid = createStudent(uid);
            setAuth(uid);

            ScheduleImportVO vo = scheduleService.importSchedule(htmlFile("课表." + ext));

            assertEquals(2, vo.getImportStatus(), ext + " 应导入成功");
            assertEquals(2L, courseRows(sid));

            List<Path> files = storedFiles();
            assertEquals(1, files.size());
            String stored = files.get(0).getFileName().toString();
            assertTrue(stored.matches("[0-9a-f]{32}\\." + ext), "存储名应为 UUID + 白名单后缀：" + stored);
            assertTrue(files.get(0).toAbsolutePath().normalize().startsWith(UPLOAD_DIR.toAbsolutePath().normalize()),
                    "文件必须位于配置的上传目录内");

            String original = jdbcTemplate.queryForObject(
                    "SELECT original_name FROM sys_file WHERE uploader_id=?", String.class, uid);
            assertEquals("课表." + ext, original);
            assertEquals(1L, fileRows(uid));
            deleteUploadDir();
        }
    }

    @Test
    void 大写后缀按小写规则接受() {
        long uid = createUser();
        createStudent(uid);
        setAuth(uid);

        scheduleService.importSchedule(htmlFile("课表.XLS"));

        List<Path> files = storedFiles();
        assertEquals(1, files.size());
        assertTrue(files.get(0).getFileName().toString().endsWith(".xls"), "后缀应统一为小写");
    }

    @Test
    void 重复上传同名文件不覆盖已有文件() {
        long uid = createUser();
        long sid = createStudent(uid);
        setAuth(uid);

        scheduleService.importSchedule(htmlFile("课表.xls"));
        scheduleService.importSchedule(htmlFile("课表.xls"));

        List<Path> files = storedFiles();
        assertEquals(2, files.size(), "两次上传应产生两个不同存储文件");
        assertFalse(files.get(0).getFileName().toString().equals(files.get(1).getFileName().toString()));
        assertTrue(Files.exists(files.get(0)) && Files.exists(files.get(1)));
        assertEquals(2L, importRows(sid));
        assertEquals(2L, courseRows(sid), "第二次导入整体替换旧课表");
    }

    // ---------- 拒绝场景：大小 / 空 / 扩展名 ----------

    @Test
    void 空文件被拒绝且无残留() {
        long uid = createUser();
        long sid = createStudent(uid);
        setAuth(uid);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> scheduleService.importSchedule(file("课表.xls", "application/vnd.ms-excel", new byte[0])));
        assertEquals("文件为空", ex.getMessage());
        assertEquals(0, storedFiles().size());
        assertEquals(0L, fileRows(uid));
        assertEquals(0L, importRows(sid));
    }

    @Test
    void 超出大小限制被拒绝且无残留() {
        long uid = createUser();
        long sid = createStudent(uid);
        setAuth(uid);

        String big = GOOD_HTML + "<!--" + "x".repeat(70 * 1024) + "-->";
        BusinessException ex = assertThrows(BusinessException.class,
                () -> scheduleService.importSchedule(
                        file("课表.xls", "application/vnd.ms-excel", big.getBytes(StandardCharsets.UTF_8))));
        assertTrue(ex.getMessage().startsWith("文件大小不能超过"), "实际提示：" + ex.getMessage());
        assertEquals(0, storedFiles().size());
        assertEquals(0L, fileRows(uid));
        assertEquals(0L, importRows(sid));
    }

    @Test
    void 不支持的扩展名被拒绝() {
        long uid = createUser();
        createStudent(uid);
        setAuth(uid);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> scheduleService.importSchedule(htmlFile("课表.txt")));
        assertTrue(ex.getMessage().contains("仅支持教务系统导出的课表文件"));
        assertEquals(0, storedFiles().size());
        assertEquals(0L, fileRows(uid));
    }

    @Test
    void 缺失扩展名或多重后缀被拒绝() {
        long uid = createUser();
        createStudent(uid);
        setAuth(uid);

        assertThrows(BusinessException.class, () -> scheduleService.importSchedule(htmlFile("课表")));
        assertThrows(BusinessException.class, () -> scheduleService.importSchedule(htmlFile("课表.")));
        assertThrows(BusinessException.class, () -> scheduleService.importSchedule(htmlFile(".xls")));
        // 多重后缀：只认最后一个后缀
        assertThrows(BusinessException.class, () -> scheduleService.importSchedule(htmlFile("课表.html.exe")));
        assertEquals(0, storedFiles().size());
    }

    // ---------- 拒绝场景：内容 / 伪造类型 ----------

    @Test
    void 扩展名与内容不符被拒绝() {
        long uid = createUser();
        createStudent(uid);
        setAuth(uid);

        byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01};
        BusinessException ex = assertThrows(BusinessException.class,
                () -> scheduleService.importSchedule(file("课表.xls", "application/vnd.ms-excel", png)));
        assertEquals("文件内容不是有效的课表网页", ex.getMessage());

        byte[] zip = {0x50, 0x4B, 0x03, 0x04, 0x14, 0x00};
        assertThrows(BusinessException.class,
                () -> scheduleService.importSchedule(file("课表.xlsx", "application/vnd.ms-excel", zip)));

        assertEquals(0, storedFiles().size());
        assertEquals(0L, fileRows(uid));
    }

    @Test
    void 伪造客户端ContentType不影响判定() {
        long uid = createUser();
        long sid = createStudent(uid);
        setAuth(uid);

        // 合法 HTML 内容 + 伪造 Content-Type：接受，且不参与安全判断
        ScheduleImportVO vo = scheduleService.importSchedule(
                file("课表.xls", "application/x-msdownload", GOOD_HTML.getBytes(StandardCharsets.UTF_8)));
        assertEquals(2, vo.getImportStatus());
        assertEquals(1L, fileRows(uid));

        // 超长 Content-Type 只影响元数据落库，不应导致写盘后失败
        String longType = "x/" + "y".repeat(200);
        ScheduleImportVO vo2 = scheduleService.importSchedule(
                file("课表.xls", longType, GOOD_HTML.getBytes(StandardCharsets.UTF_8)));
        assertNotNull(vo2.getImportId());
        String storedType = jdbcTemplate.queryForObject(
                "SELECT content_type FROM sys_file WHERE uploader_id=? ORDER BY id DESC LIMIT 1", String.class, uid);
        assertNull(storedType, "超长 Content-Type 不应入库");

        assertEquals(2L, courseRows(sid));
        assertEquals(2, storedFiles().size());
    }

    // ---------- 拒绝场景：文件名 ----------

    @Test
    void 路径穿越与浏览器路径前缀文件名被安全处理() {
        long uid = createUser();
        createStudent(uid);
        setAuth(uid);

        scheduleService.importSchedule(htmlFile("..\\..\\..\\evil.xls"));
        scheduleService.importSchedule(htmlFile("C:\\fakepath\\evil.xls"));

        List<Path> files = storedFiles();
        assertEquals(2, files.size());
        for (Path p : files) {
            assertTrue(p.toAbsolutePath().normalize().startsWith(UPLOAD_DIR.toAbsolutePath().normalize()));
        }
        assertFalse(Files.exists(Paths.get("evil.xls")), "不得在上传目录之外生成文件");
        assertFalse(Files.exists(UPLOAD_DIR.resolve("evil.xls")), "不得使用客户端文件名作为存储名");

        List<String> originals = jdbcTemplate.queryForList(
                "SELECT original_name FROM sys_file WHERE uploader_id=? ORDER BY id", String.class, uid);
        assertEquals(List.of("evil.xls", "evil.xls"), originals, "原始文件名只保留 basename");
    }

    @Test
    void 超长文件名与控制字符被拒绝() {
        long uid = createUser();
        createStudent(uid);
        setAuth(uid);

        BusinessException tooLong = assertThrows(BusinessException.class,
                () -> scheduleService.importSchedule(htmlFile("a".repeat(300) + ".xls")));
        assertEquals("文件名过长", tooLong.getMessage());

        BusinessException control = assertThrows(BusinessException.class,
                () -> scheduleService.importSchedule(htmlFile("课\u0000表.xls")));
        assertEquals("文件名包含非法字符", control.getMessage());

        assertEquals(0, storedFiles().size());
    }

    // ---------- 失败清理与回归 ----------

    @Test
    void 解析失败不产生文件与记录且旧课表保留() {
        long uid = createUser();
        long sid = createStudent(uid);
        setAuth(uid);
        scheduleService.importSchedule(htmlFile("课表.xls"));
        assertEquals(2L, courseRows(sid));
        assertEquals(1, storedFiles().size());

        MockMultipartFile notSchedule = file("坏课表.xls", "application/vnd.ms-excel",
                "<html><body><p>随便一个网页</p></body></html>".getBytes(StandardCharsets.UTF_8));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> scheduleService.importSchedule(notSchedule));
        assertEquals("不是课表：无法识别课程表", ex.getMessage());

        assertEquals(2L, courseRows(sid), "旧课表应保留");
        assertEquals(1, storedFiles().size(), "解析失败不应留下文件");
        assertEquals(1L, fileRows(uid));
        assertEquals(1L, importRows(sid));
    }

    @Test
    void 数据库写入失败后清理本次文件且保留历史文件() {
        long uid = createUser();
        long sid = createStudent(uid);
        setAuth(uid);
        // 先成功导入一次，作为“历史文件”
        scheduleService.importSchedule(htmlFile("课表.xls"));
        assertEquals(1, storedFiles().size());

        // 课程名超过 schedule_course.course_name 的 200 字符：解析通过，插入失败
        String longName = "X".repeat(250);
        String badHtml = GOOD_HTML.replace(
                "大型网络应用与开发 (B0300123) (胡旭昶) (1-16 慈溪校区8号楼305)",
                longName + " (B0300123) (胡旭昶) (1-16 慈溪校区8号楼305)");

        assertThrows(RuntimeException.class,
                () -> scheduleService.importSchedule(
                        file("课表2.xls", "application/vnd.ms-excel", badHtml.getBytes(StandardCharsets.UTF_8))));

        assertEquals(1, storedFiles().size(), "失败导入写入的文件应被清理");
        assertEquals(1L, fileRows(uid), "失败导入的 sys_file 记录应回滚");
        assertEquals(1L, importRows(sid), "不应留下失败的导入记录");
        assertEquals(2L, courseRows(sid), "历史课表不应受影响");
    }

    // ---------- 事务边界 ----------

    @Test
    void 方法返回后事务最终回滚时清理本次文件且不影响其他文件() throws IOException {
        long uid = createUser();
        long sid = createStudent(uid);
        setAuth(uid);
        Files.createDirectories(UPLOAD_DIR);
        Path keep = UPLOAD_DIR.resolve("keep.html");
        Files.writeString(keep, "keep");

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        ScheduleImportVO vo = template.execute(status -> {
            ScheduleImportVO result = scheduleService.importSchedule(htmlFile("课表.xls"));
            // 业务方法已正常返回，模拟最终未提交（回滚发生在本方法返回之后）
            assertNotNull(result.getImportId());
            status.setRollbackOnly();
            return result;
        });

        assertNotNull(vo);
        assertEquals(0L, courseRows(sid), "事务回滚后课程不应落库");
        assertEquals(0L, importRows(sid), "事务回滚后导入记录不应落库");
        assertEquals(0L, fileRows(uid), "事务回滚后 sys_file 不应落库");
        List<Path> files = storedFiles();
        assertEquals(1, files.size(), "本次上传文件应被清理，其他文件保留");
        assertEquals("keep.html", files.get(0).getFileName().toString());
    }

    @Test
    void 提交阶段失败时清理本次文件并保留原始异常() {
        long uid = createUser();
        long sid = createStudent(uid);
        setAuth(uid);

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                template.executeWithoutResult(status -> {
                    // 在业务方法返回后、提交前制造故障，覆盖提交阶段失败
                    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                        @Override
                        public void beforeCommit(boolean readOnly) {
                            throw new IllegalStateException("模拟提交阶段失败");
                        }
                    });
                    scheduleService.importSchedule(htmlFile("课表.xls"));
                }));

        assertEquals("模拟提交阶段失败", ex.getMessage(), "原始异常不应被清理逻辑覆盖");
        assertEquals(0L, courseRows(sid));
        assertEquals(0L, importRows(sid));
        assertEquals(0L, fileRows(uid));
        assertEquals(0, storedFiles().size(), "提交失败后本次文件应被清理");
    }

    // ---------- 文件名规则矩阵 ----------

    @Test
    void 文件名规则矩阵_接受与拒绝原因明确() {
        long uid = createUser();
        long sid = createStudent(uid);
        setAuth(uid);

        // 接受：单后缀（大小写不敏感）、含普通点号的多重前缀、路径前缀只取 basename
        List<String> accepted = List.of(
                "schedule.xls", "schedule.XLS", "schedule.html", "schedule.htm",
                "课表2025.1.html", "..\\..\\schedule.html", "C:\\fakepath\\schedule.xls");
        for (String name : accepted) {
            ScheduleImportVO vo = scheduleService.importSchedule(htmlFile(name));
            assertEquals(2, vo.getImportStatus(), "应接受：" + name);
        }
        assertEquals(accepted.size(), storedFiles().size());
        assertEquals(2L, courseRows(sid));

        int filesBefore = storedFiles().size();
        // 拒绝：多重后缀含高风险段；最后一段不在白名单；隐藏/尾点/无后缀
        assertReject("schedule.xls.html", "文件名包含可疑的多重后缀");
        assertReject("schedule.exe.html", "文件名包含可疑的多重后缀");
        assertReject("schedule.html.html", "文件名包含可疑的多重后缀");
        assertReject("schedule..html", "文件名包含可疑的多重后缀");
        assertReject("schedule.html.exe", "仅支持教务系统导出的课表文件（.xls/.xlsx/.html/.htm）");
        assertReject(".html", "文件缺少有效的扩展名");
        assertReject("schedule.", "文件缺少有效的扩展名");
        assertReject("schedule", "文件缺少有效的扩展名");
        assertEquals(filesBefore, storedFiles().size(), "拒绝的上传不得写盘");
        assertEquals(accepted.size(), fileRows(uid), "拒绝的上传不得写 sys_file");
    }

    private void assertReject(String fileName, String expectedMessage) {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> scheduleService.importSchedule(htmlFile(fileName)), fileName);
        assertEquals(expectedMessage, ex.getMessage(), fileName);
    }
}
