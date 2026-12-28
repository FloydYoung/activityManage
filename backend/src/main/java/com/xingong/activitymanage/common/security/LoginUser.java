package com.xingong.activitymanage.common.security;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.xingong.activitymanage.system.vo.OrganizationContext;
import java.io.Serializable;
import java.util.List;
import java.util.Set;

/**
 * 登录用户信息（登录成功后写入 Redis）
 */
public class LoginUser implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 用户ID */
    private Long userId;

    /** 登录账号 */
    private String username;

    /** 真实姓名 */
    private String realName;

    /** 角色编码列表 */
    private List<String> roles;

    /** 权限标识列表（当前仅基于角色，预留） */
    private Set<String> permissions;

    // 会话只记录组织选择，授权快照严格限定在本次认证请求。
    private Long currentOrganizationId;
    public boolean miniSession;
    public String workspace;
    @JsonIgnore public transient String activeWorkspace;
    @JsonIgnore public transient DynamicAccess dynamic;
    @JsonIgnore public transient List<String> workspaces;
    @JsonIgnore transient List<String> effective;
    public void restoreEffectiveRoles(List<String> previous) { effective = previous; }
    public List<String> effectiveRoles() { return effective == null ? roles : effective; }
    @JsonIgnore
    private transient OrganizationContext organizationContext;

    public Long getCurrentOrganizationId() { return currentOrganizationId; }
    public void setCurrentOrganizationId(Long id) { currentOrganizationId = id; }
    @JsonIgnore
    public OrganizationContext getOrganizationContext() { return organizationContext; }
    public void setOrganizationContext(OrganizationContext value) { organizationContext = value; }

    /** 当前 token */
    private String token;

    /** 登录时间（毫秒时间戳） */
    private Long loginTime;

    /** 过期时间（毫秒时间戳） */
    private Long expireTime;

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public List<String> getRoles() {
        return roles;
    }

    public void setRoles(List<String> roles) {
        this.roles = roles;
    }

    public Set<String> getPermissions() {
        return permissions;
    }

    public void setPermissions(Set<String> permissions) {
        this.permissions = permissions;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public Long getLoginTime() {
        return loginTime;
    }

    public void setLoginTime(Long loginTime) {
        this.loginTime = loginTime;
    }

    public Long getExpireTime() {
        return expireTime;
    }

    public void setExpireTime(Long expireTime) {
        this.expireTime = expireTime;
    }
}
