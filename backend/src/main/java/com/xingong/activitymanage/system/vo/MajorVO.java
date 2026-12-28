package com.xingong.activitymanage.system.vo;

/**
 * 专业响应对象
 */
public class MajorVO extends OrganizationPath {

    private Long id;
    private String majorCode;
    private String majorName;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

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
