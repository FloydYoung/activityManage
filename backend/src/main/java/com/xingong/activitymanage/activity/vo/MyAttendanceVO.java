package com.xingong.activitymanage.activity.vo;

import java.time.LocalDateTime;

/**
 * 本人签到状态响应对象（当前登录学生针对某活动的签到状态）
 */
public class MyAttendanceVO {
    public java.time.LocalDateTime checkoutTime;
    public String participation="未签到";
    public boolean completed;
    public boolean needsCheckout;

    private Long activityId;
    private LocalDateTime checkTime;

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public LocalDateTime getCheckTime() {
        return checkTime;
    }

    public void setCheckTime(LocalDateTime checkTime) {
        this.checkTime = checkTime;
    }

    /** 是否已签到（checkTime 为空表示未签到） */
    public Boolean getSigned() {
        return checkTime != null;
    }
}
