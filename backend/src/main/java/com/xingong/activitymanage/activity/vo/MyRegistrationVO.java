package com.xingong.activitymanage.activity.vo;

import java.time.LocalDateTime;

/**
 * 我的报名状态响应对象（当前登录学生针对某活动的报名状态）
 */
public class MyRegistrationVO {

    private Long activityId;
    private Integer status;
    private LocalDateTime registerTime;
    private LocalDateTime cancelTime;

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

    /** 状态中文名（status 为空表示未报名） */
    public String getStatusName() {
        if (status == null) {
            return "未报名";
        }
        return status == 1 ? "已报名" : "已取消";
    }
}
