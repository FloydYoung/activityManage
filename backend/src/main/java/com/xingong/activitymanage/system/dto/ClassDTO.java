package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 班级新增/修改请求
 */
public class ClassDTO {

    @NotNull(message = "所属年级不能为空")
    private Long gradeId;

    @NotBlank(message = "班级名称不能为空")
    private String className;

    public Long getGradeId() {
        return gradeId;
    }

    public void setGradeId(Long gradeId) {
        this.gradeId = gradeId;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }
}
