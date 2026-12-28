package com.xingong.activitymanage.system.alert;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class AlertService {
    private final NamedParameterJdbcTemplate db;
    private final OrganizationPermissionService permissions;
    public AlertService(NamedParameterJdbcTemplate db,OrganizationPermissionService permissions){
        this.db=db;this.permissions=permissions;
    }
    public record Filters(String businessType,String severity,String status,Long organizationId,String keyword,Integer pageNum,Integer pageSize){}
    public record Handling(long revision,String status,String remark){}
    public record Config(Integer approvalHours,int leadHours,int budgetPercent,int archiveHours){}
    static void require(boolean ok,String msg){if(!ok)throw new BusinessException(msg);}
    static void admin(){
        if(!SecurityUtils.hasRole("ADMIN")||SecurityUtils.hasRole("STUDENT"))throw new BusinessException(403,"仅全局管理员可配置和扫描");
    }
    public Map<String,Object> config(){
        admin();
        var result=db.queryForMap("SELECT approval_hours approvalHours,lead_hours leadHours,budget_percent budgetPercent,archive_hours archiveHours FROM business_exception_config WHERE id=1",Map.of());
        result.put("rules",AlertRules.all().stream().map(r->Map.of("code",r.code(),"title",r.title())).toList());
        return result;
    }
    @Transactional
    public void configure(Config c){
        admin();
        require((c.approvalHours()==null||valid(c.approvalHours()))&&valid(c.leadHours())&&valid(c.archiveHours())
            &&c.budgetPercent()>0&&c.budgetPercent()<=100,"时限为1至87600小时，比例为1至100");
        db.getJdbcTemplate().update("UPDATE business_exception_config SET approval_hours=?,lead_hours=?,budget_percent=?,archive_hours=? WHERE id=1",
                c.approvalHours(),c.leadHours(),c.budgetPercent(),c.archiveHours());
    }
    private boolean valid(int hours){return hours>=1&&hours<=87600;}
    private static final String FROM="""
        FROM business_exception b
        LEFT JOIN activity a ON a.id=b.activity_id
        LEFT JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST'
        LEFT JOIN organization o ON o.id=b.organization_id
        LEFT JOIN sys_user u ON u.id=b.responsible_user_id
        LEFT JOIN activity_fund_application f ON f.activity_id=b.activity_id
        LEFT JOIN activity_application p ON b.business_type='ACTIVITY_APPLICATION' AND p.id=b.business_id
        WHERE
        """;
    private static final String FINANCE="b.business_type IN ('FUND_APPLICATION','FUND_ADJUSTMENT','PURCHASE','REIMBURSEMENT','FUND_SETTLEMENT','BUDGET')";
    private static final String FIELDS="""
        SELECT b.*,o.org_name,u.real_name responsible,f.id fund_id
        """;
    private record Scope(String where,Map<String,Object> args){}
    private Scope scope(){
        Long uid=SecurityUtils.getUserId();
        if(uid==null||SecurityUtils.hasRole("STUDENT"))throw new BusinessException(403,"无异常管理权限");
        var args=new HashMap<String,Object>();
        args.put("uid",uid);
        if(SecurityUtils.hasRole("ADMIN"))throw new BusinessException(403,"请切换至业务工作空间");
        var ctx=permissions.current();
        Long org=ctx.currentOrganizationId();
        args.put("org",org);
        var rules=new ArrayList<String>();
        if(org!=null&&ctx.currentRoles().contains("ADMIN")){
            var ids=permissions.dataRange().organizationIds();
            if(!ids.isEmpty()){
                args.put("ids",ids);
                rules.add("NOT "+FINANCE+" AND (b.node_org=:org OR COALESCE(p.host_organization_id,h.organization_id) IN (:ids))");
            }
        }
        if(SecurityUtils.hasRole("ACTIVITY_OWNER")){
            args.put("ownerHere",org!=null&&ctx.currentRoles().contains("ACTIVITY_OWNER"));
            args.put("legacy",!ctx.currentRoles().contains("ADMIN"));
            rules.add("""
                a.creator_id=:uid AND b.business_type IN ('ACTIVITY_SUMMARY','ACTIVITY_RECTIFICATION','VENUE','BUDGET','FUND_SETTLEMENT') AND ((:ownerHere AND EXISTS(SELECT 1 FROM activity_organization l
                 WHERE l.activity_id=a.id AND l.organization_id=:org)) OR
                (:legacy AND NOT EXISTS(SELECT 1 FROM activity_organization l WHERE l.activity_id=a.id) AND NOT
                """+FINANCE+"))");
            rules.add("p.creator_id=:uid AND (p.host_organization_id=:org AND :ownerHere)");
        }
        if(org!=null&&ctx.currentRoles().contains("FINANCE_MANAGER")){
            rules.add("b.business_type IN ('BUDGET','FUND_SETTLEMENT')"+"""
                 AND EXISTS(SELECT 1 FROM organization z LEFT JOIN organization parent ON parent.id=z.parent_id
                   WHERE z.id=f.organizer_org_id AND z.status=1 AND :org IN (z.id,z.parent_id,parent.parent_id))
                """);
        }
        if(org!=null&&ctx.currentRoles().contains("FINANCE_APPROVER")){
            rules.add("b.business_type IN ('FUND_APPLICATION','FUND_ADJUSTMENT','PURCHASE','REIMBURSEMENT')"
                    + " AND b.node_org=:org AND b.responsible_user_id<>:uid"
                    + " AND (b.business_type IN ('PURCHASE','REIMBURSEMENT') OR f.creator_id<>:uid)");
        }
        if(rules.isEmpty())throw new BusinessException(403,"当前组织无异常管理权限");
        return new Scope(FROM+" ("+String.join(" OR ",rules)+") ",args);
    }

    private static boolean filled(String s){return s!=null&&!s.isBlank();}
    public Map<String,Object> list(Filters filter){
        var scope=scope();
        var args=scope.args();
        String sql=scope.where();
        var result=new LinkedHashMap<String,Object>();
        boolean summary=filter==null;
        if(summary)sql+=" AND b.status IN ('PENDING','PROCESSING')";
        else{
            result.put("organizations",db.queryForList("SELECT DISTINCT o.id,o.org_name "+sql+" AND o.id IS NOT NULL ORDER BY o.org_name",args));
            if(filled(filter.businessType())){sql+=" AND b.business_type=:type";args.put("type",filter.businessType());}
            if(filled(filter.status())){sql+=" AND b.status=:status";args.put("status",filter.status());}
            if(filled(filter.severity())){sql+=" AND b.severity=:severity";args.put("severity",filter.severity());}
            if(filter.organizationId()!=null){sql+=" AND b.organization_id=:filterOrg";args.put("filterOrg",filter.organizationId());}
            if(filled(filter.keyword())){sql+=" AND LOCATE(:kw,CONCAT_WS(' ',b.subject,b.exception_title,u.real_name,o.org_name,b.id))>0";args.put("kw",filter.keyword().strip());}
        }
        var counts=db.queryForMap("""
            SELECT COUNT(*) total,COUNT(IF(b.status='PENDING',1,NULL)) pending,
              COUNT(IF(b.status='PROCESSING',1,NULL)) processing,
              COUNT(IF(b.status IN ('PENDING','PROCESSING') AND b.severity='URGENT',1,NULL)) urgent
            """+sql,args);
        result.putAll(counts);
        int size=summary?5:filter.pageSize()==null?20:Math.min(100,Math.max(1,filter.pageSize()));
        int page=summary||filter.pageNum()==null?1:Math.max(1,filter.pageNum());
        args.put("limit",size);args.put("offset",(long)(page-1)*size);
        result.put("rows",db.queryForList(FIELDS+sql+" ORDER BY b.first_detected_time DESC,b.id DESC LIMIT :limit OFFSET :offset",args));
        return result;
    }
    private Map<String,Object> find(long id,boolean lock){
        var scope=scope();
        scope.args.put("id",id);
        var rows=db.queryForList(FIELDS+scope.where+" AND b.id=:id"+(lock?" FOR UPDATE OF b":""),scope.args);
        if(rows.size()!=1)throw new BusinessException(403,"记录不存在或当前组织无权访问");
        return rows.get(0);
    }
    public Map<String,Object> detail(long id){
        var row=find(id,false);
        row.put("history",db.queryForList("""
            SELECT h.action,h.remark,h.created,u.real_name actor FROM business_exception_history h
            LEFT JOIN sys_user u ON u.id=h.actor_id WHERE h.exception_id=:id ORDER BY h.id DESC
            """,Map.of("id",id)));
        return row;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void handle(long id,Handling data){
        var row=find(id,true);
        require(data.status()!=null && Set.of("PROCESSING","RESOLVED","IGNORED").contains(data.status())
                && Set.of("PENDING","PROCESSING").contains(row.get("status")),"当前状态不可处理");
        require(filled(data.remark())&&data.remark().length()<=500,"请填写不超过500字的处理说明");
        require(db.getJdbcTemplate().update("UPDATE business_exception SET status=?,revision=revision+1 WHERE id=? AND revision=? AND present=1",
                data.status(),id,data.revision())==1,"异常已变化，请刷新");
        db.getJdbcTemplate().update("INSERT INTO business_exception_history(exception_id,actor_id,action,remark) VALUES(?,?,?,?)",
                id,SecurityUtils.getUserId(),data.status(),data.remark().strip());
    }
}
