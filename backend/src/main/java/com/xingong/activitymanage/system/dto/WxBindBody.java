package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 微信绑定请求参数（首次绑定：微信身份 + 已有系统账号的用户名密码）。
 *
 * <p>绑定到哪个账号由「用户名 + 密码」决定，客户端不能提交 userId / studentId / role / openid，
 * 因此不存在把微信绑到任意学生名下的途径。</p>
 */
public class WxBindBody {

    @NotBlank(message = "微信登录凭证不能为空")
    private String code;

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
