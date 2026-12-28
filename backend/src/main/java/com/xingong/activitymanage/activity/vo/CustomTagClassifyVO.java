package com.xingong.activitymanage.activity.vo;

/**
 * 自定义标签 AI 分类结果。
 *
 * <p>AI 不可用时接口仍返回成功，aiAvailable=false，学生可手动选择分类。</p>
 */
public class CustomTagClassifyVO {

    private String tagName;
    /** AI 推荐的类型；AI 不可用时等于学生选择的类型 */
    private Integer tagType;
    /** 学生请求时选择的类型 */
    private Integer requestedTagType;
    /** AI 推荐类型与学生选择不一致 */
    private boolean typeMismatch;
    private Long categoryId;
    private String categoryName;
    /** 0~1，AI 不可用时为 0 */
    private Double confidence;
    private String reason;
    private Long suggestedExistingTagId;
    private String suggestedExistingTagName;
    private boolean aiAvailable;

    public String getTagName() {
        return tagName;
    }

    public void setTagName(String tagName) {
        this.tagName = tagName;
    }

    public Integer getTagType() {
        return tagType;
    }

    public void setTagType(Integer tagType) {
        this.tagType = tagType;
    }

    public Integer getRequestedTagType() {
        return requestedTagType;
    }

    public void setRequestedTagType(Integer requestedTagType) {
        this.requestedTagType = requestedTagType;
    }

    public boolean isTypeMismatch() {
        return typeMismatch;
    }

    public void setTypeMismatch(boolean typeMismatch) {
        this.typeMismatch = typeMismatch;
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

    public String getSuggestedExistingTagName() {
        return suggestedExistingTagName;
    }

    public void setSuggestedExistingTagName(String suggestedExistingTagName) {
        this.suggestedExistingTagName = suggestedExistingTagName;
    }

    public boolean isAiAvailable() {
        return aiAvailable;
    }

    public void setAiAvailable(boolean aiAvailable) {
        this.aiAvailable = aiAvailable;
    }
}
