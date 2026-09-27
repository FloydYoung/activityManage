package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 系统用户修改请求（仅基本信息，登录账号不可改）
 */
public class UserUpdateDTO {

    @NotBlank(message = "姓名不能为空")
    private String realName;

    private String phone;
    private String email;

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
