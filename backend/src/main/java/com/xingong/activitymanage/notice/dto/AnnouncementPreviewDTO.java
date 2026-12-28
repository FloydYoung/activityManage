package com.xingong.activitymanage.notice.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

/**
 * 公告接收范围预览。
 */
public class AnnouncementPreviewDTO {

    @NotBlank(message = "发送范围不能为空")
    private String targetScope;

    private List<Long> targetIds;

    public String getTargetScope() {
        return targetScope;
    }

    public void setTargetScope(String targetScope) {
        this.targetScope = targetScope;
    }

    public List<Long> getTargetIds() {
        return targetIds;
    }

    public void setTargetIds(List<Long> targetIds) {
        this.targetIds = targetIds;
    }
}
