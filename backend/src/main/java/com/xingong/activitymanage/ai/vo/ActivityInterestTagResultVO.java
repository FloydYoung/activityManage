package com.xingong.activitymanage.ai.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * 活动兴趣标签生成结果。
 *
 * <p>AI 不可用时仍返回成功，aiAvailable=false，前端继续允许手动选择标签。</p>
 */
public class ActivityInterestTagResultVO {

    private boolean aiAvailable;
    private String message;
    private List<ActivityInterestTagVO> interestTags = new ArrayList<>();
    private List<ActivityCustomInterestTagVO> customTagSuggestions = new ArrayList<>();
    private int durationMs;

    public boolean isAiAvailable() {
        return aiAvailable;
    }

    public void setAiAvailable(boolean aiAvailable) {
        this.aiAvailable = aiAvailable;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public List<ActivityInterestTagVO> getInterestTags() {
        return interestTags;
    }

    public void setInterestTags(List<ActivityInterestTagVO> interestTags) {
        this.interestTags = interestTags;
    }

    public List<ActivityCustomInterestTagVO> getCustomTagSuggestions() {
        return customTagSuggestions;
    }

    public void setCustomTagSuggestions(List<ActivityCustomInterestTagVO> customTagSuggestions) {
        this.customTagSuggestions = customTagSuggestions;
    }

    public int getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(int durationMs) {
        this.durationMs = durationMs;
    }
}
