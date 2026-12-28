package com.xingong.activitymanage.ai.vo;

/**
 * AI 结构化生成结果。
 */
public class AiStructuredResultVO {

    private String model;
    private AiActivityPlanVO content;
    private int durationMs;

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public AiActivityPlanVO getContent() {
        return content;
    }

    public void setContent(AiActivityPlanVO content) {
        this.content = content;
    }

    public int getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(int durationMs) {
        this.durationMs = durationMs;
    }
}
