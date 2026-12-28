package com.xingong.activitymanage.system.vo;

import java.util.List;
import java.util.Set;

/** 当前请求的授权快照。组织角色不合并到全局 roles 中。 */
public record OrganizationContext(List<Affiliation> organizations, Long primaryOrganizationId,
                                  Long currentOrganizationId, List<String> currentRoles,
                                  Set<String> permissions, Scope dataScope) {
    public enum Scope { GLOBAL, CURRENT_ORGANIZATION, ORGANIZATION_AND_DESCENDANTS, SELF }

    public record Affiliation(Long organizationId, String orgCode, String orgName, String orgType,
                              Long collegeId, String collegeName, boolean academic, boolean selectable,
                              List<String> roles) {}

    public record ScopeOrganization(Long id, Long parentId, String orgCode, String orgName, String orgType) {}
}
