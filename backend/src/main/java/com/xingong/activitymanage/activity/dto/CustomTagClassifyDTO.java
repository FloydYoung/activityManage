package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 学生自定义标签 AI 分类请求。
 *
 * <p>学生身份取自 JWT，请求体不允许出现 studentId。</p>
 */
public class CustomTagClassifyDTO {

    @NotBlank(message = "标签名称不能为空")
    @Size(max = 50, message = "标签名称不能超过50个字符")
    private String tagName;

    /** 学生当前选择的标签类型：1=兴趣，2=技能 */
    @NotNull(message = "标签类型不能为空")
    private Integer tagType;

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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
