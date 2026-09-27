package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.system.vo.UserInfoVO;

/**
 * 认证服务
 */
public interface AuthService {

    /**
     * 登录，成功返回 token
     */
    String login(String username, String password);

    /**
     * 退出登录，使 token 失效
     */
    void logout(String token);

    /**
     * 使指定用户的全部登录态失效（修改密码/停用/角色变更/删除时调用）
     */
    void invalidateTokens(Long userId);

    /**
     * 获取当前登录用户信息
     */
    UserInfoVO getInfo();
}
