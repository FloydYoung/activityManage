package com.xingong.activitymanage.ai.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * AI 活动策划请求。所有字段由 Spring Boot 校验后再转成 AI 服务 snake_case 请求体。
 */
public class AiActivityPlanRequest {

    @NotBlank(message = "活动主题不能为空")
    @Size(max = 500, message = "活动主题不能超过500字")
    private String topic;

    @NotBlank(message = "活动类型不能为空")
    @Size(max = 100, message = "活动类型不能超过100字")
    private String activityType;

    @NotBlank(message = "活动目标不能为空")
    @Size(max = 1000, message = "活动目标不能超过1000字")
    private String goal;

    @NotBlank(message = "目标参与群体不能为空")
    @Size(max = 500, message = "目标参与群体不能超过500字")
    private String targetAudience;

    @NotNull(message = "预计参与人数不能为空")
    @Min(value = 1, message = "预计参与人数必须大于0")
    @Max(value = 100000, message = "预计参与人数不能超过100000")
    private Integer expectedParticipants;

    @NotBlank(message = "活动时长或举办日期不能为空")
    @Size(max = 500, message = "活动时长或举办日期不能超过500字")
    private String schedule;

    @NotBlank(message = "活动地点或场地要求不能为空")
    @Size(max = 500, message = "活动地点或场地要求不能超过500字")
    private String location;

    @Size(max = 500, message = "活动预算不能超过500字")
    private String budget;

    @Size(max = 2000, message = "其他补充要求不能超过2000字")
    private String additionalRequirements;

    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }
    public String getActivityType() { return activityType; }
    public void setActivityType(String activityType) { this.activityType = activityType; }
    public String getGoal() { return goal; }
    public void setGoal(String goal) { this.goal = goal; }
    public String getTargetAudience() { return targetAudience; }
    public void setTargetAudience(String targetAudience) { this.targetAudience = targetAudience; }
    public Integer getExpectedParticipants() { return expectedParticipants; }
    public void setExpectedParticipants(Integer expectedParticipants) { this.expectedParticipants = expectedParticipants; }
    public String getSchedule() { return schedule; }
    public void setSchedule(String schedule) { this.schedule = schedule; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getBudget() { return budget; }
    public void setBudget(String budget) { this.budget = budget; }
    public String getAdditionalRequirements() { return additionalRequirements; }
    public void setAdditionalRequirements(String additionalRequirements) { this.additionalRequirements = additionalRequirements; }
}
