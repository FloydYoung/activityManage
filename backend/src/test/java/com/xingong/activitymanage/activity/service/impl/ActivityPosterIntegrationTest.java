package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.dto.ActivityCreateDTO;
import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.service.ActivityPosterService;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.vo.ActivityDetailVO;
import com.xingong.activitymanage.activity.vo.ActivityPosterVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.security.LoginUser;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 活动海报数据库集成测试。
 *
 * <p><b>前置条件</b>：数据库必须已执行 {@code db/migration_v3_activity_poster.sql}。
 * 未执行时本测试通过 JUnit Assumption 跳过，并在输出中提示原因，
 * 不会静默通过，也不需要测试自行执行 DDL。</p>
 *
 * <p>覆盖：上传→创建活动绑定→详情/列表返回 posterUrl→替换→移除→旧文件清理、
 * 无海报活动的向后兼容。</p>
 */
@SpringBootTest
@TestPropertySource(properties = "file.poster-upload-dir=target/poster-it")
class ActivityPosterIntegrationTest {

    private static final AtomicInteger SEQ =
            new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private ActivityPosterService activityPosterService;

    @Autowired
    private ActivityService activityService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private long ownerId;

    @BeforeEach
    void setUp() {
        Integer columns = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'activity' "
                        + "AND column_name = 'poster_file_id'",
                Integer.class);
        Assumptions.assumeTrue(columns != null && columns > 0,
                "未执行 db/migration_v3_activity_poster.sql，跳过海报数据库测试");

        ownerId = createUser("poster_it_owner");
        login(ownerId);
    }

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity WHERE id = ?", aid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE uploader_id = ?", uid);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", uid);
        }
        activityIds.clear();
        userIds.clear();
    }

    @Test
    void 创建绑定替换移除海报并在详情与列表返回真实地址() {
        ActivityPosterVO first = upload("first.jpg");
        long activityId = createActivity("海报集成一", first.getFileId());
        activityIds.add(activityId);

        // 创建时绑定：详情与列表都能拿到海报地址
        ActivityDetailVO detail = activityService.getDetail(activityId);
        assertEquals(first.getUrl(), detail.getPosterUrl());
        assertEquals(first.getFileId(), detail.getPosterFileId());

        PageResult<ActivityVO> page = activityService.page(new ActivityQuery());
        ActivityVO row = page.getRows().stream()
                .filter(item -> item.getId().equals(activityId))
                .findFirst().orElseThrow();
        assertEquals(first.getUrl(), row.getPosterUrl());

        // 替换：旧文件记录被清理，活动指向新文件
        ActivityPosterVO second = upload("second.png");
        activityPosterService.attach(activityId, second.getFileId());

        assertEquals(second.getUrl(), activityService.getDetail(activityId).getPosterUrl());
        assertEquals(0, countSysFile(first.getFileId()), "旧海报记录应被删除");
        assertEquals(1, countSysFile(second.getFileId()));

        // 移除：关联清空、文件删除
        activityPosterService.remove(activityId);

        assertNull(activityService.getDetail(activityId).getPosterUrl());
        assertNull(activityService.getDetail(activityId).getPosterFileId());
        assertEquals(0, countSysFile(second.getFileId()), "移除后海报记录应被删除");
    }

    @Test
    void 无海报的历史活动仍可正常查询与展示() {
        long activityId = createActivity("海报集成二", null);
        activityIds.add(activityId);

        ActivityDetailVO detail = activityService.getDetail(activityId);
        assertNull(detail.getPosterUrl());
        assertNotNull(activityService.page(new ActivityQuery()));
    }

    @Test
    void 上传成功后未绑定文件可被清理() {
        ActivityPosterVO poster = upload("orphan.jpg");
        assertTrue(poster.getUrl().startsWith("/files/activity_poster/"));
        assertEquals(1, countSysFile(poster.getFileId()));

        activityPosterService.deleteUnattached(poster.getFileId());
        assertEquals(0, countSysFile(poster.getFileId()));
    }

    // ---------- 辅助 ----------

    private ActivityPosterVO upload(String name) {
        String ext = name.substring(name.lastIndexOf('.') + 1);
        String contentType = "png".equals(ext) ? "image/png" : "image/jpeg";
        byte[] prefix = "png".equals(ext)
                ? new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}
                : new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
        byte[] tail = ("fake-" + name).getBytes(StandardCharsets.UTF_8);
        byte[] bytes = new byte[prefix.length + tail.length];
        System.arraycopy(prefix, 0, bytes, 0, prefix.length);
        System.arraycopy(tail, 0, bytes, prefix.length, tail.length);
        MockMultipartFile file = new MockMultipartFile("file", name, contentType, bytes);
        return activityPosterService.upload(file);
    }

    private long createActivity(String name, Long posterFileId) {
        LocalDateTime start = LocalDateTime.now().plusDays(1);
        ActivityCreateDTO dto = new ActivityCreateDTO();
        dto.setActivityName(name + "-" + SEQ.incrementAndGet());
        dto.setTypeId(1L);
        dto.setDescription("海报集成测试");
        dto.setLocation("慈溪校区");
        dto.setStartTime(start);
        dto.setEndTime(start.plusHours(2));
        dto.setSignupStartTime(LocalDateTime.now());
        dto.setSignupEndTime(start.minusHours(1));
        dto.setMaxParticipants(50);
        dto.setPosterFileId(posterFileId);
        return activityService.create(dto);
    }

    private long createUser(String prefix) {
        int s = SEQ.incrementAndGet();
        String username = prefix + s;
        jdbcTemplate.update(
                "INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "海报集成用户");
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, username);
        userIds.add(id);
        return id;
    }

    private int countSysFile(long fileId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_file WHERE id = ?", Integer.class, fileId);
        return count == null ? 0 : count;
    }

    private void login(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("poster-it");
        loginUser.setRoles(List.of("ACTIVITY_OWNER"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }
}
