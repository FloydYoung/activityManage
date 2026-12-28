package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 学生自定义标签审核请求（仅 ADMIN）。
 */
public class TagReviewDTO {

    /** 1=审核通过并启用，2=驳回并停用 */
    @NotNull(message = "审核结果不能为空")
    private Integer reviewStatus;

    public Integer getReviewStatus() {
        return reviewStatus;
    }

    public void setReviewStatus(Integer reviewStatus) {
        this.reviewStatus = reviewStatus;
    }
}
