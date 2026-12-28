package com.xingong.activitymanage.system.entity;

import java.time.LocalDateTime;

/**
 * 微信身份绑定实体（sys_user_wechat）
 *
 * <p>仅记录「微信 openid ↔ sys_user」的对应关系，是登录入口的一部分，
 * 不参与任何业务判定：角色仍来自 global_builtin_assignment，数据归属仍由 JWT 中的 userId 决定。</p>
 */
public class WechatBinding {

    private Long id;
    private Long userId;
    private String openid;
    private String unionid;
    private LocalDateTime bindTime;
    private LocalDateTime lastLoginTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getOpenid() {
        return openid;
    }

    public void setOpenid(String openid) {
        this.openid = openid;
    }

    public String getUnionid() {
        return unionid;
    }

    public void setUnionid(String unionid) {
        this.unionid = unionid;
    }

    public LocalDateTime getBindTime() {
        return bindTime;
    }

    public void setBindTime(LocalDateTime bindTime) {
        this.bindTime = bindTime;
    }

    public LocalDateTime getLastLoginTime() {
        return lastLoginTime;
    }

    public void setLastLoginTime(LocalDateTime lastLoginTime) {
        this.lastLoginTime = lastLoginTime;
    }
}
