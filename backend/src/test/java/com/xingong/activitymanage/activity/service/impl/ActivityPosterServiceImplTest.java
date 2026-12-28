package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.activity.mapper.ActivityOrganizationMapper;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;

import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.vo.ActivityPosterVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.system.entity.SysFile;
import com.xingong.activitymanage.system.mapper.SysFileMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 活动海报服务单元测试（不依赖数据库）。
 *
 * <p>覆盖：格式/大小校验、上传落盘、归属与文件来源校验、替换/移除、
 * 已绑定文件不允许直接删除。列表/详情的 posterUrl 映射由
 * {@link ActivityPosterIntegrationTest} 在已执行海报迁移的库上验证。</p>
 */
class ActivityPosterServiceImplTest {

    private static final long OWNER_ID = 101L;
    private static final long OTHER_OWNER_ID = 102L;
    private static final long ACTIVITY_ID = 201L;
    private static final long OTHER_ACTIVITY_ID = 202L;

    private ActivityMapper activityMapper;
    private SysFileMapper sysFileMapper;
    private ActivityPosterServiceImpl service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        activityMapper = mock(ActivityMapper.class);
        sysFileMapper = mock(SysFileMapper.class);
        service = new ActivityPosterServiceImpl(activityMapper,
                new ActivityOrganizationService(
                        mock(ActivityOrganizationMapper.class),
                        mock(OrganizationPermissionService.class)), sysFileMapper);
        ReflectionTestUtils.setField(service, "posterUploadDir", tempDir.toString());
        login(OWNER_ID, "ACTIVITY_OWNER");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ---------- 上传校验 ----------

    @Test
    void 上传拒绝非图片扩展名() {
        BusinessException ex = assertThrows(BusinessException.class, () ->
                service.upload(file("poster.gif", "image/gif", "x".getBytes(StandardCharsets.UTF_8))));
        assertEquals("仅支持 jpg/png/webp 格式图片", ex.getMessage());
        verify(sysFileMapper, never()).insert(any());
    }

    @Test
    void 上传拒绝超过5MB的图片() {
        byte[] big = new byte[5 * 1024 * 1024 + 1];
        BusinessException ex = assertThrows(BusinessException.class, () ->
                service.upload(file("poster.jpg", "image/jpeg", big)));
        assertEquals("海报图片不能超过5MB", ex.getMessage());
        verify(sysFileMapper, never()).insert(any());
    }

    @Test
    void 上传拒绝不匹配的ContentType() {
        BusinessException ex = assertThrows(BusinessException.class, () ->
                service.upload(file("poster.png", "text/plain", "x".getBytes(StandardCharsets.UTF_8))));
        assertEquals("仅支持 jpg/png/webp 格式图片", ex.getMessage());
    }

    @Test
    void 上传拒绝扩展名与图片内容不匹配() {
        BusinessException ex = assertThrows(BusinessException.class, () ->
                service.upload(rawFile("poster.png", "image/png",
                        "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8))));
        assertEquals("图片内容与文件格式不匹配", ex.getMessage());
        verify(sysFileMapper, never()).insert(any());
    }

    @Test
    void 原始文件名路径穿越不会写出海报目录() {
        doAnswer(inv -> {
            SysFile f = inv.getArgument(0);
            f.setId(901L);
            return 1;
        }).when(sysFileMapper).insert(any(SysFile.class));

        ActivityPosterVO vo = service.upload(file("../../escape.png", "image/png", new byte[]{1}));
        String relative = vo.getUrl().substring("/files/activity_poster/".length());
        assertFalse(relative.contains(".."));
        assertFalse(vo.getUrl().contains(".."));
        assertTrue(Files.exists(tempDir.resolve(relative)));
    }

    @Test
    void 上传成功写入海报目录并返回可访问地址() {
        doAnswer(inv -> {
            SysFile f = inv.getArgument(0);
            f.setId(900L);
            return 1;
        }).when(sysFileMapper).insert(any(SysFile.class));

        ActivityPosterVO vo = service.upload(
                file("poster.jpg", "image/jpeg", "fake-image".getBytes(StandardCharsets.UTF_8)));

        assertEquals(900L, vo.getFileId());
        assertTrue(vo.getUrl().startsWith("/files/activity_poster/"));
        assertTrue(Files.exists(tempDir.resolve(vo.getUrl().substring("/files/activity_poster/".length()))));

        org.mockito.ArgumentCaptor<SysFile> captor =
                org.mockito.ArgumentCaptor.forClass(SysFile.class);
        verify(sysFileMapper).insert(captor.capture());
        assertEquals(OWNER_ID, captor.getValue().getUploaderId());
        assertEquals("poster.jpg", captor.getValue().getOriginalName());
    }

    // ---------- 绑定 / 替换 / 移除 ----------

    @Test
    void 不能操作他人创建的活动() {
        when(activityMapper.selectByIdForUpdate(ACTIVITY_ID)).thenReturn(activity(OTHER_OWNER_ID, null));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.attach(ACTIVITY_ID, 900L));
        assertEquals("无权操作该活动", ex.getMessage());
        verify(activityMapper, never()).updatePoster(any(), any());
    }

    @Test
    void 不能把成果照片当作海报绑定() {
        when(activityMapper.selectByIdForUpdate(ACTIVITY_ID)).thenReturn(activity(OWNER_ID, null));
        SysFile resultFile = sysFile(900L, OWNER_ID, "/files/activity_result/abc.jpg");
        when(sysFileMapper.selectByIdForUpdate(900L)).thenReturn(resultFile);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.attach(ACTIVITY_ID, 900L));
        assertEquals("该文件不是活动海报", ex.getMessage());
    }

    @Test
    void 不能绑定他人上传的海报文件() {
        when(activityMapper.selectByIdForUpdate(ACTIVITY_ID)).thenReturn(activity(OWNER_ID, null));
        when(sysFileMapper.selectByIdForUpdate(900L)).thenReturn(sysFile(900L, OTHER_OWNER_ID, "/files/activity_poster/a.jpg"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.attach(ACTIVITY_ID, 900L));
        assertEquals("无权使用该海报文件", ex.getMessage());
    }

    @Test
    void 不能绑定已被其他活动占用的海报() {
        when(activityMapper.selectByIdForUpdate(ACTIVITY_ID)).thenReturn(activity(OWNER_ID, null));
        when(sysFileMapper.selectByIdForUpdate(900L)).thenReturn(sysFile(900L, OWNER_ID, "/files/activity_poster/a.jpg"));
        when(activityMapper.selectActivityIdByPosterFileId(900L)).thenReturn(OTHER_ACTIVITY_ID);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.attach(ACTIVITY_ID, 900L));
        assertEquals("该海报已被其他活动使用", ex.getMessage());
    }

    @Test
    void 替换海报会解除旧文件并删除旧记录() {
        when(activityMapper.selectByIdForUpdate(ACTIVITY_ID)).thenReturn(activity(OWNER_ID, 800L));
        when(sysFileMapper.selectByIdForUpdate(900L)).thenReturn(sysFile(900L, OWNER_ID, "/files/activity_poster/new.jpg"));
        when(sysFileMapper.selectByIdForUpdate(800L)).thenReturn(sysFile(800L, OWNER_ID, "/files/activity_poster/old.jpg"));
        when(activityMapper.selectActivityIdByPosterFileId(900L)).thenReturn(null);

        service.attach(ACTIVITY_ID, 900L);

        verify(activityMapper).updatePoster(ACTIVITY_ID, 900L);
        verify(sysFileMapper).deleteById(800L);
        verify(sysFileMapper, never()).deleteById(900L);
    }

    @Test
    void 重复绑定同一海报是幂等的() {
        when(activityMapper.selectByIdForUpdate(ACTIVITY_ID)).thenReturn(activity(OWNER_ID, 900L));

        service.attach(ACTIVITY_ID, 900L);

        verify(activityMapper, never()).updatePoster(any(), any());
        verify(sysFileMapper, never()).deleteById(any());
    }

    @Test
    void 移除海报会清空关联并删除文件() {
        when(activityMapper.selectByIdForUpdate(ACTIVITY_ID)).thenReturn(activity(OWNER_ID, 800L));
        when(sysFileMapper.selectByIdForUpdate(800L)).thenReturn(sysFile(800L, OWNER_ID, "/files/activity_poster/old.jpg"));

        service.remove(ACTIVITY_ID);

        verify(activityMapper).updatePoster(ACTIVITY_ID, null);
        verify(sysFileMapper).deleteById(800L);
    }

    @Test
    void 已绑定活动的海报不能被直接删除() {
        when(sysFileMapper.selectByIdForUpdate(900L)).thenReturn(sysFile(900L, OWNER_ID, "/files/activity_poster/a.jpg"));
        when(activityMapper.selectActivityIdByPosterFileId(900L)).thenReturn(ACTIVITY_ID);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.deleteUnattached(900L));
        assertEquals("海报已被活动使用，不能直接删除", ex.getMessage());
        verify(sysFileMapper, never()).deleteById(any());
    }

    // ---------- 辅助 ----------

    private MockMultipartFile file(String name, String contentType, byte[] bytes) {
        return rawFile(name, contentType, withImageMagic(name, bytes));
    }

    private MockMultipartFile rawFile(String name, String contentType, byte[] bytes) {
        return new MockMultipartFile("file", name, contentType, bytes);
    }

    private byte[] withImageMagic(String name, byte[] bytes) {
        String ext = name == null || name.lastIndexOf('.') < 0
                ? "" : name.substring(name.lastIndexOf('.') + 1).toLowerCase();
        if ("jpg".equals(ext) || "jpeg".equals(ext)) {
            return concat(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, bytes);
        }
        if ("png".equals(ext)) {
            return concat(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, bytes);
        }
        if ("webp".equals(ext)) {
            return concat(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'}, bytes);
        }
        return bytes;
    }

    private byte[] concat(byte[] prefix, byte[] bytes) {
        byte[] result = new byte[prefix.length + bytes.length];
        System.arraycopy(prefix, 0, result, 0, prefix.length);
        System.arraycopy(bytes, 0, result, prefix.length, bytes.length);
        return result;
    }

    private Activity activity(long creatorId, Long posterFileId) {
        Activity activity = new Activity();
        activity.setId(ACTIVITY_ID);
        activity.setCreatorId(creatorId);
        activity.setStatus(0);
        activity.setPosterFileId(posterFileId);
        return activity;
    }

    private SysFile sysFile(long id, long uploaderId, String url) {
        SysFile file = new SysFile();
        file.setId(id);
        file.setUploaderId(uploaderId);
        file.setUrl(url);
        file.setStoragePath(tempDir.resolve("missing.jpg").toString());
        return file;
    }

    private void login(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("poster-unit");
        loginUser.setRoles(List.of(roles));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }
}
