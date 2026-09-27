package com.xingong.activitymanage.activity.entity;

import java.time.LocalDateTime;

/**
 * 活动成果照片实体（activity_result）
 *
 * <p>一个文件（sys_file）仅归档到一个成果记录，由 activity_result.file_id 唯一约束保证。</p>
 */
public class ActivityResult {

    private Long id;
    private Long activityId;
    private Long fileId;
    private LocalDateTime createTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public Long getFileId() {
        return fileId;
    }

    public void setFileId(Long fileId) {
        this.fileId = fileId;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
