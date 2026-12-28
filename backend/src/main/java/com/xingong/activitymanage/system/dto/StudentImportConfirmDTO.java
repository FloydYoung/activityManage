package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 确认执行学生名单导入。
 */
public class StudentImportConfirmDTO {

    @NotBlank(message = "导入批次不能为空")
    private String sessionId;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }
}
