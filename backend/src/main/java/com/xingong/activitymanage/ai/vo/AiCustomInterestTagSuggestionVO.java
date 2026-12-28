package com.xingong.activitymanage.ai.vo;

/**
 * AI 提出的自定义兴趣标签建议（不会自动写入标签库）。
 */
public class AiCustomInterestTagSuggestionVO {

    private String tagName;
    private String categoryName;
    private String reason;
    private Double confidence;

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
}
