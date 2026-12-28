package com.xingong.activitymanage.framework.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 数据库口令来源校验。
 *
 * <p>数据库口令必须由 DB_PASSWORD 环境变量（或未跟踪的本地配置）提供；
 * 缺失、空白或仍是未解析的占位符时拒绝启动，避免使用空口令/默认口令连接数据库。</p>
 *
 * <p>本类只校验配置是否存在，不读取、不输出、不记录口令内容。</p>
 */
@Component
public class DataSourceCredentialValidator {

    @Value("${spring.datasource.password:}")
    private String password;

    @PostConstruct
    void validatePasswordConfigured() {
        if (password == null || password.isBlank() || password.startsWith("${")) {
            throw new IllegalStateException("DB_PASSWORD 未配置，服务拒绝启动");
        }
    }
}
