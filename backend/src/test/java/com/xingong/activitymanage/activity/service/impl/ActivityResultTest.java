package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.service.ActivityResultService;
import com.xingong.activitymanage.activity.vo.ActivityResultVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 10 活动成果照片测试（上传/查询/删除，本地文件存储）。
 *
 * <p>通过 @TestPropertySource 将上传目录重定向到 target/p10-result，避免污染正式
 * upload/activity_result 目录。</p>
 */
@SpringBootTest
@TestPropertySource(properties = "file.result-upload-dir=target/p10-result")
class ActivityResultTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Path RESULT_DIR = Paths.get("target", "p10-result");

    @Autowired
    private ActivityResultService activityResultService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();

    // ---------- 数据准备 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p10ru" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P10测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    /** 已结束活动（D3 起成果照片要求活动已结束才能上传） */
    private long createActivity(int status, long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P10成果活动" + s;
        String start = LocalDateTime.now().minusDays(2).format(FMT);
        String end = LocalDateTime.now().minusDays(1).format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,1,'成果','慈溪校区',?,?,NULL,?,100,?,?)",
                name, start, end, start, status, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p10r");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private MockMultipartFile image(String name, String contentType, byte[] content) {
        return rawImage(name, contentType, withImageMagic(name, content));
    }

    private MockMultipartFile rawImage(String name, String contentType, byte[] content) {
        return new MockMultipartFile("file", name, contentType, content);
    }

    /** 测试夹具：为允许扩展名补上真实图片文件头，便于通过内容魔数校验。 */
    private byte[] withImageMagic(String name, byte[] content) {
        String ext = name == null || name.lastIndexOf('.') < 0
                ? "" : name.substring(name.lastIndexOf('.') + 1).toLowerCase();
        if ("jpg".equals(ext) || "jpeg".equals(ext)) {
            if (content.length >= 3 && (content[0] & 0xFF) == 0xFF
                    && (content[1] & 0xFF) == 0xD8 && (content[2] & 0xFF) == 0xFF) {
                return content;
            }
            return concat(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, content);
        }
        if ("png".equals(ext)) {
            return concat(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, content);
        }
        if ("webp".equals(ext)) {
            return concat(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'}, content);
        }
        return content;
    }

    private byte[] concat(byte[] prefix, byte[] content) {
        byte[] result = new byte[prefix.length + content.length];
        System.arraycopy(prefix, 0, result, 0, prefix.length);
        System.arraycopy(content, 0, result, prefix.length, content.length);
        return result;
    }

    private String storagePathOf(long fileId) {
        return jdbcTemplate.queryForObject(
                "SELECT storage_path FROM sys_file WHERE id=?", String.class, fileId);
    }

    // ---------- 清理 ----------

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity_result WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE uploader_id=?", uid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        activityIds.clear();
        userIds.clear();
        deleteDir(RESULT_DIR);
        SecurityContextHolder.clearContext();
    }

    private void deleteDir(Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    // ---------- 上传 ----------

    @Test
    void owner上传自己活动() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityResultVO vo = activityResultService.upload(activityId, image("photo.jpg", "image/jpeg", new byte[]{1, 2, 3}));
        assertNotNull(vo.getId());
        assertNotNull(vo.getUrl());
        assertTrue(vo.getUrl().startsWith("/files/activity_result/"));

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_result WHERE activity_id=?", Long.class, activityId);
        assertEquals(1L, count);
    }

    @Test
    void owner上传其他活动失败() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(2, otherOwnerId);

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertThrows(BusinessException.class,
                () -> activityResultService.upload(activityId, image("photo.jpg", "image/jpeg", new byte[]{1})));
    }

    @Test
    void admin上传() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);
        long adminId = createUser();

        setAuth(adminId, "ADMIN");
        ActivityResultVO vo = activityResultService.upload(activityId, image("a.png", "image/png", new byte[]{1, 2}));
        assertNotNull(vo.getId());
    }

    @Test
    void 未发布活动不可上传成果() {
        long ownerId = createUser();
        setAuth(ownerId, "ACTIVITY_OWNER");

        // 草稿（0）与待审核（1）都还没有发布，不应产生成果记录
        BusinessException draftEx = assertThrows(BusinessException.class,
                () -> activityResultService.upload(createActivity(0, ownerId),
                        image("a.jpg", "image/jpeg", new byte[]{1})));
        assertEquals("活动尚未发布，无法上传成果", draftEx.getMessage());

        BusinessException pendingEx = assertThrows(BusinessException.class,
                () -> activityResultService.upload(createActivity(1, ownerId),
                        image("a.jpg", "image/jpeg", new byte[]{1})));
        assertEquals("活动尚未发布，无法上传成果", pendingEx.getMessage());
    }

    @Test
    void student上传失败() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);
        long studentUserId = createUser();

        setAuth(studentUserId, "STUDENT");
        assertThrows(BusinessException.class,
                () -> activityResultService.upload(activityId, image("photo.jpg", "image/jpeg", new byte[]{1})));
    }

    @Test
    void 合法jpg_png_webp() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);
        setAuth(ownerId, "ACTIVITY_OWNER");

        activityResultService.upload(activityId, image("a.jpg", "image/jpeg", new byte[]{1}));
        activityResultService.upload(activityId, image("b.png", "image/png", new byte[]{1}));
        activityResultService.upload(activityId, image("c.webp", "image/webp", new byte[]{1}));

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_result WHERE activity_id=?", Long.class, activityId);
        assertEquals(3L, count);
    }

    @Test
    void 非法文件类型() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);
        setAuth(ownerId, "ACTIVITY_OWNER");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityResultService.upload(activityId, image("evil.exe", "application/octet-stream", new byte[]{1})));
        assertEquals("仅支持 jpg/png/webp 格式图片", ex.getMessage());
    }

    @Test
    void 扩展名与图片内容不匹配拒绝() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);
        setAuth(ownerId, "ACTIVITY_OWNER");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityResultService.upload(activityId,
                        rawImage("fake.png", "image/png",
                                "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8))));
        assertEquals("图片内容与文件格式不匹配", ex.getMessage());
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_result WHERE activity_id=?", Long.class, activityId));
    }

    @Test
    void 原始文件名路径穿越不会写出上传目录() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);
        setAuth(ownerId, "ACTIVITY_OWNER");

        ActivityResultVO vo = activityResultService.upload(activityId,
                image("../../escape.png", "image/png", new byte[]{1, 2}));
        String storagePath = storagePathOf(vo.getFileId());
        assertTrue(storagePath.contains("p10-result"));
        assertEquals(-1, storagePath.indexOf(".."));
    }

    @Test
    void 超大文件() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);
        setAuth(ownerId, "ACTIVITY_OWNER");

        byte[] big = new byte[11 * 1024 * 1024];
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityResultService.upload(activityId, image("big.png", "image/png", big)));
        assertEquals("文件大小不能超过10MB", ex.getMessage());
    }

    // ---------- 查询 ----------

    @Test
    void 成果列表() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);
        setAuth(ownerId, "ACTIVITY_OWNER");
        activityResultService.upload(activityId, image("a.jpg", "image/jpeg", new byte[]{1}));
        activityResultService.upload(activityId, image("b.png", "image/png", new byte[]{1}));

        List<ActivityResultVO> list = activityResultService.list(activityId);
        assertEquals(2, list.size());
    }

    @Test
    void 学生查看已发布活动成果() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);
        setAuth(ownerId, "ACTIVITY_OWNER");
        activityResultService.upload(activityId, image("a.jpg", "image/jpeg", new byte[]{1}));

        long studentUserId = createUser();
        setAuth(studentUserId, "STUDENT");
        List<ActivityResultVO> list = activityResultService.list(activityId);
        assertEquals(1, list.size());
    }

    // ---------- 删除 ----------

    @Test
    void owner删除自己活动成果() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);
        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityResultVO vo = activityResultService.upload(activityId, image("a.jpg", "image/jpeg", new byte[]{1}));
        String storagePath = storagePathOf(vo.getFileId());
        assertTrue(Files.exists(Paths.get(storagePath)), "磁盘文件应存在");

        activityResultService.delete(vo.getId());

        Long resultCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_result WHERE id=?", Long.class, vo.getId());
        Long fileCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_file WHERE id=?", Long.class, vo.getFileId());
        assertEquals(0L, resultCount, "activity_result 记录应删除");
        assertEquals(0L, fileCount, "sys_file 记录应删除");
        assertFalse(Files.exists(Paths.get(storagePath)), "磁盘文件应删除");
    }

    @Test
    void owner删除其他活动成果失败() {
        long ownerId = createUser();
        long otherOwnerId = createUser();
        long activityId = createActivity(2, otherOwnerId);
        setAuth(otherOwnerId, "ACTIVITY_OWNER");
        ActivityResultVO vo = activityResultService.upload(activityId, image("a.jpg", "image/jpeg", new byte[]{1}));

        setAuth(ownerId, "ACTIVITY_OWNER");
        assertThrows(BusinessException.class, () -> activityResultService.delete(vo.getId()));
    }

    @Test
    void admin删除() {
        long ownerId = createUser();
        long activityId = createActivity(2, ownerId);
        setAuth(ownerId, "ACTIVITY_OWNER");
        ActivityResultVO vo = activityResultService.upload(activityId, image("a.jpg", "image/jpeg", new byte[]{1}));

        long adminId = createUser();
        setAuth(adminId, "ADMIN");
        activityResultService.delete(vo.getId());

        Long resultCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_result WHERE id=?", Long.class, vo.getId());
        assertEquals(0L, resultCount);
    }
}
