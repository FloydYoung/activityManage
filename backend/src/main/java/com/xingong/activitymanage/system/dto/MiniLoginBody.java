package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 小程序账号密码登录请求参数。
 *
 * <p>登录以「用户名 + 密码」为唯一凭据；{@code code} 仅用于首次绑定微信，
 * 可为空。微信 code 解析失败或该微信已绑定其他账号都不会阻断账号密码登录。</p>
 */
public class MiniLoginBody {

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    /** wx.login() 返回的一次性 code，仅用于首次绑定，可为空 */
    private String code;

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

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }
}
