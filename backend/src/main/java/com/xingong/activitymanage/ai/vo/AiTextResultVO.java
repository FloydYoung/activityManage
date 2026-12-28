package com.xingong.activitymanage.ai.vo;

/**
 * AI 普通文本生成结果。
 */
public class AiTextResultVO {

    private String model;
    private String content;
    private int durationMs;

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public int getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(int durationMs) {
        this.durationMs = durationMs;
    }
}
