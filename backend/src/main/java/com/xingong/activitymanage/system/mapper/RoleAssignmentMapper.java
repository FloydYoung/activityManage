package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.dto.RoleAssignmentQuery;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

@Mapper
public interface RoleAssignmentMapper extends AssignmentAudit {
    long count(@Param("q") RoleAssignmentQuery filter, @Param("actor") long actor, @Param("kind") String kind);
    List<Map<String,Object>> rows(@Param("q") RoleAssignmentQuery filter, @Param("actor") long actor, @Param("kind") String kind,
                                  @Param("limit") int limit, @Param("offset") long offset);
    Map<String,Object> impact(long directoryId);
    List<Map<String,Object>> effectiveCustom(@Param("userId") long userId, @Param("organizationId") Long organizationId);
}
