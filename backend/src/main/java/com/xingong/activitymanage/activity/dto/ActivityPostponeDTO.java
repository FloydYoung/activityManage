package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * 活动延期请求
 *
 * <p>延期是独立业务操作：必须给出新的活动起止时间与操作原因；
 * 报名时间可选，未提供时沿用原值。</p>
 */
public class ActivityPostponeDTO {

    @NotNull(message = "延期后的开始时间不能为空")
    private LocalDateTime startTime;

    @NotNull(message = "延期后的结束时间不能为空")
    private LocalDateTime endTime;

    /** 延期后的报名开始时间（可选，null=沿用原值） */
    private LocalDateTime signupStartTime;

    /** 延期后的报名截止时间（可选，null=沿用原值） */
    private LocalDateTime signupEndTime;

    @NotBlank(message = "延期原因不能为空")
    @Size(max = 500, message = "延期原因不能超过500字")
    private String reason;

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

    public LocalDateTime getSignupStartTime() {
        return signupStartTime;
    }

    public void setSignupStartTime(LocalDateTime signupStartTime) {
        this.signupStartTime = signupStartTime;
    }

    public LocalDateTime getSignupEndTime() {
        return signupEndTime;
    }

    public void setSignupEndTime(LocalDateTime signupEndTime) {
        this.signupEndTime = signupEndTime;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
