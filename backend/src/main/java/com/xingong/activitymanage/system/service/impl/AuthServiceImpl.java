package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.JwtUtils;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.framework.redis.RedisCache;
import com.xingong.activitymanage.system.entity.SysRole;
import com.xingong.activitymanage.system.entity.SysUser;
import com.xingong.activitymanage.system.mapper.SysRoleMapper;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import com.xingong.activitymanage.system.service.AuthService;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.xingong.activitymanage.system.vo.UserInfoVO;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 认证服务实现
 */
@Service
public class AuthServiceImpl implements AuthService {

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final RedisCache redisCache;
    private final OrganizationPermissionService organizationPermissions;

    public AuthServiceImpl(SysUserMapper sysUserMapper,
                           SysRoleMapper sysRoleMapper,
                           PasswordEncoder passwordEncoder,
                           JwtUtils jwtUtils,
                           RedisCache redisCache, OrganizationPermissionService organizationPermissions) {
        this.organizationPermissions = organizationPermissions;
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtils = jwtUtils;
        this.redisCache = redisCache;
    }

    @Override
    public String login(String username, String password) {
        SysUser user = sysUserMapper.selectByUsername(username);
        if (user == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new BusinessException("用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != Constants.USER_STATUS_ENABLED) {
            throw new BusinessException("账号已被禁用");
        }

        List<String> roleCodes = sysRoleMapper.selectRolesByUserId(user.getId()).stream()
                .map(SysRole::getRoleCode)
                .collect(Collectors.toList());

        return issue(user, roleCodes, false);
    }

    @Override
    public String issueToken(SysUser user, List<String> roleCodes) {
        return issue(user, roleCodes, true);
    }

    private String issue(SysUser user, List<String> roleCodes, boolean mini) {
        LoginUser loginUser = new LoginUser();
        loginUser.miniSession = mini;
        loginUser.setUserId(user.getId());
        loginUser.setUsername(user.getUsername());
        loginUser.setRealName(user.getRealName());
        loginUser.setRoles(roleCodes);
        loginUser.setPermissions(Collections.emptySet());
        loginUser.setLoginTime(System.currentTimeMillis());
        var context = organizationPermissions.resolve(loginUser);
        loginUser.setCurrentOrganizationId(context.currentOrganizationId());

        if (!mini) {
            com.xingong.activitymanage.common.security.WorkspacePolicy.apply(loginUser, context, null, false);
            loginUser.workspace = loginUser.activeWorkspace;
        }
        String token = jwtUtils.createToken(loginUser);
        loginUser.setToken(token);
        loginUser.setExpireTime(System.currentTimeMillis() + jwtUtils.getExpireMinutes() * 60 * 1000L);

        String uuid = jwtUtils.getUuid(token);
        redisCache.setObject(Constants.LOGIN_TOKEN_KEY + user.getId() + ":" + uuid, loginUser,
                jwtUtils.getExpireMinutes(), TimeUnit.MINUTES);
        return token;
    }

    @Override
    public void logout(String token) {
        if (token == null || token.isEmpty()) {
            return;
        }
        try {
            String uuid = jwtUtils.getUuid(token);
            Long userId = jwtUtils.getUserId(token);
            redisCache.deleteObject(Constants.LOGIN_TOKEN_KEY + userId + ":" + uuid);
        } catch (Exception ignored) {
            // token 非法，无需处理
        }
    }

    @Override
    public void invalidateTokens(Long userId) {
        redisCache.deleteByPattern(Constants.LOGIN_TOKEN_KEY + userId + ":*");
    }

    @Override
    public UserInfoVO getInfo() {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "未登录");
        }
        UserInfoVO vo = new UserInfoVO();
        vo.setUserId(loginUser.getUserId());
        vo.setUsername(loginUser.getUsername());
        vo.setRealName(loginUser.getRealName());
        vo.setRoles(loginUser.effectiveRoles());
        vo.workspace = loginUser.activeWorkspace;
        vo.workspaces = loginUser.workspaces;
        vo.setOrganizationContext(organizationPermissions.current());
        var access=com.xingong.activitymanage.common.security.DynamicAccess.current();
        vo.customGrants=access.active(loginUser);
        vo.pagePermissions=access.codes(loginUser,"PAGE");
        vo.actionPermissions=access.codes(loginUser,"ACTION");
        vo.setPermissions(com.xingong.activitymanage.common.security.DynamicAccess.custom(loginUser.activeWorkspace)
                ?access.codes(loginUser,null):loginUser.getPermissions());
        vo.setMustChangePassword(isPasswordChangeRequired(loginUser.getUserId()));
        return vo;
    }

    @Override
    public UserInfoVO switchOrganization(Long organizationId) {
        var user=SecurityUtils.getLoginUser();
        var context=organizationPermissions.switchTo(organizationId);
        // 切换组织不能把自定义身份隐式升级为平台、行政或财务工作空间。
        if(com.xingong.activitymanage.common.security.DynamicAccess.custom(user.activeWorkspace)
                && user.dynamic.assigned(organizationId))
            return select(context,com.xingong.activitymanage.common.security.DynamicAccess.ORG);
        return select(context,null);
    }

    @Override
    public UserInfoVO switchWorkspace(String workspace) {
        if (SecurityUtils.getLoginUser().miniSession) throw new BusinessException(403, "请使用管理端");
        return select(organizationPermissions.resolve(SecurityUtils.getLoginUser()), workspace);
    }

    private UserInfoVO select(com.xingong.activitymanage.system.vo.OrganizationContext context, String workspace) {
        LoginUser user = SecurityUtils.getLoginUser();
        String key = Constants.LOGIN_TOKEN_KEY + user.getUserId() + ":" + jwtUtils.getUuid(user.getToken());
        Long previous = user.getCurrentOrganizationId();
        String oldWorkspace = user.workspace;
        var oldContext = user.getOrganizationContext();
        var oldChoices = user.workspaces;
        var oldActive = user.activeWorkspace;
        var oldRoles = user.effectiveRoles();
        if (user.miniSession) com.xingong.activitymanage.common.security.WorkspacePolicy.applyMini(user, context);
        else com.xingong.activitymanage.common.security.WorkspacePolicy.apply(user, context, workspace, workspace != null);
        user.workspace = user.activeWorkspace;
        user.setCurrentOrganizationId(context.currentOrganizationId());
        try {
            if (!redisCache.updateExistingSession(key, user))
                throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "登录已过期");
        } catch (RuntimeException e) {
            user.workspace = oldWorkspace;
            user.setOrganizationContext(oldContext);
            user.workspaces = oldChoices;
            user.activeWorkspace = oldActive;
            user.restoreEffectiveRoles(oldRoles);
            user.setCurrentOrganizationId(previous);
            throw e;
        }

        return getInfo();
    }

    @Override
    public boolean isPasswordChangeRequired(Long userId) {
        if (userId == null) {
            return false;
        }
        Integer value = sysUserMapper.selectMustChangePassword(userId);
        // 查询失败时抛出异常，不能因缓存/DB 异常默认放行
        return value != null && value == 1;
    }

    @Override
    public boolean isPasswordChangeRequired(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        try {
            return isPasswordChangeRequired(jwtUtils.getUserId(token));
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void markPasswordChangeRequired(Long userId) {
        if (userId == null) {
            throw new BusinessException("用户ID不能为空");
        }
        sysUserMapper.updateMustChangePassword(userId, 1);
        // 兼容旧版本：同步/清理 Redis 标记，但数据库是唯一可靠来源
        redisCache.deleteObject(Constants.PASSWORD_CHANGE_REQUIRED_KEY + userId);
    }

    @Override
    public void clearPasswordChangeRequired(Long userId) {
        if (userId != null) {
            sysUserMapper.updateMustChangePassword(userId, 0);
            redisCache.deleteObject(Constants.PASSWORD_CHANGE_REQUIRED_KEY + userId);
        }
    }

    @Override
    public String changePassword(String oldPassword, String newPassword) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "未登录");
        }
        if (oldPassword == null || newPassword == null || newPassword.isBlank()) {
            throw new BusinessException("密码不能为空");
        }
        if (oldPassword.equals(newPassword)) {
            throw new BusinessException("新密码不能与原密码相同");
        }
        SysUser user = sysUserMapper.selectById(loginUser.getUserId());
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new BusinessException("原密码错误");
        }
        sysUserMapper.updatePassword(user.getId(), passwordEncoder.encode(newPassword));
        clearPasswordChangeRequired(user.getId());
        invalidateTokens(user.getId());
        // 旧 token 已失效；用新密码签发新的登录态，避免用户改密后被强制退出
        if (loginUser.miniSession) return issueToken(user, sysRoleMapper.selectRolesByUserId(user.getId()).stream()
                .map(SysRole::getRoleCode).toList());
        return login(user.getUsername(), newPassword);
    }
}
