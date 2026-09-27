package com.xingong.activitymanage.system.service;

/**
 * 微信小程序认证服务。
 *
 * <p>只负责「微信身份 → 系统账号」这一步，最终必须调用
 * {@link AuthService#issueToken} 签发与用户名密码登录完全相同的 JWT + Redis 登录态，
 * 不产生第二套 Session / 权限体系。</p>
 */
public interface WxAuthService {

    /**
     * 微信登录：code → openid → 绑定关系 → sys_user → 签发登录态
     *
     * @param code 小程序 wx.login() 返回的 code
     * @return token
     */
    String login(String code);

    /**
     * 首次绑定：微信身份 + 已有系统账号的用户名密码 → 建立绑定并直接登录
     *
     * @param code     小程序 wx.login() 返回的 code
     * @param username 已有系统账号的用户名
     * @param password 该账号的密码（唯一可证明账号归属的凭据）
     * @return token
     */
    String bind(String code, String username, String password);
}
