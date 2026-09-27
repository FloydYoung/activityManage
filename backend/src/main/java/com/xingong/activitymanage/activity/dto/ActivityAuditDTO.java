package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 活动审核请求
 */
public class ActivityAuditDTO {

    /** 是否通过（true=通过，false=驳回） */
    @NotNull(message = "审核结果不能为空")
    private Boolean approved;

    /** 驳回原因（驳回时必填） */
    private String remark;

    public Boolean getApproved() {
        return approved;
    }

    public void setApproved(Boolean approved) {
        this.approved = approved;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
