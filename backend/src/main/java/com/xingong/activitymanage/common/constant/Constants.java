package com.xingong.activitymanage.common.constant;

/**
 * 通用常量
 */
public class Constants {

    /** 认证请求头 */
    public static final String TOKEN_HEADER = "Authorization";

    /** Token 前缀 */
    public static final String TOKEN_PREFIX = "Bearer ";

    /** 登录用户 Redis key 前缀 */
    public static final String LOGIN_TOKEN_KEY = "login_tokens:";

    /** 首次登录/管理员重置后强制修改密码标记前缀 */
    public static final String PASSWORD_CHANGE_REQUIRED_KEY = "password_change_required:";

    /** 角色前缀 */
    public static final String ROLE_PREFIX = "ROLE_";

    /** 角色编码 */
    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_ACTIVITY_OWNER = "ACTIVITY_OWNER";
    public static final String ROLE_STUDENT = "STUDENT";

    /** 账号状态：启用 */
    public static final int USER_STATUS_ENABLED = 1;

    /** 账号状态：禁用 */
    public static final int USER_STATUS_DISABLED = 0;

    /** 重置密码时的默认密码 */
    public static final String DEFAULT_PASSWORD = "123456";

    private Constants() {
    }
}
