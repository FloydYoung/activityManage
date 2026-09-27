package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 年级新增/修改请求
 */
public class GradeDTO {

    @NotNull(message = "所属专业不能为空")
    private Long majorId;

    @NotBlank(message = "年级名称不能为空")
    private String gradeName;

    public Long getMajorId() {
        return majorId;
    }

    public void setMajorId(Long majorId) {
        this.majorId = majorId;
    }

    public String getGradeName() {
        return gradeName;
    }

    public void setGradeName(String gradeName) {
        this.gradeName = gradeName;
    }
}
