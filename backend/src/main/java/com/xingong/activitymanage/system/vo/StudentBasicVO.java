package com.xingong.activitymanage.system.vo;

import java.time.LocalDateTime;

/**
 * 学生综合档案：基本信息。
 */
public class StudentBasicVO extends OrganizationPath {

    private Long id;
    private String studentNo;
    private String realName;
    private String phone;
    private String majorName;
    private String gradeName;
    private String className;
    /** 账号状态：1=启用，0=停用（与 sys_user.status 一致） */
    private Integer userStatus;
    /** 登录账号创建时间 */
    private LocalDateTime userCreateTime;
    /** 学生档案创建时间 */
    private LocalDateTime studentCreateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getStudentNo() {
        return studentNo;
    }

    public void setStudentNo(String studentNo) {
        this.studentNo = studentNo;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getMajorName() {
        return majorName;
    }

    public void setMajorName(String majorName) {
        this.majorName = majorName;
    }

    public String getGradeName() {
        return gradeName;
    }

    public void setGradeName(String gradeName) {
        this.gradeName = gradeName;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public Integer getUserStatus() {
        return userStatus;
    }

    public void setUserStatus(Integer userStatus) {
        this.userStatus = userStatus;
    }

    public LocalDateTime getUserCreateTime() {
        return userCreateTime;
    }

    public void setUserCreateTime(LocalDateTime userCreateTime) {
        this.userCreateTime = userCreateTime;
    }

    public LocalDateTime getStudentCreateTime() {
        return studentCreateTime;
    }

    public void setStudentCreateTime(LocalDateTime studentCreateTime) {
        this.studentCreateTime = studentCreateTime;
    }

    /** 账号状态中文名；未知状态返回 null，由前端显示占位符 */
    public String getUserStatusName() {
        if (userStatus == null) {
            return null;
        }
        return userStatus == 1 ? "正常" : "停用";
    }
}
