package com.xingong.activitymanage.system.wechat;

import com.xingong.activitymanage.common.exception.BusinessException;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * 开发环境微信 code 解析器（<b>仅用于本地开发/演示</b>）。
 *
 * <p>没有真实小程序 AppID/Secret 时无法调用 code2Session，因此把 code 直接推导为
 * {@code dev:<code>} 作为开发环境的 openid。</p>
 *
 * <p><b>安全边界</b>：这一步只是把「客户端提交的字符串」变成「开发环境的 openid」，
 * 它<b>不构成任何身份认证</b>。要把某个微信绑定到某个系统账号，仍然必须提供该账号的
 * 用户名与密码（见 {@code WxAuthService.bind}）。因此这里不存在
 * 「openid → 任意 studentId」的映射，也无法凭一个 code 直接成为某个学生。</p>
 *
 * <p>本解析器只在 {@code wx.miniprogram.resolver=dev} 时装配；若检测到 prod 环境
 * 直接启动失败，避免开发者误把 dev 解析器带上生产。</p>
 */
@Component
@ConditionalOnProperty(name = "wx.miniprogram.resolver", havingValue = "dev")
public class DevWxCodeResolver implements WxCodeResolver {

    private static final Logger log = LoggerFactory.getLogger(DevWxCodeResolver.class);

    /** 开发环境 openid 前缀，便于在库中一眼区分「非真实微信身份」 */
    public static final String DEV_OPENID_PREFIX = WxCodeResolver.DEV_OPENID_PREFIX;

    /** 与 sys_user_wechat.openid VARCHAR(100) 对齐：前缀 4 + code 上限 64 */
    private static final int MAX_CODE_LENGTH = 64;

    private final Environment environment;

    public DevWxCodeResolver(Environment environment) {
        this.environment = environment;
    }

    /**
     * 启动自检：生产环境禁止装配 dev 解析器
     */
    @PostConstruct
    void guardAgainstProduction() {
        boolean production = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> p.startsWith("prod"));
        if (production) {
            throw new IllegalStateException(
                    "wx.miniprogram.resolver=dev 不允许在 prod 环境启用，请配置真实小程序 app-id/app-secret 并改用 resolver=wechat");
        }
        log.warn("[微信登录] 开发模式 openid 解析器已启用（openid = \"{}{{code}}\"）。"
                + "该模式仅用于本地开发，生产环境必须配置 wx.miniprogram.resolver=wechat", DEV_OPENID_PREFIX);
    }

    @Override
    public String resolveOpenid(String code) {
        if (code == null || code.trim().isEmpty()) {
            throw new BusinessException("微信登录凭证不能为空");
        }
        String trimmed = code.trim();
        if (trimmed.length() > MAX_CODE_LENGTH) {
            throw new BusinessException("微信登录凭证长度非法");
        }
        return DEV_OPENID_PREFIX + trimmed;
    }
}
