package com.xingong.activitymanage.system.wechat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.common.exception.BusinessException;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 生产环境微信 code 解析器：调用微信官方 code2Session 换取 openid。
 *
 * <p>app-id / app-secret 全部来自配置（{@code wx.miniprogram.*}），不硬编码在代码里；
 * secret 只允许写在 {@code application-local.yml} 或环境变量中，不入库。</p>
 *
 * <p>微信校验失败一律按失败处理并抛出业务异常，<b>不会退化为开发解析器</b>。</p>
 */
@Component
@ConditionalOnProperty(name = "wx.miniprogram.resolver", havingValue = "wechat")
public class WechatWxCodeResolver implements WxCodeResolver {

    private static final Logger log = LoggerFactory.getLogger(WechatWxCodeResolver.class);

    private static final String CODE2SESSION_URL = "https://api.weixin.qq.com/sns/jscode2session";

    /** 需要提示用户「重新登录」的微信错误码 */
    private static final int ERR_INVALID_CODE = 40029;
    private static final int ERR_CODE_USED = 40163;

    private final String appId;
    private final String appSecret;
    private final CodeSessionClient codeSessionClient;

    /** 供 Spring 注入使用的构造器 */
    public WechatWxCodeResolver(@Value("${wx.miniprogram.app-id:}") String appId,
                                @Value("${wx.miniprogram.app-secret:}") String appSecret) {
        this(appId, appSecret, WechatWxCodeResolver::callCode2Session);
    }

    /** 供单元测试注入桩实现的构造器 */
    WechatWxCodeResolver(String appId, String appSecret, CodeSessionClient codeSessionClient) {
        this.appId = appId;
        this.appSecret = appSecret;
        this.codeSessionClient = codeSessionClient;
    }

    /**
     * 启动自检：配置为 wechat 模式却没有凭据时直接启动失败，避免上线后才发现
     */
    @PostConstruct
    void validateCredentials() {
        if (isBlank(appId) || isBlank(appSecret)) {
            throw new IllegalStateException(
                    "wx.miniprogram.resolver=wechat 时必须配置 wx.miniprogram.app-id 与 wx.miniprogram.app-secret"
                            + "（建议写入 application-local.yml 或环境变量 WX_MINIPROGRAM_APP_ID / WX_MINIPROGRAM_APP_SECRET）");
        }
        log.info("[微信登录] 生产模式 openid 解析器已启用（appId={}）", appId);
    }

    @Override
    public String resolveOpenid(String code) {
        if (isBlank(code)) {
            throw new BusinessException("微信登录凭证不能为空");
        }
        JsonNode node = codeSessionClient.code2Session(appId, appSecret, code.trim());
        int errcode = node.path("errcode").asInt(0);
        if (errcode != 0) {
            String errmsg = node.path("errmsg").asText("");
            log.warn("[微信登录] code2Session 失败 errcode={} errmsg={}", errcode, errmsg);
            if (errcode == ERR_INVALID_CODE || errcode == ERR_CODE_USED) {
                throw new BusinessException("微信登录凭证无效或已过期，请重新登录");
            }
            throw new BusinessException("微信登录失败，请稍后重试");
        }
        String openid = node.path("openid").asText("");
        if (isBlank(openid)) {
            log.warn("[微信登录] code2Session 返回结果缺少 openid");
            throw new BusinessException("微信登录失败，请稍后重试");
        }
        return openid;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** 真正发起 HTTP 调用的部分单独抽出，便于单元测试注入桩实现 */
    interface CodeSessionClient {
        JsonNode code2Session(String appId, String secret, String code);
    }

    private static JsonNode callCode2Session(String appId, String secret, String code) {
        String url = CODE2SESSION_URL
                + "?appid=" + URLEncoder.encode(appId, StandardCharsets.UTF_8)
                + "&secret=" + URLEncoder.encode(secret, StandardCharsets.UTF_8)
                + "&js_code=" + URLEncoder.encode(code, StandardCharsets.UTF_8)
                + "&grant_type=authorization_code";
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        try {
            HttpResponse<String> response = client.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new ObjectMapper().readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException("微信登录服务暂时不可用，请稍后重试");
        } catch (Exception e) {
            log.error("[微信登录] 调用 code2Session 异常", e);
            throw new BusinessException("微信登录服务暂时不可用，请稍后重试");
        }
    }
}
