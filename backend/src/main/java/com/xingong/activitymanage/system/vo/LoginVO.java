package com.xingong.activitymanage.system.vo;

/**
 * 登录返回结果
 */
public class LoginVO {

    private String token;

    /** 首次登录/管理员重置后必须先修改密码 */
    private Boolean mustChangePassword;

    public LoginVO() {
    }

    public LoginVO(String token) {
        this(token, false);
    }

    public LoginVO(String token, Boolean mustChangePassword) {
        this.token = token;
        this.mustChangePassword = mustChangePassword;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public Boolean getMustChangePassword() {
        return mustChangePassword;
    }

    public void setMustChangePassword(Boolean mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }
}
