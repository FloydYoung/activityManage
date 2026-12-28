package com.xingong.activitymanage.system.alert;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.notice.service.NoticeService;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;
import java.time.LocalDateTime;

@Service
public class AlertScanner {
    private final NamedParameterJdbcTemplate db;
    private final NoticeService notices;
    public AlertScanner(NamedParameterJdbcTemplate db,NoticeService notices){this.db=db;this.notices=notices;}

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public int scan(String code){
        var selected=AlertRules.all().stream().filter(r->code==null||code.isBlank()||code.equals(r.code())).toList();
        if(selected.isEmpty())throw new BusinessException("未知异常类型");
        var configs=db.queryForList("SELECT * FROM business_exception_config WHERE id=1 FOR UPDATE SKIP LOCKED",Map.of());
        if(configs.isEmpty())throw new BusinessException("当前已有扫描任务或配置正在更新");
        var cfg=configs.get(0);
        var args=new HashMap<String,Object>();
        args.put("approval",cfg.get("approval_hours"));
        args.put("lead",cfg.get("lead_hours"));
        args.put("archive",cfg.get("archive_hours"));
        args.put("percent",cfg.get("budget_percent"));
        args.put("now",LocalDateTime.now().withNano(0));
        args.put("token",UUID.randomUUID().toString());
        int count=0;
        for(var r:selected){
            args.put("code",r.code());args.put("business",r.business());args.put("title",r.title());args.put("message",r.description());
            args.put("cursor",0L);
            while(true){
                var batch=db.queryForList(r.sql(),args);
                if(batch.isEmpty())break;
                List<Map<String,Object>> values=new ArrayList<>();
                for(var row:batch){
                    var item=new HashMap<>(args);
                    item.putAll(row);
                    values.add(item);
                }
                db.batchUpdate(UPSERT,values.toArray(Map[]::new));
                count+=batch.size();
                args.put("cursor",batch.get(batch.size()-1).get("bid"));
                if(batch.size()<200)break;
            }
            db.update("""
                INSERT INTO business_exception_history(exception_id,action,remark)
                SELECT id,'RECOVERED','扫描确认原条件已消失' FROM business_exception
                WHERE exception_code=:code AND present=1 AND scan_token<>:token
                """,args);
            db.update("""
                UPDATE business_exception SET status='RESOLVED',present=0,revision=revision+1,notify_due=0
                WHERE exception_code=:code AND present=1 AND scan_token<>:token
                """,args);
        }
        db.update("""
            INSERT INTO business_exception_history(exception_id,action,remark)
            SELECT id,IF(notify_due=2,'ESCALATED','DETECTED'),CONCAT(exception_title,' · ',severity)
            FROM business_exception WHERE scan_token=:token AND notify_due>0
            """,args);
        notifyBatch(args);
        db.update("UPDATE business_exception SET notify_due=0 WHERE scan_token=:token AND notify_due>0",args);
        return count;
    }

    // 同一事件人工解决或忽略后不重发，消失再出现或换审批节点才重新打开。
    private static final String UPSERT="""
        INSERT INTO business_exception(exception_code,business_type,business_id,activity_id,organization_id,
            responsible_user_id,node_org,allow_global,severity,exception_title,subject,exception_description,deadline,
            first_detected_time,last_detected_time,marker,scan_token)
        VALUES(:code,:business,:bid,:aid,:host_id,:owner_id,:reviewer,:global_ok,:severity,:title,:subject,:message,
            :due_at,:now,:now,:marker,:token)
        ON DUPLICATE KEY UPDATE
          notify_due=CASE WHEN present=0 OR marker<>VALUES(marker) THEN 1
             WHEN severity<>'URGENT' AND VALUES(severity)='URGENT' AND status IN ('PENDING','PROCESSING') THEN 2 ELSE 0 END,
          revision=revision+IF(notify_due>0 OR NOT(responsible_user_id<=>VALUES(responsible_user_id))
                    OR NOT(organization_id<=>VALUES(organization_id)),1,0),
          status=IF(notify_due=1,'PENDING',status),first_detected_time=IF(notify_due=1,VALUES(first_detected_time),first_detected_time),
          present=1,marker=VALUES(marker),scan_token=VALUES(scan_token),last_detected_time=VALUES(last_detected_time),
          organization_id=VALUES(organization_id),responsible_user_id=VALUES(responsible_user_id),
          node_org=VALUES(node_org),allow_global=VALUES(allow_global),deadline=VALUES(deadline),
          severity=VALUES(severity),subject=VALUES(subject)
        """;

    private static final String RECIPIENTS="""
        WITH targets AS (
          SELECT b.*,o.parent_id parent,p.parent_id root FROM business_exception b
          LEFT JOIN organization o ON o.id=b.organization_id LEFT JOIN organization p ON p.id=o.parent_id
          WHERE b.notify_due>0 AND b.scan_token=:token AND b.id>:cursor ORDER BY b.id LIMIT 200
        ), grants_active AS (
          SELECT g.user_id,g.organization_id,r.role_code FROM org_builtin_assignment g
          JOIN sys_user_organization m ON m.user_id=g.user_id AND m.organization_id=g.organization_id AND m.status=1
          JOIN organization o ON o.id=g.organization_id AND o.status=1
          JOIN builtin_org_role r ON r.id=g.role_id WHERE g.status=1 AND (g.expires_at IS NULL OR g.expires_at>NOW())
        ), recipients AS (
          SELECT t.id,g.user_id FROM targets t JOIN grants_active g ON g.organization_id=t.node_org
          WHERE ((t.exception_code IN ('PROJECT_TIMEOUT','ACCEPTANCE_TIMEOUT') AND g.role_code='ADMIN')
            OR (t.exception_code IN ('FUND_TIMEOUT','ADJUSTMENT_TIMEOUT','PURCHASE_TIMEOUT','CLAIM_TIMEOUT')
              AND g.role_code='FINANCE_APPROVER'))
          AND g.user_id<>t.responsible_user_id
          AND NOT EXISTS(SELECT 1 FROM activity_fund_application f WHERE t.business_type IN ('FUND_APPLICATION','FUND_ADJUSTMENT')
                AND f.id=t.business_id AND f.creator_id=g.user_id)
          UNION
          SELECT t.id,g.user_id FROM targets t JOIN grants_active g ON g.organization_id IN(t.organization_id,t.parent,t.root)
          WHERE (g.role_code='FINANCE_MANAGER' AND t.business_type IN ('BUDGET','FUND_SETTLEMENT'))
             OR (g.role_code='ADMIN' AND (t.business_type IN ('VENUE','ACTIVITY_RECTIFICATION','ACTIVITY_AUDIT')
               OR (t.business_type='ACTIVITY_ARCHIVE' AND g.organization_id=t.root)
               OR (t.business_type='ACTIVITY_ARCHIVE' AND EXISTS(SELECT 1 FROM activity a
                  JOIN activity_acceptance_rule c ON c.type_id=a.type_id WHERE a.id=t.activity_id AND c.org_archive=1))))
          UNION
          SELECT t.id,ur.user_id FROM targets t JOIN global_builtin_assignment ur JOIN builtin_global_role r ON r.id=ur.role_id
          WHERE r.role_code='ADMIN' AND t.allow_global=1 AND t.business_type='ACTIVITY_APPLICATION'
            AND ur.user_id<>t.responsible_user_id
          UNION
          SELECT t.id,ur.user_id FROM targets t JOIN global_builtin_assignment ur ON ur.user_id=t.responsible_user_id
          JOIN builtin_global_role r ON r.id=ur.role_id AND r.role_code='ACTIVITY_OWNER'
          WHERE t.business_type IN ('ACTIVITY_SUMMARY','ACTIVITY_RECTIFICATION','VENUE','BUDGET','FUND_SETTLEMENT')
          AND ((t.business_type NOT IN ('BUDGET','FUND_SETTLEMENT') AND NOT EXISTS(
             SELECT 1 FROM activity_organization l WHERE l.activity_id=t.activity_id))
            OR EXISTS(SELECT 1 FROM activity_organization l JOIN grants_active g ON g.organization_id=l.organization_id
              WHERE l.activity_id=t.activity_id AND g.user_id=ur.user_id AND g.role_code='ACTIVITY_OWNER'))
        )
        SELECT t.id,t.exception_title,t.subject,t.severity,t.business_type,u.id recipient
        FROM targets t LEFT JOIN recipients x ON x.id=t.id LEFT JOIN sys_user u ON u.id=x.user_id AND u.status=1
          AND NOT EXISTS(SELECT 1 FROM global_builtin_assignment ur JOIN builtin_global_role r ON r.id=ur.role_id WHERE ur.user_id=u.id AND r.role_code='STUDENT')
          AND NOT (t.business_type='ACTIVITY_ACCEPTANCE' AND (
              EXISTS(SELECT 1 FROM activity_application p WHERE p.activity_id=t.activity_id AND p.creator_id=u.id)
              OR EXISTS(SELECT 1 FROM activity_execution_record e WHERE e.activity_id=t.activity_id AND e.actor=u.id AND e.action IN ('SUMMARY','RESUBMIT'))))
          AND NOT (t.exception_code='RECTIFICATION' AND EXISTS(SELECT 1 FROM activity_execution_record e
            WHERE e.activity_id=t.activity_id AND e.deadline=t.deadline AND e.reminded=1))
        ORDER BY t.id
        """;
    private void notifyBatch(Map<String,Object> args){
        args.put("cursor",0L);
        while(true){
            var rows=db.queryForList(RECIPIENTS,args);
            if(rows.isEmpty())return;
            Map<Long,Set<Long>> users=new LinkedHashMap<>();
            Map<Long,String> titles=new HashMap<>();
            for(var r:rows){
                long id=((Number)r.get("id")).longValue();
                args.put("cursor",id);
                if(r.get("recipient")==null)continue;
                users.computeIfAbsent(id,k->new LinkedHashSet<>()).add(((Number)r.get("recipient")).longValue());
                titles.put(id,("URGENT".equals(r.get("severity"))?"紧急 · ":"")+r.get("exception_title"));
            }
            users.forEach((id,ids)->notices.sendAfterCommit(List.copyOf(ids),"BUSINESS_EXCEPTION",titles.get(id),
                    "业务异常 #"+id+"，请在对应工作组织查看并处理。","BUSINESS_EXCEPTION",id));
        }
    }
}
