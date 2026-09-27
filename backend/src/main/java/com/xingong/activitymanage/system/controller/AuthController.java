package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.dto.LoginBody;
import com.xingong.activitymanage.system.dto.WxBindBody;
import com.xingong.activitymanage.system.dto.WxLoginBody;
import com.xingong.activitymanage.system.service.AuthService;
import com.xingong.activitymanage.system.service.WxAuthService;
import com.xingong.activitymanage.system.vo.LoginVO;
import com.xingong.activitymanage.system.vo.UserInfoVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final WxAuthService wxAuthService;

    public AuthController(AuthService authService, WxAuthService wxAuthService) {
        this.authService = authService;
        this.wxAuthService = wxAuthService;
    }

    /**
     * 登录
     */
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginBody loginBody) {
        String token = authService.login(loginBody.getUsername(), loginBody.getPassword());
        return Result.success("登录成功", new LoginVO(token));
    }

    /**
     * 微信小程序登录：code → 已绑定的系统账号 → 与用户名密码登录相同的 JWT + Redis 登录态
     */
    @PostMapping("/wx-login")
    public Result<LoginVO> wxLogin(@Valid @RequestBody WxLoginBody wxLoginBody) {
        String token = wxAuthService.login(wxLoginBody.getCode());
        return Result.success("登录成功", new LoginVO(token));
    }

    /**
     * 微信首次绑定：微信身份 + 已有系统账号的用户名密码，绑定成功后直接登录
     */
    @PostMapping("/wx-bind")
    public Result<LoginVO> wxBind(@Valid @RequestBody WxBindBody wxBindBody) {
        String token = wxAuthService.bind(wxBindBody.getCode(), wxBindBody.getUsername(),
                wxBindBody.getPassword());
        return Result.success("绑定成功", new LoginVO(token));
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
