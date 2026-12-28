package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.system.vo.MiniLoginVO;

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

    /**
     * 小程序账号密码登录（主登录方式）。
     *
     * <p>用户名 + 密码是唯一登录凭据；若该账号尚未绑定微信，则用本次 code
     * 完成一次性绑定。绑定失败（无 code / code 失效 / 微信已绑定其他账号）
     * <b>不会阻断登录</b>，也不会新增或覆盖绑定记录。</p>
     *
     * @param code     小程序 wx.login() 返回的 code，仅用于首次绑定，可为空
     * @param username 学生 / 活动负责人账号
     * @param password 账号密码
     * @return token + 绑定结果提示
     */
    MiniLoginVO miniLogin(String code, String username, String password);
}
