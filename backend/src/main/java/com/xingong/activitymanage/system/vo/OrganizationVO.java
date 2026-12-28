package com.xingong.activitymanage.system.vo;

import com.xingong.activitymanage.system.entity.Organization;
import java.util.ArrayList;
import java.util.List;

public class OrganizationVO extends Organization {
    private String parentName;
    private final List<OrganizationVO> children = new ArrayList<>();

    public String getParentName() { return parentName; }
    public void setParentName(String parentName) { this.parentName = parentName; }
    public List<OrganizationVO> getChildren() { return children; }
}
