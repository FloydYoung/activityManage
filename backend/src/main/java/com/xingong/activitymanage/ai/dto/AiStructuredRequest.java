package com.xingong.activitymanage.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * AI 结构化输出测试请求。
 */
public class AiStructuredRequest {

    @NotBlank(message = "topic 不能为空")
    @Size(max = 500, message = "topic 不能超过500字")
    private String topic;

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }
}
