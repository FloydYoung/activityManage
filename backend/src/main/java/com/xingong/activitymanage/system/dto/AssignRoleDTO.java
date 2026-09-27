package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 用户角色分配请求（覆盖式分配）
 */
public class AssignRoleDTO {

    @NotNull(message = "角色集合不能为空")
    private List<Long> roleIds;

    public List<Long> getRoleIds() {
        return roleIds;
    }

    public void setRoleIds(List<Long> roleIds) {
        this.roleIds = roleIds;
    }
}
