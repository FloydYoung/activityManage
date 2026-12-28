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
import com.xingong.activitymanage.system.vo.MiniLoginVO;
import com.xingong.activitymanage.system.wechat.WxCodeResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(WxAuthServiceImpl.class);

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
        WechatBinding existing = wechatBindingMapper.selectByUserId(user.getId());
        if (existing != null) {
            // 真实微信身份已绑定该账号：保持"一账号一微信"约束，明确提示冲突
            if (!isDevOpenid(existing.getOpenid())) {
                throw new BusinessException("该账号已绑定其他微信");
            }
            // 开发期遗留绑定：openid 由一次性 code 推导，每次 wx.login() 都会变化，
            // 按常规"已绑定"拒绝会让同一个微信号永远无法再次绑定同一账号。
            // 此处密码已校验通过（账号归属已证明），原地替换 openid：
            // 不新增记录、不删除记录、不改变 user_id，也不涉及任何硬编码身份。
            try {
                wechatBindingMapper.replaceDevOpenid(existing.getId(), openid);
            } catch (DuplicateKeyException e) {
                throw new BusinessException("该微信已被绑定，请刷新后重试");
            }
            String token = authService.issueToken(user, roleCodes);
            wechatBindingMapper.updateLastLoginTime(user.getId());
            return token;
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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MiniLoginVO miniLogin(String code, String username, String password) {
        // 1. 账号密码是唯一登录凭据，与 Web 端使用同一个 PasswordEncoder
        SysUser user = sysUserMapper.selectByUsername(username);
        if (user == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new BusinessException("用户名或密码错误");
        }

        // 2. 小程序只服务学生与活动负责人；禁用账号与 ADMIN 在这里被拒绝
        List<String> roleCodes = requireMiniProgramRoles(user);
        if (!roleCodes.contains(Constants.ROLE_STUDENT)
                && !roleCodes.contains(Constants.ROLE_ACTIVITY_OWNER)) {
            throw new BusinessException("当前账号没有小程序访问权限");
        }

        // 3. 微信绑定是首次登录的附带动作，不参与登录判定：
        //    已有绑定 → 不动；未绑定 → 用本次 code 建立一次；失败也不阻断登录。
        BindingOutcome outcome = ensureBoundOnce(user, code);

        // 4. 与 Web 登录完全相同的 JWT + Redis 登录态
        String token = authService.issueToken(user, roleCodes);
        return new MiniLoginVO(token, outcome.status(), outcome.message(),
                authService.isPasswordChangeRequired(user.getId()));
    }

    /**
     * 首次登录时补建微信绑定（幂等）。
     *
     * <p>判断依据是 {@code user_id}：只要该账号已有任意一条绑定记录就不再写入，
     * 因此即使 {@code wx.login()} 的 code 每次都变，也不会重复绑定、不会新增记录、
     * 更不会因为 openid 变化而要求重新登录。</p>
     */
    private BindingOutcome ensureBoundOnce(SysUser user, String code) {
        if (wechatBindingMapper.selectByUserId(user.getId()) != null) {
            return new BindingOutcome(MiniLoginVO.BINDING_BOUND, null);
        }
        if (code == null || code.trim().isEmpty()) {
            return new BindingOutcome(MiniLoginVO.BINDING_SKIPPED,
                    "未获取到微信登录凭证，本次未建立微信绑定");
        }

        String openid;
        try {
            openid = wxCodeResolver.resolveOpenid(code);
        } catch (BusinessException e) {
            // 微信凭证失效不应阻断账号密码登录
            log.warn("[小程序登录] 微信凭证解析失败，跳过首次绑定 userId={}", user.getId());
            return new BindingOutcome(MiniLoginVO.BINDING_UNAVAILABLE,
                    "微信绑定暂未完成，本次以账号密码登录");
        }
        if (wechatBindingMapper.selectByOpenid(openid) != null) {
            log.info("[小程序登录] 当前微信已绑定其他账号，跳过首次绑定 userId={}", user.getId());
            return new BindingOutcome(MiniLoginVO.BINDING_CONFLICT,
                    "当前微信已绑定其他系统账号，本次以账号密码登录");
        }

        WechatBinding binding = new WechatBinding();
        binding.setUserId(user.getId());
        binding.setOpenid(openid);
        try {
            wechatBindingMapper.insert(binding);
            return new BindingOutcome(MiniLoginVO.BINDING_CREATED, null);
        } catch (DuplicateKeyException e) {
            // 并发登录：另一个请求已完成绑定
            if (wechatBindingMapper.selectByUserId(user.getId()) != null) {
                return new BindingOutcome(MiniLoginVO.BINDING_BOUND, null);
            }
            return new BindingOutcome(MiniLoginVO.BINDING_CONFLICT,
                    "当前微信已绑定其他系统账号，本次以账号密码登录");
        }
    }

    /** 绑定补建结果：只影响提示，不影响登录成败 */
    private record BindingOutcome(String status, String message) {
    }

    /** 开发解析器产生的 openid（一次性 code 推导，不代表稳定微信身份） */
    private boolean isDevOpenid(String openid) {
        return openid != null && openid.startsWith(WxCodeResolver.DEV_OPENID_PREFIX);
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
