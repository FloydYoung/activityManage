package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotNull;

/**
 * AI 活动反馈分析请求。
 *
 * <p>客户端只允许传活动 ID；评价数据、评分统计和负责人身份全部由后端查询。</p>
 */
public class ActivityFeedbackAnalysisRequest {

    @NotNull(message = "活动ID不能为空")
    private Long activityId;

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }
}
