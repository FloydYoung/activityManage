package com.xingong.activitymanage.ai.dto;

/**
 * 传给 AI 的兴趣一级分类候选。
 */
public class AiInterestCategoryOption {

    private Long id;
    private String name;

    public AiInterestCategoryOption() {
    }

    public AiInterestCategoryOption(Long id, String name) {
        this.id = id;
        this.name = name;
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
}
