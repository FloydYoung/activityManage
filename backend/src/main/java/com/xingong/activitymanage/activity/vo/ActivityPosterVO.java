package com.xingong.activitymanage.activity.vo;

/**
 * 活动海报上传结果。
 *
 * <p>只描述海报文件本身，不包含活动信息；调用方拿到 fileId 后再绑定到活动。</p>
 */
public class ActivityPosterVO {

    private Long fileId;
    private String url;
    private String originalName;
    private String contentType;
    private Long fileSize;

    public Long getFileId() {
        return fileId;
    }

    public void setFileId(Long fileId) {
        this.fileId = fileId;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getOriginalName() {
        return originalName;
    }

    public void setOriginalName(String originalName) {
        this.originalName = originalName;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public void setFileSize(Long fileSize) {
        this.fileSize = fileSize;
    }
}
