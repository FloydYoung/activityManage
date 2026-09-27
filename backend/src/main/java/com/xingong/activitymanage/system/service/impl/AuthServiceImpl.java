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

    public AuthServiceImpl(SysUserMapper sysUserMapper,
                           SysRoleMapper sysRoleMapper,
                           PasswordEncoder passwordEncoder,
                           JwtUtils jwtUtils,
                           RedisCache redisCache) {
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

        return issueToken(user, roleCodes);
    }

    @Override
    public String issueToken(SysUser user, List<String> roleCodes) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getId());
        loginUser.setUsername(user.getUsername());
        loginUser.setRealName(user.getRealName());
        loginUser.setRoles(roleCodes);
        loginUser.setPermissions(Collections.emptySet());
        loginUser.setLoginTime(System.currentTimeMillis());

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
        vo.setRoles(loginUser.getRoles());
        vo.setPermissions(loginUser.getPermissions());
        return vo;
    }
}
