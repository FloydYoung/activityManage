package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.vo.OrganizationContext.ScopeOrganization;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface OrganizationPermissionMapper {
    record Entry(Long organizationId, String orgCode, String orgName, String orgType,
                 Long collegeId, String collegeName, Integer isPrimary, Integer academic, String roleCode) {}

    List<Entry> active(Long userId);

    List<ScopeOrganization> scope(@Param("root") Long root, @Param("global") boolean global,
                                  @Param("descendants") boolean descendants);
}
