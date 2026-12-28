package com.xingong.activitymanage.framework.config;

import org.springframework.context.annotation.Configuration;

/**
 * Web MVC 配置。
 *
 * <p>成果照片与活动海报不再映射为 /files/** 静态目录；
 * 统一通过受控接口 /api/files/{fileId} 读取，避免已知 UUID URL 绕过业务权限。</p>
 */
@Configuration
public class WebMvcConfig {
}
