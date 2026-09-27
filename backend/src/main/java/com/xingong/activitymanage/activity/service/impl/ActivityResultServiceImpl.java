package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.ActivityResult;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.ActivityResultMapper;
import com.xingong.activitymanage.activity.service.ActivityResultService;
import com.xingong.activitymanage.activity.vo.ActivityResultVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.entity.SysFile;
import com.xingong.activitymanage.system.mapper.SysFileMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 活动成果照片服务实现（本地文件系统存储）
 */
@Service
public class ActivityResultServiceImpl implements ActivityResultService {

    /** 单文件大小上限：10MB */
    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;

    private final ActivityMapper activityMapper;
    private final ActivityResultMapper activityResultMapper;
    private final SysFileMapper sysFileMapper;

    @Value("${file.result-upload-dir:upload/activity_result}")
    private String resultUploadDir;

    public ActivityResultServiceImpl(ActivityMapper activityMapper,
                                     ActivityResultMapper activityResultMapper,
                                     SysFileMapper sysFileMapper) {
        this.activityMapper = activityMapper;
        this.activityResultMapper = activityResultMapper;
        this.sysFileMapper = sysFileMapper;
    }

    @Override
    @Transactional
    public ActivityResultVO upload(Long activityId, MultipartFile file) {
        Activity activity = requireWritable(activityId);
        // 前置条件（UC-15）：活动结束后才能上传成果照片（按结束时间判定，不用状态机，避免定时任务延迟窗口）
        LocalDateTime endTime = activity.getEndTime();
        if (endTime == null) {
            throw new BusinessException("活动结束时间未设置，无法上传成果");
        }
        if (LocalDateTime.now().isBefore(endTime)) {
            throw new BusinessException("活动尚未结束，无法上传成果");
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException("文件为空");
        }
        validateImage(file);
        byte[] bytes = readBytes(file);
        if (bytes.length > MAX_FILE_SIZE) {
            throw new BusinessException("文件大小不能超过10MB");
        }

        String storageName = generateStorageName(file.getOriginalFilename());
        String storagePath = resultUploadDir + "/" + storageName;
        writeToDisk(storagePath, bytes);

        try {
            SysFile sysFile = new SysFile();
            sysFile.setOriginalName(file.getOriginalFilename());
            sysFile.setStorageName(storageName);
            sysFile.setStoragePath(storagePath);
            sysFile.setUrl("/files/activity_result/" + storageName);
            sysFile.setContentType(file.getContentType());
            sysFile.setFileSize((long) bytes.length);
            sysFile.setUploaderId(SecurityUtils.getUserId());
            sysFileMapper.insert(sysFile);

            ActivityResult result = new ActivityResult();
            result.setActivityId(activityId);
            result.setFileId(sysFile.getId());
            activityResultMapper.insert(result);

            ActivityResultVO vo = new ActivityResultVO();
            vo.setId(result.getId());
            vo.setActivityId(activityId);
            vo.setFileId(sysFile.getId());
            vo.setOriginalName(sysFile.getOriginalName());
            vo.setUrl(sysFile.getUrl());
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
    public List<ActivityResultVO> list(Long activityId) {
        Activity activity = requireActivityExists(activityId);
        if (SecurityUtils.hasRole(Constants.ROLE_ADMIN)) {
            // 管理员可见全部
        } else if (SecurityUtils.hasRole(Constants.ROLE_ACTIVITY_OWNER)) {
            if (!Objects.equals(activity.getCreatorId(), SecurityUtils.getUserId())) {
                throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权查看该活动成果");
            }
        } else {
            // 学生：仅可见已发布及以上、且非取消的活动
            Integer status = activity.getStatus();
            if (status == null || status < ActivityStatus.PUBLISHED || status == ActivityStatus.CANCELLED) {
                throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权查看该活动成果");
            }
        }
        return activityResultMapper.selectListByActivityId(activityId);
    }

    @Override
    @Transactional
    public void delete(Long resultId) {
        ActivityResult result = activityResultMapper.selectById(resultId);
        if (result == null) {
            throw new BusinessException("成果记录不存在");
        }
        Activity activity = activityMapper.selectById(result.getActivityId());
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        if (!SecurityUtils.hasRole(Constants.ROLE_ADMIN)
                && !Objects.equals(activity.getCreatorId(), SecurityUtils.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权删除该成果");
        }
        SysFile sysFile = result.getFileId() == null ? null : sysFileMapper.selectById(result.getFileId());
        // 先删数据库（失败则事务回滚，磁盘文件未被删除），再删磁盘文件（失败不影响业务）
        activityResultMapper.deleteById(resultId);
        if (sysFile != null) {
            sysFileMapper.deleteById(sysFile.getId());
            deleteDiskFileQuietly(sysFile.getStoragePath());
        }
    }

    // ---------- 权限 ----------

    private Activity requireWritable(Long activityId) {
        Activity activity = requireActivityExists(activityId);
        if (!SecurityUtils.hasRole(Constants.ROLE_ADMIN)
                && !Objects.equals(activity.getCreatorId(), SecurityUtils.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权操作该活动");
        }
        return activity;
    }

    private Activity requireActivityExists(Long activityId) {
        Activity activity = activityMapper.selectById(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        return activity;
    }

    // ---------- 文件处理 ----------

    private void validateImage(MultipartFile file) {
        String ext = extractExt(file.getOriginalFilename());
        boolean extOk = "jpg".equals(ext) || "jpeg".equals(ext) || "png".equals(ext) || "webp".equals(ext);
        if (!extOk) {
            throw new BusinessException("仅支持 jpg/png/webp 格式图片");
        }
        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank()) {
            boolean typeOk = "image/jpeg".equals(contentType)
                    || "image/png".equals(contentType)
                    || "image/webp".equals(contentType);
            if (!typeOk) {
                throw new BusinessException("仅支持 jpg/png/webp 格式图片");
            }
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
            Path dir = Paths.get(resultUploadDir);
            Files.createDirectories(dir);
            Files.write(Paths.get(storagePath), bytes);
        } catch (IOException e) {
            throw new BusinessException("文件保存失败");
        }
    }

    private void deleteDiskFileQuietly(String storagePath) {
        if (storagePath == null) {
            return;
        }
        try {
            Files.deleteIfExists(Paths.get(storagePath));
        } catch (IOException ignored) {
            // 磁盘文件不存在或删除失败，不影响数据库删除结果
        }
    }
}
