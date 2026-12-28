package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.xingong.activitymanage.system.vo.OrganizationPath;

/**
 * 专业新增/修改请求
 */
@JsonIgnoreProperties(value = {"organizationName", "organizationCode", "organizationType",
        "collegeId", "collegeName", "departmentId", "departmentName"}, allowGetters = true)
public class MajorDTO extends OrganizationPath {

    @NotBlank(message = "专业编码不能为空")
    @Size(max = 50)
    private String majorCode;

    @NotBlank(message = "专业名称不能为空")
    @Size(max = 100)
    private String majorName;

    public String getMajorCode() {
        return majorCode;
    }

    public void setMajorCode(String majorCode) {
        this.majorCode = majorCode;
    }

    public String getMajorName() {
        return majorName;
    }

    public void setMajorName(String majorName) {
        this.majorName = majorName;
    }
}
