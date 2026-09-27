package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 微信登录请求参数
 *
 * <p>客户端只能提交微信 code；userId / studentId / role / openid 一律由服务端推导，
 * 不接受客户端传入。</p>
 */
public class WxLoginBody {

    @NotBlank(message = "微信登录凭证不能为空")
    private String code;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }
}
