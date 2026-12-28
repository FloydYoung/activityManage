package com.xingong.activitymanage.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * AI 服务调用配置。
 *
 * <p>Base URL 与 Token 全部来自 Spring Boot 配置 / 环境变量，不硬编码；
 * Token 只用于 Spring Boot -> AI 服务的服务间认证，不返回给前端。</p>
 */
@Component
@ConfigurationProperties(prefix = "ai.service")
public class AiServiceProperties {

    /** AI 服务地址，默认本机 FastAPI 服务 */
    private String baseUrl = "http://127.0.0.1:8001";

    /** 可选服务间认证 Token，对应 AI 服务 X-AI-Service-Token */
    private String serviceToken = "";

    /** 建立连接超时（毫秒） */
    private int connectTimeoutMs = 3000;

    /** 读取响应超时（毫秒） */
    private int readTimeoutMs = 310000;

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getServiceToken() {
        return serviceToken;
    }

    public void setServiceToken(String serviceToken) {
        this.serviceToken = serviceToken;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs > 0 ? connectTimeoutMs : 3000;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs > 0 ? readTimeoutMs : 310000;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }
}
