package com.xingong.activitymanage.ai.dto;

import java.util.List;

/**
 * Spring Boot -> AI 服务的活动兴趣标签生成请求。
 */
public class AiActivityInterestTagRequest {

    private String activityName;
    private String keywords;
    private String goal;
    private String description;
    private String activityType;
    private List<AiInterestCategoryOption> categories;
    private List<AiInterestTagCandidate> tags;

    public String getActivityName() {
        return activityName;
    }

    public void setActivityName(String activityName) {
        this.activityName = activityName;
    }

    public String getKeywords() {
        return keywords;
    }

    public void setKeywords(String keywords) {
        this.keywords = keywords;
    }

    public String getGoal() {
        return goal;
    }

    public void setGoal(String goal) {
        this.goal = goal;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getActivityType() {
        return activityType;
    }

    public void setActivityType(String activityType) {
        this.activityType = activityType;
    }

    public List<AiInterestCategoryOption> getCategories() {
        return categories;
    }

    public void setCategories(List<AiInterestCategoryOption> categories) {
        this.categories = categories;
    }

    public List<AiInterestTagCandidate> getTags() {
        return tags;
    }

    public void setTags(List<AiInterestTagCandidate> tags) {
        this.tags = tags;
    }
}
