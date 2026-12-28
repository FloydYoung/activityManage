package com.xingong.activitymanage.activity.dto;

import com.xingong.activitymanage.common.dto.PageQuery;

/**
 * 标签管理分页查询条件
 */
public class TagAdminQuery extends PageQuery {

    /** 标签名称模糊匹配 */
    private String tagName;

    /** 1=兴趣，2=技能，null=全部 */
    private Integer tagType;

    /** 0=停用，1=启用，null=全部 */
    private Integer status;

    /** 一级分类，null=全部 */
    private Long categoryId;

    /** 0=待审核，1=审核通过，2=审核驳回，null=全部 */
    private Integer reviewStatus;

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

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Integer getReviewStatus() {
        return reviewStatus;
    }

    public void setReviewStatus(Integer reviewStatus) {
        this.reviewStatus = reviewStatus;
    }
}
