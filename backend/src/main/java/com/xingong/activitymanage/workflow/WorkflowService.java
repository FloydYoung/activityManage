package com.xingong.activitymanage.workflow;

import com.xingong.activitymanage.common.exception.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.math.BigDecimal;
import java.util.Map;

/** 与调用者共享事务和行锁，不持有业务服务引用。资格、金额与生效逻辑由业务入口决定。 */
public final class WorkflowService {
    private final JdbcTemplate db;
    public WorkflowService(JdbcTemplate db) { this.db=db; }

    private void write(String sql,Object... args) {
        if(!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("审批写入必须在业务事务中执行");
        if(db.update(sql,args)!=1) throw new BusinessException("审批节点或版本已变化，请刷新");
    }

    public long fund(long fund,Object version,String kind,long user,long host,long rule,String snapshot,
                     Object before,Object change,Object target,String form,Object source,Object file) {
        write("""
            INSERT INTO workflow_fund_detail(fund_id,version,kind,before_amount,change_amount,target_amount,
              decision_amount,form_snapshot,source_revision,file_id) VALUES(?,?,?,?,?,?,?,?,?,?)
            """,fund,version,kind,before,change,target,target,form,source,file);
        write("""
            INSERT INTO workflow_instance(fund_id,version,kind,submitter_id,host_id,rule_id,rule_snapshot,current_step,stage)
            VALUES(?,?,?,?,?,?,?,1,'PENDING')
            """,fund,version,kind,user,host,rule,snapshot);
        return submitted(user,((Number)version).longValue()>1 && kind.equals("INITIAL"));
    }

    public long expense(long doc,long user,long host,long rule,String snapshot) {
        write("""
            INSERT INTO workflow_instance(doc,kind,submitter_id,host_id,rule_id,rule_snapshot,current_step,stage)
            SELECT id,kind,creator,?,?,?,1,'PENDING' FROM activity_expense
            WHERE id=? AND creator=? AND kind IN ('PURCHASE','CLAIM') AND stage='PENDING'
            """,host,rule,snapshot,doc,user);
        return submitted(user,db.queryForObject("SELECT previous_id IS NOT NULL FROM activity_expense WHERE id=?",Boolean.class,doc));
    }

    private long submitted(long user,boolean retry) {
        long id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        write("INSERT INTO workflow_record(instance_id,approver_id,action) VALUES(?,?,?)",id,user,retry?"RESUBMIT":"SUBMIT");
        return id;
    }

    public void step(long flow,int seq,String title,long org,Object name) {
        write("""
            INSERT INTO workflow_node(instance_id,kind,node_sequence,node_name,organization_id,organization_name,assignment_mode,node_status)
            SELECT id,kind,?,?,?,?,'FINANCE_APPROVER',IF(?=1,'PENDING','WAITING')
            FROM workflow_instance WHERE id=? AND domain='FINANCE' AND stage='PENDING'
            """,seq,title,org,name,seq,flow);
    }

    /** 返回下一审批组织，终审返回 null。先写本节点，再激活下一节点。 */
    public Long decide(long flow,long node,long org,long actor,String action,String opinion,BigDecimal amount) {
        String status=switch(action) {
            case "APPROVE" -> "APPROVED";
            case "RETURN" -> "RETURNED";
            case "REJECT" -> "REJECTED";
            default -> throw new BusinessException("审批操作无效");
        };
        Map<String,Object> row=db.queryForMap("""
            SELECT current_step,revision,fund_id,version FROM workflow_instance
            WHERE id=? AND domain='FINANCE' AND stage='PENDING' AND submitter_id<>? FOR UPDATE
            """,flow,actor);
        int seq=((Number)row.get("current_step")).intValue();
        write("""
            UPDATE workflow_node SET node_status=?,process_time=NOW()
            WHERE id=? AND instance_id=? AND node_sequence=? AND organization_id=? AND node_status='PENDING'
            """,status,node,flow,seq,org);
        write("""
            INSERT INTO workflow_record(instance_id,node_id,approver_id,action,opinion,amount)
            VALUES(?,?,?,?,?,?)
            """,flow,node,actor,action,opinion,amount);
        boolean approve=action.equals("APPROVE");
        if(row.get("fund_id")!=null && approve)
            db.update("UPDATE workflow_fund_detail SET decision_amount=? WHERE fund_id=? AND version=?",amount,row.get("fund_id"),row.get("version"));
        if(approve) {
            var next=db.queryForList("SELECT organization_id FROM workflow_node WHERE instance_id=? AND node_sequence=? FOR UPDATE",Long.class,flow,seq+1);
            if(!next.isEmpty()) {
                write("UPDATE workflow_node SET node_status='PENDING' WHERE instance_id=? AND node_sequence=? AND node_status='WAITING'",flow,seq+1);
                write("UPDATE workflow_instance SET current_step=current_step+1,revision=revision+1 WHERE id=? AND revision=? AND stage='PENDING'",flow,row.get("revision"));
                return next.get(0);
            }
        } else db.update("UPDATE workflow_node SET node_status='CANCELLED' WHERE instance_id=? AND node_status='WAITING'",flow);
        write("UPDATE workflow_instance SET stage=?,finish_time=NOW(),revision=revision+1 WHERE id=? AND revision=? AND stage='PENDING'",status,flow,row.get("revision"));
        return null;
    }
}
