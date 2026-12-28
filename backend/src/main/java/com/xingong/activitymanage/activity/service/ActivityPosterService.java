package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.vo.ActivityPosterVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 活动海报服务。
 *
 * <p>海报与活动成果照片（activity_result）是两套独立数据：
 * 海报存于 sys_file，并通过 activity.poster_file_id 建立一对一关联。
 * 每个活动最多一张主海报，可为空。</p>
 */
public interface ActivityPosterService {

    /** 上传海报文件（仅落库，不绑定活动） */
    ActivityPosterVO upload(MultipartFile file);

    /** 绑定/替换活动海报；活动必须存在、当前用户有写权限、且未归档 */
    void attach(Long activityId, Long fileId);

    /** 移除活动海报（数据库关联与磁盘文件一并清理） */
    void remove(Long activityId);

    /**
     * 删除尚未绑定任何活动的海报文件。
     * 用于「创建活动页上传后取消」等场景，避免产生孤儿文件。
     */
    void deleteUnattached(Long fileId);
}
