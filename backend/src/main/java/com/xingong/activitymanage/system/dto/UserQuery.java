package com.xingong.activitymanage.system.dto;

import com.xingong.activitymanage.common.dto.PageQuery;

/**
 * 系统用户分页查询条件
 */
public class UserQuery extends PageQuery {

    /** 登录账号模糊匹配 */
    private String username;

    /** 姓名模糊匹配 */
    private String realName;

    /** 状态（1启用 0停用，空查全部） */
    private Integer status;

    /** 按角色过滤 */
    private Long roleId;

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

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Long getRoleId() {
        return roleId;
    }

    public void setRoleId(Long roleId) {
        this.roleId = roleId;
    }
}
