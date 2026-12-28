package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.system.entity.SysUser;
import com.xingong.activitymanage.system.vo.UserInfoVO;

import java.util.List;

/**
 * 认证服务
 */
public interface AuthService {

    /**
     * 登录，成功返回 token
     */
    String login(String username, String password);

    /**
     * 统一登录态签发：生成 JWT 并写入 Redis LoginUser。
     *
     * <p>用户名密码登录与微信登录都必须走这里，保证两个入口最终进入完全相同的认证链
     * （同一套 JWT、同一套 Redis LoginUser、同一套角色来源），不产生第二套登录态。</p>
     *
     * @param user      已通过身份校验的用户
     * @param roleCodes 该用户的角色编码（来自 global_builtin_assignment）
     * @return 签发给客户端的 token
     */
    String issueToken(SysUser user, List<String> roleCodes);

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

    UserInfoVO switchWorkspace(String workspace);
    UserInfoVO switchOrganization(Long organizationId);

    /** 指定用户是否必须先修改初始/重置密码 */
    boolean isPasswordChangeRequired(Long userId);

    /** 通过 token 判断该登录用户是否必须先修改密码 */
    boolean isPasswordChangeRequired(String token);

    /** 标记用户下次登录必须修改密码（导入/管理员重置时使用） */
    void markPasswordChangeRequired(Long userId);

    /** 清除强制修改密码标记 */
    void clearPasswordChangeRequired(Long userId);

    /**
     * 当前登录用户修改密码，成功返回新的 token。
     * 修改后清除强制改密标记，并使旧登录态失效。
     */
    String changePassword(String oldPassword, String newPassword);
}
