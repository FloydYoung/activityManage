package com.xingong.activitymanage.activity.entity;

import java.time.LocalDateTime;

/**
 * 活动评价实体（evaluation）
 *
 * <p>一次报名（registration）仅能评价一次，由 evaluation.registration_id 唯一约束保证；
 * 分值 rating 由数据库 CHECK 约束限制在 1~5。</p>
 */
public class Evaluation {

    private Long id;
    private Long registrationId;
    /** 评分 1~5 */
    private Integer rating;
    /** 评价内容（最长 500） */
    private String content;
    private LocalDateTime createTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getRegistrationId() {
        return registrationId;
    }

    public void setRegistrationId(Long registrationId) {
        this.registrationId = registrationId;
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
}
