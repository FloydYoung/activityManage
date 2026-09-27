package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.system.entity.SysRole;
import com.xingong.activitymanage.system.entity.SysUser;
import com.xingong.activitymanage.system.entity.WechatBinding;
import com.xingong.activitymanage.system.mapper.SysRoleMapper;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import com.xingong.activitymanage.system.mapper.WechatBindingMapper;
import com.xingong.activitymanage.system.service.AuthService;
import com.xingong.activitymanage.system.service.WxAuthService;
import com.xingong.activitymanage.system.wechat.WxCodeResolver;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 微信小程序认证服务实现。
 *
 * <p>微信只是新增一个登录入口：解析出 openid 后仍需通过 {@code sys_user_wechat}
 * 找到 sys_user，再由 {@link AuthService#issueToken} 进入现有 JWT + Redis 认证链。
 * 本类不判断任何业务权限，也不感知 student/activity 等业务表。</p>
 */
@Service
public class WxAuthServiceImpl implements WxAuthService {

    /** 小程序不开放给学院管理员，ADMIN 请继续使用 Web 管理端 */
    private static final String ADMIN_REJECT_MESSAGE = "当前账号请使用 Web 管理端";

    private final WxCodeResolver wxCodeResolver;
    private final WechatBindingMapper wechatBindingMapper;
    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;

    public WxAuthServiceImpl(WxCodeResolver wxCodeResolver,
                             WechatBindingMapper wechatBindingMapper,
                             SysUserMapper sysUserMapper,
                             SysRoleMapper sysRoleMapper,
                             PasswordEncoder passwordEncoder,
                             AuthService authService) {
        this.wxCodeResolver = wxCodeResolver;
        this.wechatBindingMapper = wechatBindingMapper;
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
    }

    @Override
    public String login(String code) {
        String openid = wxCodeResolver.resolveOpenid(code);
        WechatBinding binding = wechatBindingMapper.selectByOpenid(openid);
        if (binding == null) {
            throw new BusinessException("该微信尚未绑定系统账号");
        }
        SysUser user = sysUserMapper.selectById(binding.getUserId());
        if (user == null) {
            throw new BusinessException("该微信尚未绑定系统账号");
        }

        List<String> roleCodes = requireMiniProgramRoles(user);
        String token = authService.issueToken(user, roleCodes);
        wechatBindingMapper.updateLastLoginTime(user.getId());
        return token;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String bind(String code, String username, String password) {
        String openid = wxCodeResolver.resolveOpenid(code);

        // 1. 同一个微信只能绑定一个系统账号
        if (wechatBindingMapper.selectByOpenid(openid) != null) {
            throw new BusinessException("该微信已绑定其他系统账号");
        }

        // 2. 绑定到哪个账号由「用户名 + 密码」决定，这是唯一可证明账号归属的凭据
        SysUser user = sysUserMapper.selectByUsername(username);
        if (user == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new BusinessException("用户名或密码错误");
        }
        List<String> roleCodes = requireMiniProgramRoles(user);

        // 3. 同一个系统账号只能绑定一个微信
        if (wechatBindingMapper.selectByUserId(user.getId()) != null) {
            throw new BusinessException("该账号已绑定其他微信");
        }

        WechatBinding binding = new WechatBinding();
        binding.setUserId(user.getId());
        binding.setOpenid(openid);
        try {
            wechatBindingMapper.insert(binding);
        } catch (DuplicateKeyException e) {
            // 并发绑定兜底：UNIQUE(openid) / UNIQUE(user_id) 保证只有一个请求成功
            throw new BusinessException("该微信或该账号已被绑定，请刷新后重试");
        }

        String token = authService.issueToken(user, roleCodes);
        wechatBindingMapper.updateLastLoginTime(user.getId());
        return token;
    }

    /**
     * 校验账号状态与角色，返回可供签发登录态的角色编码。
     *
     * <p>ADMIN 一律拒绝：小程序只服务 STUDENT 与 ACTIVITY_OWNER。</p>
     */
    private List<String> requireMiniProgramRoles(SysUser user) {
        if (user.getStatus() == null || user.getStatus() != Constants.USER_STATUS_ENABLED) {
            throw new BusinessException("账号已被禁用");
        }
        List<String> roleCodes = sysRoleMapper.selectRolesByUserId(user.getId()).stream()
                .map(SysRole::getRoleCode)
                .collect(Collectors.toList());
        if (roleCodes.contains(Constants.ROLE_ADMIN)) {
            throw new BusinessException(ADMIN_REJECT_MESSAGE);
        }
        return roleCodes;
    }
}
