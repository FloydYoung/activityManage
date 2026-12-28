package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.security.DynamicAccess;
import com.xingong.activitymanage.common.util.ExcelExportUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/** 自定义角色使用显式列投影，禁止返回原始快照、附件地址或财务字段。 */
@Service
@Transactional(readOnly=true)
public class ScopedActivityQueries {
    private final NamedParameterJdbcTemplate db;
    public ScopedActivityQueries(NamedParameterJdbcTemplate db){this.db=db;}

    static final String FROM="""
         FROM activity a LEFT JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST'
         LEFT JOIN organization o ON o.id=h.organization_id JOIN activity_type t ON t.id=a.type_id WHERE
        """;
    static final String FIELDS="""
        SELECT a.id,a.activity_name activityName,a.type_id typeId,t.type_name typeName,a.status,a.location,
          a.start_time startTime,a.end_time endTime,a.signup_start_time signupStartTime,a.signup_end_time signupEndTime,
          a.max_participants maxParticipants,a.attendance_mode attendanceMode,h.organization_id hostOrganizationId,
          o.org_name hostOrganizationName
        """;
    static String scope(String code,Map<String,Object> args){
        return DynamicAccess.current().predicate(code,"h.organization_id","a.creator_id",args);
    }
    public void require(String code,long id){
        var args=new HashMap<String,Object>();
        args.put("id",id);
        if(db.queryForObject("SELECT COUNT(*)"+FROM+scope(code,args)+" AND a.id=:id",args,Long.class)==0)
            throw DynamicAccess.denied();
    }
    public Map<String,Object> detail(long id){
        var args=new HashMap<String,Object>();
        args.put("id",id);
        var rows=db.queryForList(FIELDS+",a.description"+FROM+scope("activity:view",args)+" AND a.id=:id",args);
        if(rows.isEmpty())throw DynamicAccess.denied();
        var row=rows.get(0);
        var user=com.xingong.activitymanage.common.security.SecurityUtils.getLoginUser();
        boolean editable=false;
        if(DynamicAccess.current().has("activity:update") && user.getCurrentOrganizationId()!=null){
            args.put("owner",user.getUserId());args.put("org",user.getCurrentOrganizationId());
            editable=db.queryForObject("SELECT COUNT(*)"+FROM+scope("activity:update",args)+"""
                 AND a.id=:id AND a.status=0 AND a.creator_id=:owner AND h.organization_id=:org AND o.status=1
                 AND NOT EXISTS(SELECT 1 FROM activity_application p WHERE p.activity_id=a.id)
                 AND EXISTS(SELECT 1 FROM global_builtin_assignment ur JOIN builtin_global_role r ON r.id=ur.role_id
                   JOIN org_builtin_assignment g ON g.user_id=ur.user_id AND g.role_id=(SELECT id FROM builtin_org_role WHERE role_code='ACTIVITY_OWNER')
                   JOIN sys_user_organization m ON m.organization_id=g.organization_id AND m.user_id=g.user_id
                   WHERE ur.user_id=:owner AND r.role_code='ACTIVITY_OWNER' AND g.organization_id=:org
                    AND m.status=1 AND g.status=1 AND (g.expires_at IS NULL OR g.expires_at>NOW()))
                """,args,Long.class)>0;
        }
        row.put("editable",editable);
        if(editable)row.put("interestTagIds",db.queryForList("SELECT tag_id FROM activity_interest_tag WHERE activity_id=:id",args,Long.class));
        return row;
    }
    private String filter(ActivityQuery q,String code,Map<String,Object> args){
        args.put("kw",q.getKeyword());args.put("host",q.getHostOrganizationId());
        args.put("type",q.getTypeId());args.put("status",q.getStatus());
        args.put("start",q.getStartTime());args.put("end",q.getEndTime());
        args.put("undertaking",q.getUndertakingOrganizationId());args.put("name",q.getOrganizationName());
        args.put("owner",q.getCreatorId());
        return FROM+scope(code,args)+"""
             AND (:kw IS NULL OR INSTR(a.activity_name,:kw)>0)
             AND (:host IS NULL OR h.organization_id=:host)
             AND (:type IS NULL OR a.type_id=:type) AND (:status IS NULL OR a.status=:status)
             AND (:start IS NULL OR a.start_time>=:start) AND (:end IS NULL OR a.start_time<=:end)
             AND (:name IS NULL OR INSTR(o.org_name,:name)>0) AND (:owner IS NULL OR a.creator_id=:owner)
             AND (:undertaking IS NULL OR EXISTS(SELECT 1 FROM activity_organization u WHERE u.activity_id=a.id
                AND u.organization_role='UNDERTAKING' AND u.organization_id=:undertaking))
            """;
    }
    public PageResult<?> page(ActivityQuery q){
        var args=new HashMap<String,Object>();
        var sql=filter(q,"activity:view",args);
        args.put("limit",Math.min(100,q.getPageSize()));args.put("offset",q.getOffset());
        return new PageResult<>(db.queryForObject("SELECT COUNT(*)"+sql,args,Long.class),
            db.queryForList(FIELDS+sql+" ORDER BY a.id DESC LIMIT :limit OFFSET :offset",args));
    }
    public ResponseEntity<byte[]> export(ActivityQuery q){
        var args=new HashMap<String,Object>();
        var sql=filter(q,"activity:export",args);
        var rows=db.query(FIELDS+sql+" ORDER BY a.id DESC",args,(r,i)->new Object[]{
            r.getLong("id"),r.getString("activityName"),r.getString("hostOrganizationName"),
            r.getString("startTime"),r.getString("endTime")});
        return ExcelExportUtils.xlsx("活动列表",new String[]{"编号","活动","主办组织","开始","结束"},rows,"活动列表","activities.xlsx");
    }
}
