package com.xingong.activitymanage.activity.vo;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.constant.RegistrationStatus;

import java.time.LocalDateTime;

/**
 * 学生历史活动记录响应对象（报名 + 签到 + 评价汇总）
 */
public class StudentActivityVO {

    private Long activityId;
    private String activityName;
    private String activityTypeName;
    /** 活动地点（首页「即将开始」卡片展示用；空值由前端做占位） */
    private String location;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer activityStatus;
    private LocalDateTime registrationTime;
    /** 报名状态：1=已报名，0=已取消，2=待确认 */
    private Integer registrationStatus;
    /** 签到时间（null=未签到） */
    private LocalDateTime checkTime;
    /** 评分（null=未评价） */
    private Integer rating;

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public String getActivityName() {
        return activityName;
    }

    public void setActivityName(String activityName) {
        this.activityName = activityName;
    }

    public String getActivityTypeName() {
        return activityTypeName;
    }

    public void setActivityTypeName(String activityTypeName) {
        this.activityTypeName = activityTypeName;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalDateTime startTime) {
        this.startTime = startTime;
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalDateTime endTime) {
        this.endTime = endTime;
    }

    public Integer getActivityStatus() {
        return activityStatus;
    }

    public void setActivityStatus(Integer activityStatus) {
        this.activityStatus = activityStatus;
    }

    public LocalDateTime getRegistrationTime() {
        return registrationTime;
    }

    public void setRegistrationTime(LocalDateTime registrationTime) {
        this.registrationTime = registrationTime;
    }

    public Integer getRegistrationStatus() {
        return registrationStatus;
    }

    public void setRegistrationStatus(Integer registrationStatus) {
        this.registrationStatus = registrationStatus;
    }

    public LocalDateTime getCheckTime() {
        return checkTime;
    }

    public void setCheckTime(LocalDateTime checkTime) {
        this.checkTime = checkTime;
    }

    public Integer getRating() {
        return rating;
    }

    public void setRating(Integer rating) {
        this.rating = rating;
    }

    /** 活动状态中文名 */
    public String getActivityStatusName() {
        return ActivityStatus.statusName(activityStatus);
    }

    /** 报名状态中文名 */
    public String getRegistrationStatusName() {
        return RegistrationStatus.statusName(registrationStatus);
    }

    /** 是否已签到（根据签到记录是否存在判断） */
    public Boolean getAttendanceStatus() {
        return checkTime != null;
    }

    /** 是否已评价（根据评价记录是否存在判断） */
    public Boolean getEvaluationStatus() {
        return rating != null;
    }
}
