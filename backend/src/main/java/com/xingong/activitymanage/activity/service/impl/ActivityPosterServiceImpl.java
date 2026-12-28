package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.service.ActivityPosterService;
import com.xingong.activitymanage.activity.vo.ActivityPosterVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.common.util.ImageFileValidator;
import com.xingong.activitymanage.system.entity.SysFile;
import com.xingong.activitymanage.system.mapper.SysFileMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;
import java.util.UUID;

/**
 * 活动海报服务实现（本地文件系统存储，复用 sys_file）。
 *
 * <p>与成果照片的隔离方式：
 * <ul>
 *   <li>独立上传目录 upload/activity_poster，独立访问前缀 /files/activity_poster/</li>
 *   <li>独立关联字段 activity.poster_file_id，不写 activity_result</li>
 *   <li>绑定前校验文件 URL 前缀，成果照片文件无法被当作海报挂载</li>
 * </ul></p>
 */
@Service
public class ActivityPosterServiceImpl implements ActivityPosterService {

    /** 单文件大小上限：5MB（海报只用于展示，不需要原图级别） */
    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;

    private static final String POSTER_URL_PREFIX = "/files/activity_poster/";

    private final ActivityMapper activityMapper;
    private final ActivityOrganizationService organizations;
    private final SysFileMapper sysFileMapper;

    @Value("${file.poster-upload-dir:upload/activity_poster}")
    private String posterUploadDir;

    public ActivityPosterServiceImpl(ActivityMapper activityMapper, ActivityOrganizationService organizations, SysFileMapper sysFileMapper) {
        this.activityMapper = activityMapper;
        this.organizations = organizations;
        this.sysFileMapper = sysFileMapper;
    }

    @Override
    @Transactional
    public ActivityPosterVO upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("文件为空");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException("海报图片不能超过5MB");
        }
        byte[] bytes = readBytes(file);
        ImageFileValidator.validate(file, bytes);

        String storageName = generateStorageName(file.getOriginalFilename());
        String storagePath = posterUploadDir + "/" + storageName;
        writeToDisk(storagePath, bytes);

        try {
            SysFile sysFile = new SysFile();
            sysFile.setOriginalName(file.getOriginalFilename());
            sysFile.setStorageName(storageName);
            sysFile.setStoragePath(storagePath);
            sysFile.setUrl(POSTER_URL_PREFIX + storageName);
            sysFile.setContentType(file.getContentType());
            sysFile.setFileSize((long) bytes.length);
            sysFile.setUploaderId(SecurityUtils.getUserId());
            sysFileMapper.insert(sysFile);

            ActivityPosterVO vo = new ActivityPosterVO();
            vo.setFileId(sysFile.getId());
            vo.setUrl(sysFile.getUrl());
            vo.setOriginalName(sysFile.getOriginalName());
            vo.setContentType(sysFile.getContentType());
            vo.setFileSize(sysFile.getFileSize());
            return vo;
        } catch (RuntimeException e) {
            // 数据库写入失败时清理已落盘文件，避免孤儿文件（事务会回滚 DB 行）
            deleteDiskFileQuietly(storagePath);
            throw e;
        }
    }

    @Override
    @Transactional
    public void attach(Long activityId, Long fileId) {
        Activity activity = requireWritableForUpdate(activityId);
        if (fileId == null) {
            throw new BusinessException("海报文件不能为空");
        }
        if (Objects.equals(activity.getPosterFileId(), fileId)) {
            return;
        }

        SysFile posterFile = sysFileMapper.selectByIdForUpdate(fileId);
        requireUsablePosterFile(posterFile);

        Long referencedBy = activityMapper.selectActivityIdByPosterFileId(fileId);
        if (referencedBy != null && !Objects.equals(referencedBy, activityId)) {
            throw new BusinessException("该海报已被其他活动使用");
        }

        Long oldFileId = activity.getPosterFileId();
        try {
            activityMapper.updatePoster(activityId, fileId);
        } catch (DuplicateKeyException e) {
            // 唯一索引兜底：并发下另一活动抢先绑定了同一张海报
            throw new BusinessException("该海报已被其他活动使用");
        }

        if (oldFileId != null && !Objects.equals(oldFileId, fileId)) {
            deletePosterFile(oldFileId);
        }
    }

    @Override
    @Transactional
    public void remove(Long activityId) {
        Activity activity = requireWritableForUpdate(activityId);
        Long oldFileId = activity.getPosterFileId();
        if (oldFileId == null) {
            return;
        }
        activityMapper.updatePoster(activityId, null);
        deletePosterFile(oldFileId);
    }

    @Override
    @Transactional
    public void deleteUnattached(Long fileId) {
        SysFile posterFile = sysFileMapper.selectByIdForUpdate(fileId);
        requireUsablePosterFile(posterFile);
        Long referencedBy = activityMapper.selectActivityIdByPosterFileId(fileId);
        if (referencedBy != null) {
            throw new BusinessException("海报已被活动使用，不能直接删除");
        }
        deletePosterFile(fileId);
    }

    // ---------- 权限与校验 ----------

    private Activity requireWritableForUpdate(Long activityId) {
        Activity activity = activityMapper.selectByIdForUpdate(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        organizations.requireWrite(activity);
        if (activity.getStatus() != null && activity.getStatus() == ActivityStatus.ARCHIVED) {
            throw new BusinessException("活动已归档，无法修改海报");
        }
        return activity;
    }

    /**
     * 只允许操作「海报上传目录」里的文件：
     * 上传者本人（或管理员）上传，且 URL 前缀属于海报目录。
     * 这样成果照片 / 课表文件等 sys_file 记录无法被当作海报挂到活动上。
     */
    private void requireUsablePosterFile(SysFile file) {
        if (file == null) {
            throw new BusinessException("海报文件不存在");
        }
        if (file.getUrl() == null || !file.getUrl().startsWith(POSTER_URL_PREFIX)) {
            throw new BusinessException("该文件不是活动海报");
        }
        if (!Objects.equals(file.getUploaderId(), SecurityUtils.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权使用该海报文件");
        }
    }

    // ---------- 文件处理 ----------

    /** 删除海报文件记录与磁盘文件；调用前必须保证活动已不再引用它 */
    private void deletePosterFile(Long fileId) {
        SysFile file = sysFileMapper.selectByIdForUpdate(fileId);
        if (file == null) {
            return;
        }
        if (file.getUrl() == null || !file.getUrl().startsWith(POSTER_URL_PREFIX)) {
            // 历史脏数据：只解除关联，不冒险删除非海报文件
            return;
        }
        sysFileMapper.deleteById(fileId);
        if (file.getStoragePath() != null) {
            deleteDiskFileQuietly(file.getStoragePath());
        }
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new BusinessException("文件读取失败");
        }
    }

    private String extractExt(String filename) {
        if (filename == null) {
            return "";
        }
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            return "";
        }
        return filename.substring(idx + 1).toLowerCase();
    }

    private String generateStorageName(String originalName) {
        String ext = extractExt(originalName);
        return UUID.randomUUID().toString().replace("-", "") + (ext.isEmpty() ? "" : "." + ext);
    }

    private void writeToDisk(String storagePath, byte[] bytes) {
        try {
            Path dir = Paths.get(posterUploadDir);
            Files.createDirectories(dir);
            Files.write(Paths.get(storagePath), bytes);
        } catch (IOException e) {
            throw new BusinessException("文件保存失败");
        }
    }

    private void deleteDiskFileQuietly(String storagePath) {
        try {
            Files.deleteIfExists(Paths.get(storagePath));
        } catch (IOException ignored) {
            // 磁盘清理失败不影响业务；数据库记录已处理
        }
    }
}
