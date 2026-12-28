package com.xingong.activitymanage.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 传给 AI 的公共兴趣标签候选（仅启用且审核通过）。
 */
public class AiInterestTagCandidate {

    private Long id;
    private String name;
    private Long categoryId;
    private String categoryName;

    public AiInterestTagCandidate() {
    }

    public AiInterestTagCandidate(Long id, String name, Long categoryId, String categoryName) {
        this.id = id;
        this.name = name;
        this.categoryId = categoryId;
        this.categoryName = categoryName;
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

    @JsonProperty("category_id")
    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    @JsonProperty("category_name")
    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }
}
