package com.xingong.activitymanage.activity.vo;

import java.time.LocalDateTime;

/**
 * 本人评价响应对象（当前登录学生针对某活动的评价）
 */
public class MyEvaluationVO {
    public String restriction;

    private Long activityId;
    private Integer rating;
    private String content;
    private LocalDateTime createTime;

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public Integer getRating() {
        return rating;
    }

    public void setRating(Integer rating) {
        this.rating = rating;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    /** 是否已评价（rating 为空表示未评价） */
    public Boolean getEvaluated() {
        return rating != null;
    }
}
