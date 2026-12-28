package com.xingong.activitymanage.ai.vo;

/**
 * AI 返回的已有兴趣标签建议（尚未与数据库标签校验）。
 */
public class AiInterestTagSuggestionVO {

    private Long tagId;
    private String tagName;
    private String reason;
    private Double confidence;

    public Long getTagId() {
        return tagId;
    }

    public void setTagId(Long tagId) {
        this.tagId = tagId;
    }

    public String getTagName() {
        return tagName;
    }

    public void setTagName(String tagName) {
        this.tagName = tagName;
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
