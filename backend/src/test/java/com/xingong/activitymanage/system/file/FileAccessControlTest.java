package com.xingong.activitymanage.system.file;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.framework.redis.RedisCache;
import com.xingong.activitymanage.system.service.AuthService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 受控文件访问：JWT 业务授权、短期签名 URL、旧静态路径拒绝、路径穿越与内容类型。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "file.result-upload-dir=target/file-access-test/activity_result",
        "file.poster-upload-dir=target/file-access-test/activity_poster"
})
class FileAccessControlTest {

    private static final Path ROOT = Paths.get("target/file-access-test");
    private static final Path RESULT_DIR = ROOT.resolve("activity_result");
    private static final Path POSTER_DIR = ROOT.resolve("activity_poster");
    private static final byte[] IMAGE = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};
    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final String PASSWORD = "FileAccessPass123";
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private AuthService authService;
    @Autowired
    private RedisCache redisCache;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> fileIds = new ArrayList<>();

    private long ownerId;
    private long otherOwnerId;
    private long studentId;
    private String ownerToken;
    private String otherOwnerToken;
    private String studentToken;
    private String adminToken;

    private long publishedActivity;
    private long cancelledActivity;
    private long archivedActivity;
    private long draftActivity;
    private long resultPublishedFile;
    private long resultCancelledFile;
    private long posterPublishedFile;
    private long posterCancelledFile;
    private long posterArchivedFile;
    private long posterDraftFile;
    private long traversalFile;
    private long resultArchivedFile;

    @BeforeAll
    void setUp() throws Exception {
        Files.createDirectories(RESULT_DIR);
        Files.createDirectories(POSTER_DIR);
        Files.write(RESULT_DIR.resolve("result-published.png"), IMAGE);
        Files.write(RESULT_DIR.resolve("result-cancelled.png"), IMAGE);
        Files.write(RESULT_DIR.resolve("result-archived.png"), IMAGE);
        Files.write(POSTER_DIR.resolve("poster-published.png"), IMAGE);
        Files.write(POSTER_DIR.resolve("poster-cancelled.png"), IMAGE);
        Files.write(POSTER_DIR.resolve("poster-archived.png"), IMAGE);
        Files.write(POSTER_DIR.resolve("poster-draft.png"), IMAGE);

        ownerId = createUser("ACTIVITY_OWNER", "fa_owner");
        otherOwnerId = createUser("ACTIVITY_OWNER", "fa_other_owner");
        studentId = createUser("STUDENT", "fa_student");
        ownerToken = authService.login(usernameOf(ownerId), PASSWORD);
        otherOwnerToken = authService.login(usernameOf(otherOwnerId), PASSWORD);
        studentToken = authService.login(usernameOf(studentId), PASSWORD);
        adminToken = authService.login("admin", "admin123");

        publishedActivity = createActivity(ownerId, 2, "文件访问已发布活动");
        cancelledActivity = createActivity(ownerId, 5, "文件访问已取消活动");
        archivedActivity = createActivity(ownerId, 6, "文件访问已归档活动");
        draftActivity = createActivity(ownerId, 0, "文件访问草稿活动");

        resultPublishedFile = createFile("result-published.png", "/files/activity_result/result-published.png",
                RESULT_DIR.resolve("result-published.png"), ownerId);
        resultCancelledFile = createFile("result-cancelled.png", "/files/activity_result/result-cancelled.png",
                RESULT_DIR.resolve("result-cancelled.png"), ownerId);
        resultArchivedFile = createFile("result-archived.png", "/files/activity_result/result-archived.png",
                RESULT_DIR.resolve("result-archived.png"), ownerId);
        posterPublishedFile = createFile("poster-published.png", "/files/activity_poster/poster-published.png",
                POSTER_DIR.resolve("poster-published.png"), ownerId);
        posterCancelledFile = createFile("poster-cancelled.png", "/files/activity_poster/poster-cancelled.png",
                POSTER_DIR.resolve("poster-cancelled.png"), ownerId);
        posterArchivedFile = createFile("poster-archived.png", "/files/activity_poster/poster-archived.png",
                POSTER_DIR.resolve("poster-archived.png"), ownerId);
        posterDraftFile = createFile("poster-draft.png", "/files/activity_poster/poster-draft.png",
                POSTER_DIR.resolve("poster-draft.png"), ownerId);
        traversalFile = createFile("traversal.png", "/files/activity_result/traversal.png",
                Paths.get("target/file-access-test/activity_result/../../application-local.yml").toAbsolutePath(),
                ownerId);

        jdbcTemplate.update("INSERT INTO activity_result(activity_id,file_id) VALUES(?,?)",
                publishedActivity, resultPublishedFile);
        jdbcTemplate.update("INSERT INTO activity_result(activity_id,file_id) VALUES(?,?)",
                cancelledActivity, resultCancelledFile);
        jdbcTemplate.update("INSERT INTO activity_result(activity_id,file_id) VALUES(?,?)",
                archivedActivity, resultArchivedFile);
        jdbcTemplate.update("INSERT INTO activity_result(activity_id,file_id) VALUES(?,?)",
                publishedActivity, traversalFile);
        jdbcTemplate.update("UPDATE activity SET poster_file_id=? WHERE id=?", posterPublishedFile, publishedActivity);
        jdbcTemplate.update("UPDATE activity SET poster_file_id=? WHERE id=?", posterCancelledFile, cancelledActivity);
        jdbcTemplate.update("UPDATE activity SET poster_file_id=? WHERE id=?", posterArchivedFile, archivedActivity);
        jdbcTemplate.update("UPDATE activity SET poster_file_id=? WHERE id=?", posterDraftFile, draftActivity);
    }

    @AfterAll
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity_result WHERE activity_id=?", aid);
        }
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long fid : fileIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE id=?", fid);
        }
        for (long uid : userIds) {
            redisCache.deleteByPattern(Constants.LOGIN_TOKEN_KEY + uid + ":*");
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", uid);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        try {
            if (Files.exists(RESULT_DIR)) {
                Files.walk(RESULT_DIR).sorted((a, b) -> b.compareTo(a)).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (Exception ignored) {}
                });
            }
            if (Files.exists(POSTER_DIR)) {
                Files.walk(POSTER_DIR).sorted((a, b) -> b.compareTo(a)).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (Exception ignored) {}
                });
            }
            Files.deleteIfExists(ROOT);
        } catch (Exception ignored) {
        }
    }

    private long createUser(String roleCode, String prefix) {
        int s = SEQ.incrementAndGet();
        String username = prefix + s;
        jdbcTemplate.update("INSERT INTO sys_user(username,password,real_name,status,must_change_password) "
                        + "VALUES(?,?,?,1,0)",
                username, passwordEncoder.encode(PASSWORD), "QA 文件访问" + s);
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM builtin_global_role WHERE role_code=?", Long.class, roleCode);
        jdbcTemplate.update("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',?,?)", uid, roleId);
        userIds.add(uid);
        return uid;
    }

    private String usernameOf(long userId) {
        return jdbcTemplate.queryForObject("SELECT username FROM sys_user WHERE id=?", String.class, userId);
    }

    private long createActivity(long creatorId, int status, String name) {
        int s = SEQ.incrementAndGet();
        LocalDateTime now = LocalDateTime.now();
        jdbcTemplate.update("INSERT INTO activity(activity_name,type_id,description,location,start_time,end_time,"
                        + "signup_start_time,signup_end_time,max_participants,status,creator_id) "
                        + "VALUES(?,1,'QA','QA',?,?,?,?,100,?,?)",
                name + s, FMT.format(now.plusDays(1)), FMT.format(now.plusDays(2)),
                FMT.format(now.minusDays(1)), FMT.format(now.plusHours(12)), status, creatorId);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name + s);
        activityIds.add(id);
        return id;
    }

    private long createFile(String originalName, String url, Path storagePath, long uploaderId) {
        jdbcTemplate.update("INSERT INTO sys_file(original_name,storage_name,storage_path,route_kind,content_type,file_size,uploader_id) "
                        + "VALUES(?,?,?,?,?,?,?)",
                originalName, storagePath.getFileName().toString(),
                storagePath.toAbsolutePath().normalize().toString(), url.split("/")[2], "image/png", IMAGE.length, uploaderId);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM sys_file WHERE url=?", Long.class, url);
        fileIds.add(id);
        return id;
    }

    private MvcResult getFile(long fileId, String token) throws Exception {
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request =
                get("/api/files/" + fileId);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mockMvc.perform(request).andReturn();
    }

    private MvcResult getSigned(String url) throws Exception {
        return mockMvc.perform(get(url)).andReturn();
    }

    @Test
    void 未登录访问成果和海报均被拒绝() throws Exception {
        assertEquals(401, getFile(resultPublishedFile, null).getResponse().getStatus());
        assertEquals(401, getFile(posterPublishedFile, null).getResponse().getStatus());
        MvcResult invalid = mockMvc.perform(get("/api/files/" + resultPublishedFile)
                .queryParam("expires", "1").queryParam("signature", "bad")).andReturn();
        assertEquals(401, invalid.getResponse().getStatus());
    }

    @Test
    void 管理员可按业务权限读取成果和海报() throws Exception {
        MvcResult result = getFile(resultPublishedFile, adminToken);
        assertEquals(200, result.getResponse().getStatus());
        assertEquals("image/png", result.getResponse().getContentType());
        assertEquals("nosniff", result.getResponse().getHeader("X-Content-Type-Options"));
        assertEquals(IMAGE.length, result.getResponse().getContentAsByteArray().length);

        assertEquals(200, getFile(posterPublishedFile, adminToken).getResponse().getStatus());
        assertEquals(200, getFile(posterDraftFile, adminToken).getResponse().getStatus());
    }

    @Test
    void 负责人只能读取本人活动文件() throws Exception {
        assertEquals(200, getFile(resultPublishedFile, ownerToken).getResponse().getStatus());
        assertEquals(200, getFile(posterPublishedFile, ownerToken).getResponse().getStatus());
        assertEquals(403, getFile(resultPublishedFile, otherOwnerToken).getResponse().getStatus());
        assertEquals(403, getFile(posterPublishedFile, otherOwnerToken).getResponse().getStatus());
    }

    @Test
    void 学生按现有活动状态读取成果和海报() throws Exception {
        assertEquals(200, getFile(resultPublishedFile, studentToken).getResponse().getStatus());
        assertEquals(403, getFile(resultCancelledFile, studentToken).getResponse().getStatus());
        assertEquals(200, getFile(resultArchivedFile, studentToken).getResponse().getStatus());
        assertEquals(200, getFile(posterPublishedFile, studentToken).getResponse().getStatus());
        assertEquals(200, getFile(posterCancelledFile, studentToken).getResponse().getStatus());
        assertEquals(200, getFile(posterArchivedFile, studentToken).getResponse().getStatus());
        assertEquals(403, getFile(posterDraftFile, studentToken).getResponse().getStatus());
    }

    @Test
    void 不存在的文件返回404_路径穿越无法读取() throws Exception {
        assertEquals(404, getFile(99999999L, adminToken).getResponse().getStatus());
        assertEquals(404, getFile(traversalFile, adminToken).getResponse().getStatus());
    }

    @Test
    void 签名URL可由图片组件匿名读取且不携带JWT() throws Exception {
        MvcResult list = mockMvc.perform(get("/api/activity/" + publishedActivity + "/result/list")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andReturn();
        JsonNode root = objectMapper.readTree(list.getResponse().getContentAsString(StandardCharsets.UTF_8));
        String resultUrl = null;
        for (JsonNode row : root.path("data")) {
            if (row.path("fileId").asLong() == resultPublishedFile) {
                resultUrl = row.path("url").asText();
            }
        }
        assertTrue(resultUrl != null && resultUrl.startsWith("/api/files/")
                && resultUrl.contains("expires=") && resultUrl.contains("signature="), resultUrl);
        assertTrue(!resultUrl.contains("Bearer") && !resultUrl.contains("token"), resultUrl);
        MvcResult signed = getSigned(resultUrl);
        assertEquals(200, signed.getResponse().getStatus());
        assertEquals(IMAGE.length, signed.getResponse().getContentAsByteArray().length);

        MvcResult detail = mockMvc.perform(get("/api/activity/" + publishedActivity)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andReturn();
        JsonNode detailData = objectMapper.readTree(
                detail.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        String posterUrl = detailData.path("posterUrl").asText();
        assertTrue(posterUrl.startsWith("/api/files/") && posterUrl.contains("signature="), posterUrl);
        assertEquals(200, getSigned(posterUrl).getResponse().getStatus());
    }

    @Test
    void 旧静态路径不再提供文件() throws Exception {
        MvcResult result = mockMvc.perform(get("/files/activity_result/result-published.png")).andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(!body.contains("PNG") && (body.contains("\"code\":401") || body.contains("\"code\":403")), body);
    }
}
