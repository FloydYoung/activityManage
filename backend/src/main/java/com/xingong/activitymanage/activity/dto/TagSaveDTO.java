package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 标签新增/修改请求
 *
 * <p>tagType 决定标签归属（兴趣/技能）；已产生引用后禁止修改 tagType。</p>
 */
public class TagSaveDTO {

    @NotBlank(message = "标签名称不能为空")
    @Size(max = 50, message = "标签名称不能超过50个字符")
    private String tagName;

    @NotNull(message = "标签类型不能为空")
    private Integer tagType;

    /** 一级分类；为空时保留原分类，新增时落到对应“其他”分类 */
    private Long categoryId;

    private Integer sortOrder;

    /** 0=停用，1=启用；新增为空时默认启用 */
    private Integer status;

    /** 标签说明（自定义标签可由学生填写） */
    @Size(max = 255, message = "标签说明不能超过255个字符")
    private String description;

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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
