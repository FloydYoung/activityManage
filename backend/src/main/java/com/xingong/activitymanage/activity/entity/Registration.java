package com.xingong.activitymanage.activity.entity;

import java.time.LocalDateTime;

/**
 * 活动报名实体（registration）
 *
 * <p>状态：0=已取消，1=已报名，2=待确认（活动延期后）。报名时间对应数据库字段 create_time。</p>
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
    /** 取消原因（学生主动取消 / 延期后课程冲突自动取消） */
    private String cancelReason;
    /** 待确认报名被确认继续参加的时间 */
    private LocalDateTime confirmTime;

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

    public String getCancelReason() {
        return cancelReason;
    }

    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }

    public LocalDateTime getConfirmTime() {
        return confirmTime;
    }

    public void setConfirmTime(LocalDateTime confirmTime) {
        this.confirmTime = confirmTime;
    }
}
