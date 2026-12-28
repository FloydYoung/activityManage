package com.xingong.activitymanage.activity.vo;

import java.time.LocalDateTime;

/**
 * 标签管理响应对象（含引用统计）
 */
public class TagAdminVO {

    private Long id;
    private String tagName;
    private Integer tagType;
    private Long categoryId;
    private String categoryName;
    private Integer categorySortOrder;
    private Integer sortOrder;
    private Integer status;
    /** 0=待审核，1=审核通过，2=审核驳回 */
    private Integer reviewStatus;
    /** 创建用户ID；空表示系统初始化/管理员 */
    private Long createdBy;
    private String description;
    private LocalDateTime createTime;
    /** 学生引用数（student_tag） */
    private Long studentRefCount;
    /** 活动技能条件引用数（activity_skill_condition） */
    private Long activityRefCount;
    /** 活动兴趣标签引用数（activity_interest_tag） */
    private Long activityInterestRefCount;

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

    public Integer getCategorySortOrder() {
        return categorySortOrder;
    }

    public void setCategorySortOrder(Integer categorySortOrder) {
        this.categorySortOrder = categorySortOrder;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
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

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public Long getStudentRefCount() {
        return studentRefCount;
    }

    public void setStudentRefCount(Long studentRefCount) {
        this.studentRefCount = studentRefCount;
    }

    public Long getActivityRefCount() {
        return activityRefCount;
    }

    public void setActivityRefCount(Long activityRefCount) {
        this.activityRefCount = activityRefCount;
    }

    public Long getActivityInterestRefCount() {
        return activityInterestRefCount;
    }

    public void setActivityInterestRefCount(Long activityInterestRefCount) {
        this.activityInterestRefCount = activityInterestRefCount;
    }
}
