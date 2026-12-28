package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.dto.LoginBody;
import com.xingong.activitymanage.system.dto.MiniLoginBody;
import com.xingong.activitymanage.system.dto.PasswordChangeDTO;
import com.xingong.activitymanage.system.dto.WxBindBody;
import com.xingong.activitymanage.system.dto.WxLoginBody;
import com.xingong.activitymanage.system.login.LoginAttemptLimiter;
import com.xingong.activitymanage.system.service.AuthService;
import com.xingong.activitymanage.system.service.WxAuthService;
import com.xingong.activitymanage.system.vo.LoginVO;
import com.xingong.activitymanage.system.vo.MiniLoginVO;
import com.xingong.activitymanage.system.vo.UserInfoVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String BAD_CREDENTIALS_MESSAGE = "用户名或密码错误";

    private final AuthService authService;
    private final WxAuthService wxAuthService;
    private final LoginAttemptLimiter loginAttemptLimiter;

    public AuthController(AuthService authService, WxAuthService wxAuthService,
                          LoginAttemptLimiter loginAttemptLimiter) {
        this.authService = authService;
        this.wxAuthService = wxAuthService;
        this.loginAttemptLimiter = loginAttemptLimiter;
    }

    /**
     * 登录
     */
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginBody loginBody,
                                 HttpServletRequest request) {
        String username = loginBody.getUsername();
        String clientIp = loginAttemptLimiter.resolveClientIp(request);
        loginAttemptLimiter.beforeAttempt(username, clientIp);
        String token;
        try {
            token = authService.login(username, loginBody.getPassword());
        } catch (BusinessException e) {
            if (BAD_CREDENTIALS_MESSAGE.equals(e.getMessage())) {
                loginAttemptLimiter.onPasswordFailure(username);
            }
            throw e;
        }
        loginAttemptLimiter.onLoginSuccess(username);
        return Result.success("登录成功", new LoginVO(token, authService.isPasswordChangeRequired(token)));
    }

    /**
     * 小程序账号密码登录（主登录方式）。
     *
     * <p>首次登录时若该账号尚未绑定微信，会顺带完成一次绑定；之后每次登录
     * 只校验账号密码，不再受 openid / code 变化影响。</p>
     */
    @PostMapping("/mini-login")
    public Result<MiniLoginVO> miniLogin(@Valid @RequestBody MiniLoginBody body,
                                         HttpServletRequest request) {
        String username = body.getUsername();
        String clientIp = loginAttemptLimiter.resolveClientIp(request);
        loginAttemptLimiter.beforeAttempt(username, clientIp);
        MiniLoginVO vo;
        try {
            vo = wxAuthService.miniLogin(body.getCode(), username, body.getPassword());
        } catch (BusinessException e) {
            if (BAD_CREDENTIALS_MESSAGE.equals(e.getMessage())) {
                loginAttemptLimiter.onPasswordFailure(username);
            }
            throw e;
        }
        loginAttemptLimiter.onLoginSuccess(username);
        return Result.success("登录成功", vo);
    }

    /**
     * 微信小程序登录：code → 已绑定的系统账号 → 与用户名密码登录相同的 JWT + Redis 登录态
     */
    @PostMapping("/wx-login")
    public Result<LoginVO> wxLogin(@Valid @RequestBody WxLoginBody wxLoginBody) {
        String token = wxAuthService.login(wxLoginBody.getCode());
        return Result.success("登录成功", new LoginVO(token, authService.isPasswordChangeRequired(token)));
    }

    /**
     * 微信首次绑定：微信身份 + 已有系统账号的用户名密码，绑定成功后直接登录
     */
    @PostMapping("/wx-bind")
    public Result<LoginVO> wxBind(@Valid @RequestBody WxBindBody wxBindBody,
                                  HttpServletRequest request) {
        String username = wxBindBody.getUsername();
        String clientIp = loginAttemptLimiter.resolveClientIp(request);
        loginAttemptLimiter.beforeAttempt(username, clientIp);
        String token;
        try {
            token = wxAuthService.bind(wxBindBody.getCode(), username, wxBindBody.getPassword());
        } catch (BusinessException e) {
            if (BAD_CREDENTIALS_MESSAGE.equals(e.getMessage())) {
                loginAttemptLimiter.onPasswordFailure(username);
            }
            throw e;
        }
        loginAttemptLimiter.onLoginSuccess(username);
        return Result.success("绑定成功", new LoginVO(token, authService.isPasswordChangeRequired(token)));
    }

    /** 当前登录用户修改密码；首次登录/管理员重置后也通过此接口完成强制改密 */
    @PutMapping("/password")
    public Result<LoginVO> changePassword(@Valid @RequestBody PasswordChangeDTO dto) {
        String token = authService.changePassword(dto.getOldPassword(), dto.getNewPassword());
        return Result.success("密码修改成功", new LoginVO(token, false));
    }

    /**
     * 退出登录
     */
    @PostMapping("/logout")
    public Result<Void> logout() {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser != null) {
            authService.logout(loginUser.getToken());
        }
        return Result.success();
    }

    /**
     * 当前登录用户信息
     */
    @GetMapping("/info")
    public Result<UserInfoVO> info() {
        return Result.success(authService.getInfo());
    }

    /**
     * 仅学院管理员可访问（演示角色权限校验）
     */
    @GetMapping("/admin-only")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<String> adminOnly() {
        return Result.success("当前用户具备学院管理员权限");
    }
}
