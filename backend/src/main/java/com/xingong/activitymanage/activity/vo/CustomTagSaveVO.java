package com.xingong.activitymanage.activity.vo;

/**
 * 自定义标签保存结果。
 *
 * <p>result 取值：
 * CREATED_PENDING（已创建待审核并关联本人）、
 * REUSED_EXISTING（复用已有同标签并关联本人）、
 * ALREADY_PENDING（本人此前提交的标签仍在审核中）、
 * CONFIRM_REQUIRED（存在相似标签，需学生确认后重新提交）。</p>
 */
public class CustomTagSaveVO {

    private String result;
    private Long tagId;
    private String tagName;
    private Integer tagType;
    private Long categoryId;
    private String categoryName;
    private String message;
    private Long similarTagId;
    private String similarTagName;
    /** 标签尚未公开生效 */
    private boolean pending;
    /** 已建立与学生本人的关联 */
    private boolean associated;

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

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

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Long getSimilarTagId() {
        return similarTagId;
    }

    public void setSimilarTagId(Long similarTagId) {
        this.similarTagId = similarTagId;
    }

    public String getSimilarTagName() {
        return similarTagName;
    }

    public void setSimilarTagName(String similarTagName) {
        this.similarTagName = similarTagName;
    }

    public boolean isPending() {
        return pending;
    }

    public void setPending(boolean pending) {
        this.pending = pending;
    }

    public boolean isAssociated() {
        return associated;
    }

    public void setAssociated(boolean associated) {
        this.associated = associated;
    }
}
