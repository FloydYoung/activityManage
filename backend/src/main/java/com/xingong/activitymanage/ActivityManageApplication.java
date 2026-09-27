package com.xingong.activitymanage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 信工学院活动综合管理系统 - 后端启动类
 *
 * 排除 UserDetailsService 自动配置：本系统登录采用自研 JWT + BCrypt 手动校验，
 * 不使用 Spring Security 默认的 InMemoryUserDetailsManager，故无需生成默认密码。
 *
 * 启用定时任务：用于活动状态机自动流转（已发布 → 进行中 → 已结束）。
 */
@SpringBootApplication(exclude = {UserDetailsServiceAutoConfiguration.class})
@EnableScheduling
public class ActivityManageApplication {

    public static void main(String[] args) {
        SpringApplication.run(ActivityManageApplication.class, args);
    }
}
