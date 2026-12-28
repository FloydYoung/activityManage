package com.xingong.activitymanage.activity.vo;

import com.xingong.activitymanage.activity.constant.RegistrationStatus;

import java.time.LocalDateTime;

/**
 * 我的报名状态响应对象（当前登录学生针对某活动的报名状态）
 */
public class MyRegistrationVO {

    private Long activityId;
    private Integer status;
    private LocalDateTime registerTime;
    private LocalDateTime cancelTime;
    private String cancelReason;
    private LocalDateTime confirmTime;

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public LocalDateTime getRegisterTime() {
        return registerTime;
    }

    public void setRegisterTime(LocalDateTime registerTime) {
        this.registerTime = registerTime;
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

    /** 状态中文名（status 为空表示未报名） */
    public String getStatusName() {
        return RegistrationStatus.statusName(status);
    }
}
