package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.vo.ActivityResultVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 活动成果照片服务
 */
public interface ActivityResultService {

    /** 上传成果照片（管理员/负责人） */
    ActivityResultVO upload(Long activityId, MultipartFile file);

    /** 查询活动成果照片列表 */
    List<ActivityResultVO> list(Long activityId);

    /** 删除成果照片（管理员/负责人） */
    void delete(Long resultId);
}
