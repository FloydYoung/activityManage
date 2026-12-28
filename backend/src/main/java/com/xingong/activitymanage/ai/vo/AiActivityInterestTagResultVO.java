package com.xingong.activitymanage.ai.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * AI 服务返回的活动兴趣标签原始结果。
 */
public class AiActivityInterestTagResultVO {

    private List<AiInterestTagSuggestionVO> interestTags = new ArrayList<>();
    private List<AiCustomInterestTagSuggestionVO> customTagSuggestions = new ArrayList<>();
    private int durationMs;

    public List<AiInterestTagSuggestionVO> getInterestTags() {
        return interestTags;
    }

    public void setInterestTags(List<AiInterestTagSuggestionVO> interestTags) {
        this.interestTags = interestTags;
    }

    public List<AiCustomInterestTagSuggestionVO> getCustomTagSuggestions() {
        return customTagSuggestions;
    }

    public void setCustomTagSuggestions(List<AiCustomInterestTagSuggestionVO> customTagSuggestions) {
        this.customTagSuggestions = customTagSuggestions;
    }

    public int getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(int durationMs) {
        this.durationMs = durationMs;
    }
}
