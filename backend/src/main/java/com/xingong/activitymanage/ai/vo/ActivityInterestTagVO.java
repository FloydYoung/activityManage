package com.xingong.activitymanage.ai.vo;

/**
 * 经过数据库校验的活动兴趣标签建议（已有标签）。
 */
public class ActivityInterestTagVO {

    private Long id;
    private String tagName;
    private Long categoryId;
    private String categoryName;
    private String reason;
    private Double confidence;
    private boolean existingTag = true;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTagName() {
        return tagName;
    }

    public void setTagName(String tagName) {
        this.tagName = tagName;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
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
