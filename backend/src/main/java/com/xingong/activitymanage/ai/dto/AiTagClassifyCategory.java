package com.xingong.activitymanage.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 传给 AI 的候选一级分类（只包含 ID、名称与类型，不含内部排序等字段）。
 */
public class AiTagClassifyCategory {

    private Long id;
    private String name;
    private Integer tagType;

    public AiTagClassifyCategory() {
    }

    public AiTagClassifyCategory(Long id, String name, Integer tagType) {
        this.id = id;
        this.name = name;
        this.tagType = tagType;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    @JsonProperty("tag_type")
    public Integer getTagType() {
        return tagType;
    }

    public void setTagType(Integer tagType) {
        this.tagType = tagType;
    }
}
