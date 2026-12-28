package com.xingong.activitymanage.ai.vo;

import java.util.List;

/**
 * AI 返回的结构化活动反馈分析（已通过格式校验）。
 */
public class AiActivityFeedbackAnalysisVO {

    private String overallSummary;
    private String satisfactionAnalysis;
    private List<String> strengths;
    private List<String> problems;
    private String organizationFeedback;
    private String contentFeedback;
    private List<String> improvementSuggestions;
    private List<String> positiveFeedback;
    private List<String> negativeFeedback;
    private String limitations;

    public String getOverallSummary() {
        return overallSummary;
    }

    public void setOverallSummary(String overallSummary) {
        this.overallSummary = overallSummary;
    }

    public String getSatisfactionAnalysis() {
        return satisfactionAnalysis;
    }

    public void setSatisfactionAnalysis(String satisfactionAnalysis) {
        this.satisfactionAnalysis = satisfactionAnalysis;
    }

    public List<String> getStrengths() {
        return strengths;
    }

    public void setStrengths(List<String> strengths) {
        this.strengths = strengths;
    }

    public List<String> getProblems() {
        return problems;
    }

    public void setProblems(List<String> problems) {
        this.problems = problems;
    }

    public String getOrganizationFeedback() {
        return organizationFeedback;
    }

    public void setOrganizationFeedback(String organizationFeedback) {
        this.organizationFeedback = organizationFeedback;
    }

    public String getContentFeedback() {
        return contentFeedback;
    }

    public void setContentFeedback(String contentFeedback) {
        this.contentFeedback = contentFeedback;
    }

    public List<String> getImprovementSuggestions() {
        return improvementSuggestions;
    }

    public void setImprovementSuggestions(List<String> improvementSuggestions) {
        this.improvementSuggestions = improvementSuggestions;
    }

    public List<String> getPositiveFeedback() {
        return positiveFeedback;
    }

    public void setPositiveFeedback(List<String> positiveFeedback) {
        this.positiveFeedback = positiveFeedback;
    }

    public List<String> getNegativeFeedback() {
        return negativeFeedback;
    }

    public void setNegativeFeedback(List<String> negativeFeedback) {
        this.negativeFeedback = negativeFeedback;
    }

    public String getLimitations() {
        return limitations;
    }

    public void setLimitations(String limitations) {
        this.limitations = limitations;
    }
}
