package com.xingong.activitymanage.activity.entity;

import java.time.LocalDateTime;

/**
 * 活动报名实体（registration）
 *
 * <p>状态：1=已报名，0=已取消。报名时间对应数据库字段 create_time。</p>
 */
public class Registration {

    private Long id;
    private Long activityId;
    private Long studentId;
    private Integer status;
    /** 报名时间（数据库字段 create_time） */
    private LocalDateTime createTime;
    /** 取消时间 */
    private LocalDateTime cancelTime;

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

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getCancelTime() {
        return cancelTime;
    }

    public void setCancelTime(LocalDateTime cancelTime) {
        this.cancelTime = cancelTime;
    }
}
