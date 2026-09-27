package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 评价提交请求
 */
public class EvaluationCreateDTO {

    @NotNull(message = "评分不能为空")
    @Min(value = 1, message = "评分必须为1-5分")
    @Max(value = 5, message = "评分必须为1-5分")
    private Integer rating;

    @Size(max = 500, message = "评价内容不能超过500字")
    private String content;

    public Integer getRating() {
        return rating;
    }

    public void setRating(Integer rating) {
        this.rating = rating;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
