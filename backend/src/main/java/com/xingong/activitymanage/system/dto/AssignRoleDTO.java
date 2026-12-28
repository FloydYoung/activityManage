package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 用户角色分配请求（覆盖式分配）
 */
public class AssignRoleDTO {

    @NotNull(message = "角色集合不能为空")
    private List<Long> roleIds;
    private List<Long> previousRoleIds;
    @jakarta.validation.constraints.Size(max=200)
    private String remark;
    public void setRemark(String remark) { this.remark = remark; }
    public String getRemark() { return remark; }
    public List<Long> getPreviousRoleIds() { return previousRoleIds; }
    public void setPreviousRoleIds(List<Long> ids) { previousRoleIds=ids; }

    public List<Long> getRoleIds() {
        return roleIds;
    }

    public void setRoleIds(List<Long> roleIds) {
        this.roleIds = roleIds;
    }
}
