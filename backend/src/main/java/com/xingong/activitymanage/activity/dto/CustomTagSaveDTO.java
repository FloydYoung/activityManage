package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 学生自定义标签保存请求。
 *
 * <p>tagType 与 categoryId 以学生最终确认结果为准；后端会重新校验分类归属。
 * confirmSimilar=true 表示学生已确认“与相似标签不同，仍然创建”。</p>
 */
public class CustomTagSaveDTO {

    @NotBlank(message = "标签名称不能为空")
    @Size(max = 50, message = "标签名称不能超过50个字符")
    private String tagName;

    @NotNull(message = "标签类型不能为空")
    private Integer tagType;

    @NotNull(message = "请选择标签分类")
    private Long categoryId;

    @Size(max = 255, message = "标签说明不能超过255个字符")
    private String description;

    /** 是否已确认相似标签提示；为空视为未确认 */
    private Boolean confirmSimilar;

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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Boolean getConfirmSimilar() {
        return confirmSimilar;
    }

    public void setConfirmSimilar(Boolean confirmSimilar) {
        this.confirmSimilar = confirmSimilar;
    }
}
