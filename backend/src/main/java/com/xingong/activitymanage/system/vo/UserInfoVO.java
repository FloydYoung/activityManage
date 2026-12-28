package com.xingong.activitymanage.system.vo;

import java.util.List;
import java.util.Set;

/**
 * 当前登录用户信息
 */
public class UserInfoVO {

    private OrganizationContext organizationContext;

    public OrganizationContext getOrganizationContext() { return organizationContext; }
    public void setOrganizationContext(OrganizationContext value) { organizationContext = value; }

    public String workspace;
    public List<com.xingong.activitymanage.common.security.DynamicAccess.Grant> customGrants;
    public Set<String> pagePermissions, actionPermissions;
    public List<String> workspaces;
    private Long userId;
    private String username;
    private String realName;
    private List<String> roles;
    private Set<String> permissions;
    /** 首次登录/管理员重置后必须先修改密码 */
    private Boolean mustChangePassword;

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

    public Boolean getMustChangePassword() {
        return mustChangePassword;
    }

    public void setMustChangePassword(Boolean mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }
}
