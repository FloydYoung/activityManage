package com.xingong.activitymanage.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 管理端 AI 活动兴趣标签生成请求。
 *
 * <p>只用于生成建议，不创建标签、不创建活动。</p>
 */
public class ActivityInterestTagRequest {

    @NotBlank(message = "活动名称不能为空")
    @Size(max = 200, message = "活动名称不能超过200字")
    private String activityName;

    @Size(max = 500, message = "活动关键词不能超过500字")
    private String keywords;

    @Size(max = 1000, message = "活动目标不能超过1000字")
    private String goal;

    @Size(max = 2000, message = "活动描述不能超过2000字")
    private String description;

    @Size(max = 100, message = "活动类型不能超过100字")
    private String activityType;

    public String getActivityName() {
        return activityName;
    }

    public void setActivityName(String activityName) {
        this.activityName = activityName;
    }

    public String getKeywords() {
        return keywords;
    }

    public void setKeywords(String keywords) {
        this.keywords = keywords;
    }

    public String getGoal() {
        return goal;
    }

    public void setGoal(String goal) {
        this.goal = goal;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getActivityType() {
        return activityType;
    }

    public void setActivityType(String activityType) {
        this.activityType = activityType;
    }
}
