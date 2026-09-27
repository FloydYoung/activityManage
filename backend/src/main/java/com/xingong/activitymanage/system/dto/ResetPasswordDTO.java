package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.Size;

/**
 * 重置密码请求（密码为空时重置为默认密码）
 */
public class ResetPasswordDTO {

    @Size(min = 6, max = 64, message = "密码长度需在6-64位之间")
    private String password;

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
