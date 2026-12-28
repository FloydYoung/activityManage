package com.xingong.activitymanage.ai.vo;

/**
 * AI 活动策划生成结果。
 */
public class AiActivityPlanResultVO {

    private String model;
    private AiActivityPlanDetailVO content;
    private int durationMs;

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public AiActivityPlanDetailVO getContent() { return content; }
    public void setContent(AiActivityPlanDetailVO content) { this.content = content; }
    public int getDurationMs() { return durationMs; }
    public void setDurationMs(int durationMs) { this.durationMs = durationMs; }
}
