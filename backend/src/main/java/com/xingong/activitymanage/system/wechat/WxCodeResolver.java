package com.xingong.activitymanage.system.wechat;

/**
 * 微信登录 code → openid 解析器。
 *
 * <p>该接口是「微信身份」与「系统账号体系」之间唯一的接触面：解析结果只是一个 openid，
 * 之后必须先经 {@code sys_user_wechat} 绑定关系才能找到 sys_user。解析器本身
 * <b>不能</b>决定任何用户身份，也不参与角色判定。</p>
 *
 * <p>生产环境使用 {@link WechatWxCodeResolver}（真实 code2Session），
 * 开发环境使用 {@link DevWxCodeResolver}（本地推导）。两者由配置项
 * {@code wx.miniprogram.resolver} 显式选择，<b>不存在自动降级</b>：
 * 配置为 wechat 时微信校验失败就是失败，不会退回 dev。</p>
 */
public interface WxCodeResolver {

    /**
     * 开发环境 openid 前缀。
     *
     * <p>该前缀标记的 openid 由一次性 code 推导而来，<b>不能代表稳定的微信身份</b>：
     * 每次 {@code wx.login()} 都会得到不同的值。绑定校验依赖这个前缀识别
     * 「开发期遗留绑定」，在用户用用户名密码完成账号归属验证后原地替换为真实 openid。</p>
     */
    String DEV_OPENID_PREFIX = "dev:";

    /**
     * 将微信登录 code 解析为 openid
     *
     * @param code 小程序 wx.login() 返回的 code
     * @return openid（非空）
     * @throws com.xingong.activitymanage.common.exception.BusinessException code 非法或解析失败
     */
    String resolveOpenid(String code);
}
