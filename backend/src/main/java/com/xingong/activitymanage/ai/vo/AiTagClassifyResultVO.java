package com.xingong.activitymanage.ai.vo;

/**
 * AI 标签分类的原始结构化结果（尚未与数据库分类校验）。
 */
public class AiTagClassifyResultVO {

    private Integer tagType;
    private Long categoryId;
    private Double confidence;
    private String reason;
    private Long suggestedExistingTagId;
    private int durationMs;

    public Integer getTagType() {
        return tagType;
    }

    public void setTagType(Integer tagType) {
        this.tagType = tagType;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public Double getConfidence() {
        return confidence;
    }

    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Long getSuggestedExistingTagId() {
        return suggestedExistingTagId;
    }

    public void setSuggestedExistingTagId(Long suggestedExistingTagId) {
        this.suggestedExistingTagId = suggestedExistingTagId;
    }

    public int getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(int durationMs) {
        this.durationMs = durationMs;
    }
}
