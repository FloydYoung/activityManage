package com.xingong.activitymanage.student.vo;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 个性化推荐结果项。
 *
 * <p>同时返回 score 与 reasons：reasons 是给学生看的可读理由，每条理由都对应
 * {@link com.xingong.activitymanage.student.constant.RecommendationScore} 中的一项评分规则，
 * 不使用无法解释的「推荐指数」。</p>
 */
public class RecommendationVO {

    private Long activityId;
    private String title;
    private Long typeId;
    private String typeName;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String location;

    /** 推荐得分：各项匹配得分之和，仅用于排序，前端不展示权重细节 */
    private int score;

    /** 兴趣标签 Jaccard 匹配度，0～100；任意一侧无标签时为 0 */
    private int interestMatchScore;

    /** 匹配成功的学生兴趣标签名称（去重，按学生标签顺序） */
    private List<String> matchedInterestTags = new java.util.ArrayList<>();

    /** 简短可解释的兴趣匹配理由；无匹配时为 null */
    private String interestMatchReason;

    /** 推荐理由（可读文案） */
    private List<String> reasons;

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Long getTypeId() {
        return typeId;
    }

    public void setTypeId(Long typeId) {
        this.typeId = typeId;
    }

    public String getTypeName() {
        return typeName;
    }

    public void setTypeName(String typeName) {
        this.typeName = typeName;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalDateTime startTime) {
        this.startTime = startTime;
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalDateTime endTime) {
        this.endTime = endTime;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public int getScore() {
        return score;
    }

    public void setScore(int score) {
        this.score = score;
    }

    public int getInterestMatchScore() {
        return interestMatchScore;
    }

    public void setInterestMatchScore(int interestMatchScore) {
        this.interestMatchScore = interestMatchScore;
    }

    public List<String> getMatchedInterestTags() {
        return matchedInterestTags;
    }

    public void setMatchedInterestTags(List<String> matchedInterestTags) {
        this.matchedInterestTags = matchedInterestTags;
    }

    public String getInterestMatchReason() {
        return interestMatchReason;
    }

    public void setInterestMatchReason(String interestMatchReason) {
        this.interestMatchReason = interestMatchReason;
    }

    public List<String> getReasons() {
        return reasons;
    }

    public void setReasons(List<String> reasons) {
        this.reasons = reasons;
    }
}
