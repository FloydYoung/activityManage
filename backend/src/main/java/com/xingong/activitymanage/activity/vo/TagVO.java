package com.xingong.activitymanage.activity.vo;

/**
 * 标签响应对象（tag，用于技能/兴趣标签下拉）
 */
public class TagVO {

    private Long id;
    private String tagName;
    private Integer tagType;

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
}
