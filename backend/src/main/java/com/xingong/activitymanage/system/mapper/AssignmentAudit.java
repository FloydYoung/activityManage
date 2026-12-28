package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.common.exception.BusinessException;
import org.apache.ibatis.annotations.Insert;
import java.time.LocalDateTime;

// Shared append-only mapper contract. All callers run inside the grant transaction.
// Capture the assignment before removal, never look it up later by user and role.
public interface AssignmentAudit {
    record Event(Long assignment, Long user, Long org, Long actor, String action,
                 Long before, Integer oldStatus, Long after, Integer newStatus,
                 LocalDateTime oldExpiry, LocalDateTime newExpiry,
                 String beforeJson, String afterJson, String remark) {}

    default void append(Event e) {
        if (!java.util.Objects.equals(SecurityUtils.getUserId(),e.actor()) || insertEvent(e)!=1)
            throw new BusinessException("授权历史保存失败，变更已取消");
    }

    @Insert("""
        INSERT INTO role_assignment_history
          (kind,assignment_id,user_id,directory_id,organization_id,operator_id,operation,
           old_role,old_status,new_role,new_status,old_expires_at,new_expires_at,
           role_name,role_code,before_data,after_data,remark,snapshot)
        SELECT a.kind,a.id,a.user_id,d.id,a.organization_id,#{actor},#{action},
           #{before},#{oldStatus},#{after},#{newStatus},#{oldExpiry},#{newExpiry},
           d.name,d.code,#{beforeJson},#{afterJson},#{remark},
           JSON_OBJECT('name',d.name,'oldName',prior.name,'oldCode',prior.code,
              'username',u.username,'realName',u.real_name,'orgName',o.org_name,
              'actor',COALESCE(NULLIF(op.real_name,''),op.username),'operatorAccount',op.username,
              'remark',COALESCE(#{remark},''))
        FROM role_assignment a
        JOIN role_directory d ON d.scope=IF(a.organization_id IS NULL,'GLOBAL','ORGANIZATION')
           AND (CASE WHEN #{assignment} IS NULL THEN d.base_id=COALESCE(#{after},#{before}) ELSE d.id=a.directory_id END)
        LEFT JOIN role_directory prior ON prior.scope=d.scope AND prior.base_id=#{before}
        JOIN sys_user u ON u.id=a.user_id
        JOIN sys_user op ON op.id=#{actor}
        LEFT JOIN organization o ON o.id=a.organization_id
        WHERE (#{assignment} IS NOT NULL AND a.id=#{assignment} AND a.kind IN ('CUSTOM_GLOBAL','CUSTOM_ORG'))
           OR (#{assignment} IS NULL AND a.user_id=#{user} AND a.organization_id <=> #{org}
               AND a.kind=IF(#{org} IS NULL,'GLOBAL','ORG')
               AND a.directory_id=IF(#{before} IS NULL,d.id,prior.id))
        """)
    int insertEvent(Event event);
}
