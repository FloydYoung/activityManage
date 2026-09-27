package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 活动取消请求
 */
public class ActivityCancelDTO {

    @NotBlank(message = "取消原因不能为空")
    private String cancelReason;

    public String getCancelReason() {
        return cancelReason;
    }

    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }
}
