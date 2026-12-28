package com.xingong.activitymanage.system.alert;

import java.util.*;

final class AlertRules {
    record Rule(String code,String business,String title,String description,String sql){}
    static final String HOST=" LEFT JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST' ";
    static final String ACTIVE=" AND a.status NOT IN (5,6) AND NOT EXISTS(SELECT 1 FROM activity_archive ar WHERE ar.activity_id=a.id) ";
    static final String EXEC="activity a "+HOST+"""
        LEFT JOIN activity_execution_record e ON e.activity_id=a.id AND e.revision=(
          SELECT MAX(x.revision) FROM activity_execution_record x WHERE x.activity_id=a.id)
        """;
    static final String FIN="""
        activity_fund_application f JOIN activity a ON a.id=f.activity_id
        """;
    static final String OPEN=ACTIVE+" AND NOT EXISTS(SELECT 1 FROM activity_expense c WHERE c.closed_fund=f.id) ";
    static final String REVIEW=":approval IS NOT NULL AND due_at < :now";
    static final String BUDGET="""
        LEFT JOIN (SELECT fund_id,SUM(IF(stage='PENDING',requested,approved)) committed
          FROM activity_expense WHERE kind='PURCHASE' AND stage IN ('PENDING','APPROVED','IN_PROGRESS')
          GROUP BY fund_id) p ON p.fund_id=f.id
        """;
    static final String USED="(f.used_amount+COALESCE(p.committed,0))";

    // 每个规则只返回每个业务的一条当前记录，marker 用于区分重新提交和新节点。
    private static Rule rule(String code,String business,String title,String description,
            String bid,String aid,String org,String owner,String node,String global,String marker,String subject,
            String due,String level,String source,String condition,String match){
        String sql="SELECT * FROM (SELECT "+bid+" bid,"+aid+" aid,"+org+" host_id,"+owner+" owner_id,"+
                node+" reviewer,"+global+" global_ok,CAST("+marker+" AS CHAR) marker,"+subject+" subject,"+
                due+" due_at,"+level+" severity FROM "+source+" WHERE "+bid+">:cursor AND ("+condition+
                ")) candidates WHERE "+match+" ORDER BY bid LIMIT 200";
        return new Rule(code,business,title,description,sql);
    }
    private static String deadline(String start){return "TIMESTAMPADD(HOUR,:approval,"+start+")";}
    private static Rule activity(String code,String business,String title,String description,String marker,
            String due,String level,String source,String condition,String match){
        return rule(code,business,title,description,"a.id","a.id","h.organization_id","a.creator_id","NULL","1",
                marker,"a.activity_name",due,level,source,condition,match);
    }
    static List<Rule> all(){
        List<Rule> list=new ArrayList<>();
        list.add(rule("PROJECT_TIMEOUT","ACTIVITY_APPLICATION","立项审批提醒","当前立项节点已超过配置的处理时长。",
                "p.id","p.activity_id","p.host_organization_id","p.creator_id","n.organization_id","i.allow_global","n.id","p.title",
                deadline("COALESCE(prev.process_time,i.submit_time)"),"'IMPORTANT'", """
                activity_application p JOIN activity_approval_instance i ON i.application_id=p.id AND i.application_version=p.revision
                JOIN activity_approval_node n ON n.instance_id=i.id AND n.node_sequence=i.current_step
                LEFT JOIN activity_approval_node prev ON prev.instance_id=i.id AND prev.node_sequence=i.current_step-1
                ""","p.application_status='PENDING_APPROVAL' AND i.approval_status='PENDING_APPROVAL' AND n.node_status='PENDING' AND p.activity_id IS NULL",REVIEW));
        list.add(activity("AUDIT_TIMEOUT","ACTIVITY_AUDIT","活动审核提醒","待审活动自最后更新起已超过提醒阈值。",
                "a.update_time",deadline("a.update_time"),"'IMPORTANT'","activity a"+HOST,"a.status=1",REVIEW));
        for(boolean initial:List.of(true,false)){
            list.add(rule(initial?"FUND_TIMEOUT":"ADJUSTMENT_TIMEOUT",initial?"FUND_APPLICATION":"FUND_ADJUSTMENT",
                initial?"经费审批提醒":"预算调整审批提醒","当前财务节点尚未处理，请核对经费台账。",
                "f.id","a.id","f.organizer_org_id","i.submitter_id","n.organization_id","0","n.id","a.activity_name",
                deadline("COALESCE(prev.handled_at,i.submit_time)"),"'IMPORTANT'",FIN+"""
                JOIN activity_fund_approval_instance i ON i.fund_id=f.id AND i.version=f.version
                JOIN activity_fund_approval_node n ON n.instance_id=i.id AND n.seq=i.current_step
                LEFT JOIN activity_fund_approval_node prev ON prev.instance_id=i.id AND prev.seq=i.current_step-1
                ""","i.stage='PENDING' AND n.stage='PENDING' AND "+
                (initial?"i.kind='INITIAL' AND f.application_status='PENDING'":"i.kind<>'INITIAL' AND f.application_status='ADJUSTING'")+OPEN,REVIEW));
        }
        for(boolean buy:List.of(true,false)){
            list.add(rule(buy?"PURCHASE_TIMEOUT":"CLAIM_TIMEOUT",buy?"PURCHASE":"REIMBURSEMENT",
                buy?"采购审批提醒":"报销审批提醒","当前单据审批节点尚未处理。","d.id","a.id","f.organizer_org_id","d.creator",
                "s.org_id","0","s.id","a.activity_name",deadline("COALESCE((SELECT MAX(z.handled) FROM activity_expense_step z WHERE z.doc=d.id AND z.id<s.id),d.created)"),
                "'IMPORTANT'",FIN+"""
                JOIN activity_expense d ON d.fund_id=f.id JOIN activity_expense_step s ON s.doc=d.id
                ""","f.application_status='APPROVED' AND d.stage='PENDING' AND s.stage='PENDING' AND s.id=(SELECT MIN(y.id) FROM activity_expense_step y WHERE y.doc=d.id AND y.stage='PENDING') AND d.kind='"+(buy?"PURCHASE":"CLAIM")+"'"+OPEN,REVIEW));
        }
        list.add(rule("ACCEPTANCE_TIMEOUT","ACTIVITY_ACCEPTANCE","验收处理提醒","当前验收或复核节点超过配置时长。",
                "a.id","a.id","h.organization_id","a.creator_id","e.reviewer_org","IF(e.reviewer_org IS NULL,1,0)","e.id",
                "a.activity_name",deadline("e.created"),"'IMPORTANT'",EXEC,"a.status=4 AND e.stage='PENDING'"+ACTIVE,REVIEW));
        list.add(activity("VENUE_MISSING","VENUE","活动临近，场地未确认","已有预约记录或立项场地需求，但没有有效的确认预约。",
                "a.start_time","a.start_time","'URGENT'","activity a"+HOST,"""
                a.status=2 AND a.start_time>:now AND a.start_time<=TIMESTAMPADD(HOUR,:lead,:now)
                AND (EXISTS(SELECT 1 FROM venue_booking b WHERE b.activity_id=a.id)
                  OR EXISTS(SELECT 1 FROM activity_application p JOIN activity_application_history v
                    ON v.application_id=p.id AND v.revision=p.revision WHERE p.activity_id=a.id
                    AND JSON_LENGTH(v.snapshot,'$.form.venues')>0))
                AND NOT EXISTS(SELECT 1 FROM venue_booking b WHERE b.activity_id=a.id AND b.booking_status='CONFIRMED')
                ""","1=1"));
        for(boolean cancelled:List.of(false,true)){
            list.add(rule(cancelled?"VENUE_CANCELLED":"VENUE_TIME","VENUE",cancelled?"取消后仍占用场地":"场地预约时段不覆盖活动",
                cancelled?"活动已取消，仍存在已确认预约。":"预约开始晚于活动开始或结束早于活动结束，请核对。",
                "b.id","a.id","b.organizer_org_id","a.creator_id","NULL","1","b.revision","a.activity_name","NULL","'URGENT'",
                "venue_booking b JOIN activity a ON a.id=b.activity_id","b.booking_status='CONFIRMED' AND "+
                (cancelled?"a.status=5":"a.status IN(0,1,2,3) AND (b.start_time>a.start_time OR b.end_time<a.end_time)"),"1=1"));
        }
        for(boolean shortfall:List.of(true,false)){
            list.add(rule(shortfall?"BUDGET_SHORT":"BUDGET_RATIO","BUDGET",shortfall?"采购预算不足":"预算占用达到预警线",
                "按实际采购支出与待审批、已批准未完成采购的占用合计。拨付和核销不重复计入。",
                "f.id","a.id","f.organizer_org_id","a.creator_id","NULL","1","f.id","a.activity_name","NULL",
                shortfall?"'URGENT'":"'IMPORTANT'",FIN+BUDGET,
                "f.application_status IN ('APPROVED','ADJUSTING')"+OPEN+" AND "+
                (shortfall?USED+">f.approved_amount":"f.approved_amount>0 AND "+USED+"<=f.approved_amount AND "+USED+"*100>=f.approved_amount*:percent"),"1=1"));
        }
        list.add(rule("UNSETTLED","FUND_SETTLEMENT","活动结束仍有未核销款项","已批准报销金额大于累计核销金额。",
                "d.id","a.id","f.organizer_org_id","a.creator_id","NULL","1","d.id","a.activity_name","NULL","'IMPORTANT'",
                FIN+" JOIN activity_expense d ON d.fund_id=f.id ","a.status=4 AND d.kind='CLAIM' AND d.stage='APPROVED' AND d.actual<d.approved"+OPEN,"1=1"));
        list.add(activity("SUMMARY_MISSING","ACTIVITY_SUMMARY","结束后未提交总结","活动已结束，请负责人完善执行情况并提交总结。",
                "a.id","NULL","'NORMAL'",EXEC,"a.status=4 AND (e.id IS NULL OR e.stage='OPEN')"+ACTIVE,"1=1"));
        list.add(rule("RECTIFICATION","ACTIVITY_RECTIFICATION","材料补充期限提醒","请按验收意见补充总结或证明材料并重新提交。",
                "a.id","a.id","h.organization_id","a.creator_id","e.reviewer_org","1","e.deadline","a.activity_name",
                "e.deadline","IF(e.deadline<:now,'URGENT','IMPORTANT')",EXEC,
                "a.status=4 AND e.stage='RECTIFY' AND e.deadline<=TIMESTAMPADD(HOUR,:lead,:now)"+ACTIVE,"1=1"));
        list.add(activity("ARCHIVE_DELAY","ACTIVITY_ARCHIVE","满足条件后长期未归档","验收已通过且当前满足财务归档条件。",
                "e.id","TIMESTAMPADD(HOUR,:archive,GREATEST(e.created,COALESCE(c.created,f.update_time,e.created)))","'IMPORTANT'",
                EXEC+"""
                LEFT JOIN activity_acceptance_rule cfg ON cfg.type_id=a.type_id
                LEFT JOIN activity_fund_application f ON f.activity_id=a.id
                LEFT JOIN activity_expense c ON c.closed_fund=f.id
                ""","""
                a.status=4 AND e.stage='PASSED' AND (f.id IS NULL OR (f.application_status NOT IN ('PENDING','ADJUSTING')
                AND NOT EXISTS(SELECT 1 FROM activity_expense d WHERE d.fund_id=f.id AND d.stage IN ('PENDING','APPROVED','IN_PROGRESS'))
                AND ((f.application_status<>'APPROVED' AND COALESCE(f.approved_amount,0)=0) OR c.id IS NOT NULL)))
                """+ACTIVE,"due_at<:now"));
        return list;
    }
}
