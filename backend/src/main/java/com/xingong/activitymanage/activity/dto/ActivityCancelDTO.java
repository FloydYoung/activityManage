package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 活动取消请求
 */
public class ActivityCancelDTO {

    @NotBlank(message = "取消原因不能为空")
    @Size(max = 200, message = "取消原因不能超过200字")
    private String cancelReason;
    private boolean requireAck;
    public boolean isRequireAck(){return requireAck;}
    public void setRequireAck(boolean value){requireAck=value;}

    public String getCancelReason() {
        return cancelReason;
    }

    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }
}
