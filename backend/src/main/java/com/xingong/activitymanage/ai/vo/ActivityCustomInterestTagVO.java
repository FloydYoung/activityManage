package com.xingong.activitymanage.ai.vo;

/**
 * 自定义兴趣标签建议；仅展示，不写入公共标签库。
 */
public class ActivityCustomInterestTagVO {

    private String tagName;
    private String categoryName;
    private String reason;
    private Double confidence;
    private boolean existingTag = false;

    public String getTagName() {
        return tagName;
    }

    public void setTagName(String tagName) {
        this.tagName = tagName;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Double getConfidence() {
        return confidence;
    }

    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }

    public boolean isExistingTag() {
        return existingTag;
    }

    public void setExistingTag(boolean existingTag) {
        this.existingTag = existingTag;
    }
}
