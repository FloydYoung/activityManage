package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 活动海报绑定请求：把已上传的海报文件挂到指定活动上。
 */
public class ActivityPosterDTO {

    @NotNull(message = "海报文件不能为空")
    private Long fileId;

    public Long getFileId() {
        return fileId;
    }

    public void setFileId(Long fileId) {
        this.fileId = fileId;
    }
}
