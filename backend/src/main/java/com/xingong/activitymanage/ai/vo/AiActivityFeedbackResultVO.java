package com.xingong.activitymanage.ai.vo;

/**
 * AI 服务活动反馈分析原始结果（含模型与耗时）。
 */
public class AiActivityFeedbackResultVO {

    private String model;
    private int durationMs;
    private AiActivityFeedbackAnalysisVO content;

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(int durationMs) {
        this.durationMs = durationMs;
    }

    public AiActivityFeedbackAnalysisVO getContent() {
        return content;
    }

    public void setContent(AiActivityFeedbackAnalysisVO content) {
        this.content = content;
    }
}
