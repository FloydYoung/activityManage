package com.xingong.activitymanage.system.vo;

/**
 * 小程序账号密码登录结果。
 *
 * <p>绑定状态只用于给用户一个非阻断提示：账号密码登录是否成功与微信绑定是否完成无关。</p>
 */
public class MiniLoginVO {

    /** 已绑定，本次未做任何改动 */
    public static final String BINDING_BOUND = "BOUND";
    /** 本次首次绑定成功 */
    public static final String BINDING_CREATED = "CREATED";
    /** 当前微信已绑定其他系统账号，本次未重复绑定 */
    public static final String BINDING_CONFLICT = "CONFLICT";
    /** 前端未提供 code，本次未建立绑定 */
    public static final String BINDING_SKIPPED = "SKIPPED";
    /** code 无法解析，本次未建立绑定 */
    public static final String BINDING_UNAVAILABLE = "UNAVAILABLE";

    private String token;

    private String bindingStatus;

    /** 需要展示给用户的非阻断提示；无需提示时为空 */
    private String bindingMessage;

    /** 首次登录/管理员重置后必须先修改密码 */
    private Boolean mustChangePassword;

    public MiniLoginVO() {
    }

    public MiniLoginVO(String token, String bindingStatus, String bindingMessage) {
        this(token, bindingStatus, bindingMessage, false);
    }

    public MiniLoginVO(String token, String bindingStatus, String bindingMessage,
                       Boolean mustChangePassword) {
        this.token = token;
        this.bindingStatus = bindingStatus;
        this.bindingMessage = bindingMessage;
        this.mustChangePassword = mustChangePassword;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getBindingStatus() {
        return bindingStatus;
    }

    public void setBindingStatus(String bindingStatus) {
        this.bindingStatus = bindingStatus;
    }

    public String getBindingMessage() {
        return bindingMessage;
    }

    public void setBindingMessage(String bindingMessage) {
        this.bindingMessage = bindingMessage;
    }

    public Boolean getMustChangePassword() {
        return mustChangePassword;
    }

    public void setMustChangePassword(Boolean mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }
}
