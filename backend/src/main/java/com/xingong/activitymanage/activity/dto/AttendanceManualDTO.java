package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 负责人代签到请求（按报名记录签到，签到学生由 registrationId 确定）
 */
public class AttendanceManualDTO {

    @NotNull(message = "报名记录ID不能为空")
    private Long registrationId;
    @jakarta.validation.constraints.NotBlank(message="请填写补签原因")
    @jakarta.validation.constraints.Size(max=500)
    private String reason;
    public String getReason() { return reason; }
    public void setReason(String value) { reason=value; }

    public Long getRegistrationId() {
        return registrationId;
    }

    public void setRegistrationId(Long registrationId) {
        this.registrationId = registrationId;
    }
}
