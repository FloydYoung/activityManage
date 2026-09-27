package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 学生修改请求（同时更新关联用户的姓名/手机/邮箱）
 */
public class StudentUpdateDTO {

    @NotBlank(message = "学号不能为空")
    private String studentNo;

    @NotNull(message = "所属班级不能为空")
    private Long classId;

    @NotBlank(message = "姓名不能为空")
    private String realName;

    private String phone;
    private String email;

    public String getStudentNo() {
        return studentNo;
    }

    public void setStudentNo(String studentNo) {
        this.studentNo = studentNo;
    }

    public Long getClassId() {
        return classId;
    }

    public void setClassId(Long classId) {
        this.classId = classId;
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

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
