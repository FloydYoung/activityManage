package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.common.security.*;
import com.xingong.activitymanage.system.mapper.OrganizationPermissionMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class DynamicPermissionService {
    public static final Set<String> MAPPED=Set.of(
        "home:notice",
        "venue:create",
        "venue:update",
        "venue:disable",
        "venue:block",
        "student:view",
        "student:profile",
        "alert:view",
        "execution:upload",
        "execution:manage",
        "participation:view",
        "attendance:sessions",
        "execution:download",
        "alert:history",
        "statistics:export",
        "student:export",
        "amendment:receipts",
        "venue:usage",
        "application:plan",
        "activity:view","feedback:analyze","registration:export","attendance:export",
        "activity:update",
        "activity:export",
        "application:view",
        "application:history",
        "amendment:view",
        "registration:view",
        "attendance:view",
        "attendance:history",
        "execution:view",
        "lifecycle:view",
        "feedback:view",
        "planner:view",
        "home:view",
        "statistics:view",
        "statistics:organization",
        "quality:view",
        "venue:view",
        "venue:calendar",
        "venue:booking");
    private static final Set<String> PENDING=Set.of("home:todo","alert:handle","activity:prepare","activity:conditions","registration:cancel","venue:adjust");
    private static final Set<String> CONDITIONAL=Set.of("venue:create","venue:update","venue:disable","venue:block","venue:usage",
        "activity:update","activity:export","registration:export","attendance:export","feedback:analyze",
        "execution:manage","execution:upload","execution:download","student:view","student:profile","student:export",
        "statistics:export","home:notice");
    public static void describe(Map<String,Object> entry){
        String code=entry.get("code").toString();
        String state="MODULE".equals(entry.get("kind"))?"模块目录":CONDITIONAL.contains(code)?"条件动态权限":
                MAPPED.contains(code)?"普通动态权限":PENDING.contains(code)?"暂未接入":"内置保护权限";
        entry.put("category",state);
        entry.put("integrated",MAPPED.contains(code));
        String rule=switch(code){
            case "venue:create","venue:update","venue:disable","venue:block","venue:usage" -> "仅唯一有效学校组织的非本人范围授权；场地维护不含预约调整，有效预约受保护";
            case "student:view","student:profile","student:export" -> "按当前组织学籍范围过滤，仅显示学号末四位；活动记录同时限制主办组织，导出仅班级汇总";
            case "execution:manage","execution:upload" -> "仅当前主办组织的实际授权负责人；须满足活动及总结版本状态";
            case "execution:download" -> "仅活动成果文件，不含财务凭证和总结附件";
            case "execution:view" -> "执行记录、总结和成果目录只读，不含验收办理权";
            case "participation:view" -> "仅报名、签到、签退及有效参与汇总，不包含名单";
            case "activity:update" -> "限当前主办组织授权负责人本人可编辑的活动草稿";
            case "home:notice" -> "只看本人收到的公告，不含财务或审批消息";
            case "home:todo" -> "待办依赖原业务办理资格，尚未建立自定义角色待办来源";
            case "alert:handle" -> "尚未接入异常处理资格与原业务操作的联合校验";
            case "activity:prepare","activity:conditions" -> "查询与修改共用节点，尚未拆分操作边界";
            case "registration:cancel" -> "暂无单场活动的代取消授权校验";
            case "venue:adjust" -> "调整涉及活动及立项双方，暂未接入联合校验";
            case "alert:view","alert:history" -> "仅授权活动的非财务异常，不含办理和敏感备注";
            case "feedback:analyze" -> "仅分析授权范围内有有效评价的活动";
            default -> code.startsWith("attendance:")&&!MAPPED.contains(code)?"仅原有活动办理身份，专项授权没有考勤写入类型":
                code.startsWith("finance:")?"保留原申请人或独立财务审批、管理资格":String.valueOf(entry.get("requirement"));
        };
        entry.put("requirement",rule);
    }
    private final NamedParameterJdbcTemplate db;
    private final OrganizationPermissionMapper organizations;
    public DynamicPermissionService(NamedParameterJdbcTemplate db, OrganizationPermissionMapper organizations){
        this.db=db; this.organizations=organizations;
    }
    private static final String SQL="""
        SELECT g.directory_id,d.name,g.organization_id,COALESCE(g.data_scope,'SELF') scope_name,x.code,x.kind,d.description,UNIX_TIMESTAMP(g.starts_at)*1000,UNIX_TIMESTAMP(g.ends_at)*1000
        FROM custom_role_status g JOIN role_directory d ON d.id=g.directory_id
        LEFT JOIN (
            SELECT a.directory_id,p.code,p.kind,d.scope
            FROM directory_permission a JOIN function_permission p ON p.code=a.permission_code
            JOIN role_directory d ON d.id=a.directory_id
            JOIN function_permission parent ON parent.code=p.parent_code AND parent.enabled=1
            LEFT JOIN directory_permission dep ON dep.directory_id=a.directory_id AND dep.permission_code=parent.code
            LEFT JOIN function_permission root ON root.code=parent.parent_code
            WHERE p.enabled=1 AND p.configurable=1 AND p.code IN (:codes)
              AND p.scope IN (d.scope,'BOTH')
              AND ((p.kind='PAGE' AND parent.kind='MODULE') OR
                   (p.kind='ACTION' AND parent.kind='PAGE' AND parent.configurable=1
                    AND parent.scope IN (d.scope,'BOTH') AND parent.code IN (:codes)
                    AND dep.directory_id IS NOT NULL AND root.enabled=1 AND root.kind='MODULE'))
        ) x ON x.directory_id=d.id
          AND (x.code NOT IN ('venue:create','venue:update','venue:disable','venue:block','venue:usage')
               OR (g.data_scope IN ('CURRENT_ORGANIZATION','ORGANIZATION_AND_DESCENDANTS')
                AND g.organization_id=(SELECT MAX(id) FROM organization WHERE status=1 AND org_type='SCHOOL' HAVING COUNT(*)=1)))
          AND (x.code NOT LIKE 'student:%' OR g.data_scope IN ('CURRENT_ORGANIZATION','ORGANIZATION_AND_DESCENDANTS'))

        WHERE g.user_id=:uid AND g.grant_status IN ('ACTIVE','EXPIRING')
          AND ((d.scope='GLOBAL' AND g.organization_id IS NULL AND d.max_data_scope='SELF')
            OR (d.scope='ORGANIZATION' AND g.organization_id IS NOT NULL))
        """;
    public DynamicAccess load(LoginUser user){
        if(user.miniSession||user.getRoles().contains("STUDENT"))return DynamicAccess.EMPTY;
        var rows=db.query(SQL,Map.of("uid",user.getUserId(),"codes",MAPPED),
            (r,i)->new DynamicAccess.Grant(r.getLong(1),r.getString(2),r.getObject(3,Long.class),
                    r.getString(4),r.getString(5),r.getString(6),r.getString(7),r.getObject(8,Long.class),r.getObject(9,Long.class)));
        return new DynamicAccess(rows,Set.of());
    }
    public DynamicAccess select(DynamicAccess access,Long id){
        if(id==null||access.grants().stream().noneMatch(g->id.equals(g.organizationId())&&
            "ORGANIZATION_AND_DESCENDANTS".equals(g.range())))return access;
        return new DynamicAccess(access.grants(),organizations.scope(id,false,true).stream()
                .map(o->o.id()).collect(Collectors.toUnmodifiableSet()));
    }
}
