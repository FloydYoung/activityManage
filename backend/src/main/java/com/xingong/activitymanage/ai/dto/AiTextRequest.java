package com.xingong.activitymanage.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * AI 普通文本生成测试请求。
 */
public class AiTextRequest {

    @NotBlank(message = "prompt 不能为空")
    @Size(max = 8000, message = "prompt 不能超过8000字")
    private String prompt;

    public String getPrompt() {
        return prompt;
    }

    public void setPrompt(String prompt) {
        this.prompt = prompt;
    }
}
