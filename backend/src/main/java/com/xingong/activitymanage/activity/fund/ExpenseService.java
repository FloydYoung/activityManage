package com.xingong.activitymanage.activity.fund;

import com.xingong.activitymanage.activity.application.*;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.math.BigDecimal;
import java.util.*;
import static com.xingong.activitymanage.activity.fund.FundModels.*;
import static com.xingong.activitymanage.activity.fund.FundService.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class ExpenseService {
    private final FundService funds;
    private final JdbcTemplate db;
    private final ApplicationFiles files;
    private final ActivityMapper activities;
    private final ObjectMapper json;
    public ExpenseService(FundService funds,JdbcTemplate db,ApplicationFiles files,ActivityMapper activities,ObjectMapper json){
        this.funds=funds;this.db=db;this.files=files;this.activities=activities;this.json=json;
    }
    static String field(JsonNode n,String key){
        String s=n.path(key).asText("").strip();
        check(!s.isBlank() && s.length()<=500,"请填写有效的必填信息："+key);
        return s;
    }
    static BigDecimal decimal(JsonNode n,String key,boolean positive){
        String s=field(n,key);
        check(s.matches("[0-9]{1,16}([.][0-9]{1,2})?"),"金额或数量格式错误");
        return money(new BigDecimal(s),positive);
    }
    static LocalDate date(JsonNode n){
        try{
            var d=LocalDate.parse(field(n,"date"));
            check(!d.isAfter(LocalDate.now()),"日期不能晚于今天");return d;
        }catch(java.time.format.DateTimeParseException e){throw new BusinessException("日期无效");}
    }
    private JsonNode parse(Object v){
        try{return json.readTree(v.toString());}catch(Exception ex){throw new IllegalStateException(ex);}
    }
    private Map<String,Object> access(long fund){
        var rows=funds.ledger(fund);
        check(rows.size()==1,"无权访问经费");
        check(rows.get(0).get("activity_id")!=null,"请等待立项审批完成并生成活动");
        return rows.get(0);
    }
    private boolean owner(Map<String,Object> f){
        return funds.responsible(activities.selectById(id(f,"activity_id")));
    }
    private boolean manager(Map<String,Object> f){return Boolean.TRUE.equals(f.get("can_manage"));}
    private BigDecimal sum(String sql,Object...args){
        var value=db.queryForObject(sql,BigDecimal.class,args);return value==null?BigDecimal.ZERO:value;
    }
    private static final String DOCS="SELECT e.*,u.real_name applicant FROM activity_expense e JOIN sys_user u ON e.creator=u.id WHERE e.fund_id=?";
    Map<String,String> totals(long fund,Map<String,Object> f){
        var r=new LinkedHashMap<String,String>();
        for(String key:List.of("original_amount","requested_amount","approved_amount","paid_amount","used_amount","awaiting_amount","available"))
            r.put(key,f.get(key).toString());
        var row=funds.one("""
            SELECT SUM(IF(kind='PURCHASE' AND stage='COMPLETED',requested,0)) estimate,
            SUM(IF(kind='PURCHASE',actual,0)) purchased,
            SUM(IF(kind='INVOICE' AND stage<>'VOIDED',requested,0)) invoices,
            SUM(IF(kind='CLAIM' AND stage NOT IN ('RETURNED','REJECTED'),requested,0)) claims,
            SUM(IF(kind='CLAIM' AND stage='PENDING',requested,0)) pending,
            SUM(IF(kind='CLAIM' AND stage IN ('APPROVED','SETTLED'),approved,0)) confirmed,
            SUM(IF(kind='CLAIM',actual,0)) settled,
            SUM(IF(kind='CLAIM' AND stage='APPROVED',approved-actual,0)) unpaid
            FROM activity_expense WHERE fund_id=?
            """,fund);
        row.forEach((k,v)->r.put(k,v==null?"0.00":v.toString()));
        BigDecimal balance=amount(f,"paid_amount").subtract(new BigDecimal(r.get("settled").toString()));
        r.put("advanceBalance",balance.max(BigDecimal.ZERO).toPlainString());
        r.put("outsideAdvance",balance.negate().max(BigDecimal.ZERO).toPlainString());
        r.put("unused",amount(f,"paid_amount").subtract(amount(f,"used_amount")).max(BigDecimal.ZERO).toPlainString());
        return r;
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Map<String,Object> read(long fund){
        var f=access(fund);
        var result=new LinkedHashMap<String,Object>();
        result.put("closed",funds.closed(fund));
        result.put("claimBlock","APPROVED".equals(f.get("application_status")) ?
                claimBlock(id(f,"activity_id")) : "请先完成经费审批或预算调整");
        result.put("archived",id(funds.one("SELECT status FROM activity WHERE id=?",id(f,"activity_id")),"status")==6);
        result.put("owner",owner(f));result.put("manager",manager(f));
        result.put("summary",totals(fund,f));
        result.put("suppliers",owner(f)||manager(f)?db.queryForList("SELECT * FROM activity_supplier WHERE org_id=?",f.get("organizer_org_id")):List.of());
        result.putAll(documents(fund,owner(f)||manager(f)));
        return result;
    }

    // 调用方须先通过同一台账的访问校验。按台账一次读取审批和发票占用。
    // Approval of one document grants access only to that document and its supporting evidence.
    private static final String REVIEWABLE="""
        AND EXISTS (SELECT 1 FROM activity_expense_step s
          JOIN activity_expense source_doc ON source_doc.id=s.doc AND source_doc.fund_id=e.fund_id
          LEFT JOIN activity_invoice_link l ON l.claim_id=s.doc
          WHERE s.org_id=? AND s.stage NOT IN ('WAITING','CANCELLED')
          AND (e.id=s.doc OR e.id=l.invoice_id OR e.id=l.purchase_id))
        """;
    Map<String,Object> documents(long fund){
        var f=access(fund);
        return documents(fund,owner(f)||manager(f));
    }
    private Map<String,Object> documents(long fund,boolean full){
        var result=new LinkedHashMap<String,Object>();
        var docs=db.queryForList(DOCS+" "+(full?"":REVIEWABLE)+" ORDER BY e.id DESC",
                full?new Object[]{fund}:new Object[]{fund,funds.org()});
        var byDoc=db.queryForList("""
            SELECT s.*,o.org_name,u.real_name reviewer FROM activity_expense_step s
            JOIN activity_expense e ON e.id=s.doc JOIN organization o ON o.id=s.org_id
            LEFT JOIN sys_user u ON u.id=s.actor WHERE e.fund_id=? ORDER BY s.id
            """,fund).stream().collect(java.util.stream.Collectors.groupingBy(s->id(s,"doc")));
        var reserved=new HashMap<Long,BigDecimal>();
        db.queryForList("""
            SELECT l.invoice_id,SUM(l.reserved) used_amount FROM activity_invoice_link l
            JOIN activity_expense e ON e.id=l.invoice_id WHERE e.fund_id=? GROUP BY l.invoice_id
            """,fund).forEach(l->reserved.put(id(l,"invoice_id"),amount(l,"used_amount")));
        boolean reviewer=funds.has(APPROVER);
        for(var d:docs){
            var steps=byDoc.getOrDefault(id(d,"id"),List.of());
            d.put("review",reviewer && funds.uid()!=id(d,"creator") && steps.stream().anyMatch(s->"PENDING".equals(s.get("stage")) && funds.org()==id(s,"org_id")));
            d.put("steps",stringify(steps));
            if("INVOICE".equals(d.get("kind"))) d.put("remaining",amount(d,"requested").subtract(reserved.getOrDefault(id(d,"id"),BigDecimal.ZERO)));
        }
        result.put("docs",stringify(docs));
        result.put("links",stringify(db.queryForList("SELECT l.* FROM activity_invoice_link l JOIN activity_expense e ON e.id=l.claim_id WHERE e.fund_id=? "
                +(full?"":REVIEWABLE),full?new Object[]{fund}:new Object[]{fund,funds.org()})));
        result.put("payments",!full?List.of():stringify(db.queryForList("SELECT p.*,u.real_name operator_name FROM activity_expense_payment p JOIN activity_expense e ON e.id=p.doc JOIN sys_user u ON u.id=p.actor WHERE e.fund_id=?",fund)));
        return result;
    }
    public com.xingong.activitymanage.system.file.FileAccessService.AuthorizedFile download(long fund,long file){
        var f=access(fund);
        boolean full=owner(f)||manager(f);
        funds.one("SELECT e.id FROM activity_expense e WHERE e.fund_id=? AND e.file_id=? "+(full?"":REVIEWABLE),
                full?new Object[]{fund,file}:new Object[]{fund,file,funds.org()});
        return files.load(file);
    }
    private void route(long fund,long doc,long host,long activity,BigDecimal value){
        var a=funds.one("SELECT a.type_id,o.org_type FROM activity a JOIN organization o ON o.id=? AND o.status=1 WHERE a.id=?",host,activity);
        var rule=funds.choose(a.get("org_type").toString(),id(a,"type_id"),value);
        boolean first=true;
        for(var step:rule.rule().steps()){
            Long cursor=step.organizationId()==null?host:step.organizationId();
            for(int i=0;i<3 && cursor!=null;i++){
                var org=funds.one("SELECT parent_id,org_type FROM organization WHERE id=? AND status=1",cursor);
                if(step.type().equals(org.get("org_type")))break;
                cursor=step.organizationId()==null?(Long)org.get("parent_id"):null;
            }
            check(cursor!=null,"审批路线无匹配组织");
            var users=funds.recipients(cursor,funds.uid(),funds.uid());
            funds.update("INSERT INTO activity_expense_step(doc,org_id,title,stage) VALUES(?,?,?,?)",doc,cursor,step.name(),first?"PENDING":"WAITING");
            if(first)funds.notice(fund,users,"EXPENSE_PENDING","采购或报销待审批 #"+doc);
            first=false;
        }
        check(!first,"未配置审批步骤");
    }
    private long insert(long fund,String kind,String stage,Object form,BigDecimal value,Long file,String key,Long previous){
        try{
            funds.update("INSERT INTO activity_expense(fund_id,kind,creator,stage,form,requested,file_id,invoice_key,previous_id) VALUES(?,?,?,?,?,?,?,?,?)",
                    fund,kind,funds.uid(),stage,funds.encode(form),value,file,key,previous);
        }catch(org.springframework.dao.DuplicateKeyException e){throw new BusinessException("发票或提交版本已存在");}
        return funds.lastId();
    }
    static BigDecimal items(JsonNode lines){
        check(lines.isArray() && !lines.isEmpty() && lines.size()<=100,"请填写1至100条明细");
        BigDecimal total=BigDecimal.ZERO;
        for(var n:lines){
            for(String k:List.of("name","spec","unit","purpose"))field(n,k);
            var value=new ApplicationForm.Budget(field(n,"name"),decimal(n,"quantity",true),field(n,"unit"),decimal(n,"price",false),null,null).getAmount();
            ((ObjectNode)n).put("amount",value.toPlainString());
            total=total.add(value);
        }
        return money(total,true);
    }
    // 活动行锁与总结提交、验收共用。只认最新记录，退回后的旧版本不作数。
    public static final String ACCEPTED_SQL = """
        EXISTS (SELECT 1 FROM activity_execution_record r WHERE r.activity_id=a.id
            AND r.stage='PASSED' AND r.action IN ('PASS','ESCALATE')
            AND r.revision=(SELECT MAX(v.revision) FROM activity_execution_record v WHERE v.activity_id=a.id)
            AND EXISTS(SELECT 1 FROM activity_execution_record s WHERE s.activity_id=a.id
                AND s.action IN ('SUMMARY','RESUBMIT') AND s.revision<r.revision))
        """;

    static String block(long status,boolean archived,boolean submitted,boolean accepted){
        if(archived || status==6)return "活动已归档，不能提交报销";
        if(status==5)return "活动已取消";
        if(status!=4)return "活动尚未结束，不能提交报销";
        if(!submitted)return "请先提交活动总结和成果材料";
        return accepted ? "" : "最新总结尚未通过活动成果验收";
    }

    private String claimBlock(long activity){
        var row=funds.one("""
            SELECT a.status,
                EXISTS(SELECT 1 FROM activity_archive h WHERE h.activity_id=a.id) archived,
                EXISTS(SELECT 1 FROM activity_execution_record s WHERE s.activity_id=a.id
                    AND s.action IN ('SUMMARY','RESUBMIT')) submitted,
            """+ACCEPTED_SQL+" accepted FROM activity a WHERE a.id=?",activity);
        return block(id(row,"status"),id(row,"archived")==1,id(row,"submitted")==1,id(row,"accepted")==1);
    }

    public void act(long fund,ObjectNode input,MultipartFile file){
        String op=field(input,"op");
        var user=SecurityUtils.getLoginUser();
        boolean finance=user!=null && "FINANCE".equals(user.activeWorkspace);
        boolean applicant=user!=null && "OWNER".equals(user.activeWorkspace) && SecurityUtils.hasRole("ACTIVITY_OWNER");
        boolean allowed=switch(op){
            case "APPROVE","RETURN","REJECT" -> finance && funds.has(APPROVER);
            case "PAY","CLOSE" -> finance && funds.has(MANAGER);
            case "SUPPLIER" -> applicant || finance && funds.has(MANAGER);
            case "PURCHASE","INVOICE","CLAIM","VOID","START","COMPLETE" -> applicant;
            default -> false;
        };
        if(!allowed)throw new BusinessException(403,"当前工作空间无此单据操作权限");
        var locked=funds.lock(fund,input.path("version").asInt(-1));
        check("APPROVED".equals(locked.get("application_status")),"请先完成经费审批或预算调整");
        var f=access(fund);
        long host=id(f,"organizer_org_id"),activity=id(f,"activity_id");
        var status=funds.one("SELECT status FROM activity WHERE id=?",activity);
        long state=id(status,"status");
        check(state!=5,"活动已取消");
        var form=input.withObject("/form");
        long doc=input.path("doc").asLong();
        if(op.equals("CLOSE")){
            check(manager(f) && (state==4 || state==6),"仅财务管理人员可在活动结束后结算");
            if(state==4)check(claimBlock(activity).isEmpty(),"请先完成活动成果验收，再办理结算");
            check(db.queryForList("SELECT id FROM activity_expense WHERE fund_id=? AND stage IN ('PENDING','APPROVED','IN_PROGRESS')",fund).isEmpty(),"请先完成在途采购、审批及核销");
            insert(fund,"CLOSE","CLOSED",totals(fund,f),amount(f,"used_amount"),null,null,null);
            funds.notice(fund,List.of(id(f,"creator_id")),"EXPENSE_CLOSED","财务已结算");return;
        }
        if(op.equals("SUPPLIER")){
            check(owner(f)||manager(f),"无供应商管理权限");
            for(String k:List.of("name","contact","phone","tax","address","type"))field(form,k);
            if(doc==0)funds.update("INSERT INTO activity_supplier(org_id,profile,enabled) VALUES(?,?,1)",host,funds.encode(form));
            else funds.update("UPDATE activity_supplier SET profile=?,enabled=? WHERE id=? AND org_id=?",funds.encode(form),input.path("enabled").asBoolean(true),doc,host);
            return;
        }
        if(Set.of("PURCHASE","INVOICE","CLAIM").contains(op)){
            check(owner(f),"仅活动负责人可以提交");
            if(op.equals("CLAIM")){
                String reason=claimBlock(activity);
                check(reason.isEmpty(),reason);
            }
            if(op.equals("INVOICE")){
                check(file!=null,"请上传发票");
                for(String k:List.of("seller","sellerTax","buyer","buyerTax"))field(form,k);
                String type=field(form,"type"),code=form.path("code").asText("").strip(),number=field(form,"number");
                check(Set.of("普通","专用","数电").contains(type) && number.matches("[0-9]{8,20}") &&
                        (type.equals("数电")?code.isEmpty() && number.length()==20:code.matches("[0-9]{10,12}") && number.length()==8),"仅支持蓝字发票，请核对代码与号码");
                date(form);
                var value=decimal(form,"amount",true);
                check(decimal(form,"tax",false).compareTo(value)<=0,"税额超过票面金额");
                insert(fund,op,"AVAILABLE",form,value,files.save("其他",file),code+"-"+number,null);return;
            }
            Long previous=doc==0?null:doc;
            if(previous!=null)funds.one("SELECT id FROM activity_expense WHERE id=? AND fund_id=? AND kind=? AND stage IN ('RETURNED','REJECTED')",doc,fund,op);
            field(form,"title");field(form,"reason");
            BigDecimal value;
            var lines=form.path("items");
            if(op.equals("PURCHASE")){
                var supplier=funds.one("SELECT profile FROM activity_supplier WHERE org_id=? AND enabled=1 AND id=? FOR UPDATE",host,form.path("supplierId").asLong());
                form.set("supplier",parse(supplier.get("profile")));
                value=items(lines);
                check(value.compareTo(amount(f,"available"))<=0,"可用预算不足，请先调整预算");
                reserve(fund,value);
            }else{
                check(file!=null && lines.isArray() && lines.size()>0 && lines.size()<=100,"请上传支付凭证并填写报销明细");
                value=BigDecimal.ZERO;
                for(var line:lines)value=value.add(decimal(line,"amount",true));
                money(value,true);
            }
            long created=insert(fund,op,"PENDING",form,value,file==null?null:files.save("其他",file),null,previous);
            if(op.equals("CLAIM"))for(var line:lines)link(fund,created,line);
            route(fund,created,host,activity,value);
            funds.notice(fund,List.of(funds.uid()),"EXPENSE_SUBMITTED","已提交单据 #"+created);return;
        }
        var d=funds.one("SELECT * FROM activity_expense WHERE id=? AND fund_id=? AND revision=? FOR UPDATE",doc,fund,input.path("revision").asInt(-1));
        var stage=d.get("stage");
        boolean purchase="PURCHASE".equals(d.get("kind"));
        var approved=amount(d,"approved");
        switch(op){
            case "VOID" -> {
                check(owner(f) && "AVAILABLE".equals(stage) && sum("SELECT SUM(reserved) FROM activity_invoice_link WHERE invoice_id=?",doc).signum()==0,"仅可作废未占用发票");
                funds.update("UPDATE activity_expense SET stage='VOIDED',invoice_key=NULL WHERE id=?",doc);
            }
            case "START" -> {
                check(owner(f)&&purchase&&"APPROVED".equals(stage),"请先完成采购审批");
                funds.update("UPDATE activity_expense SET stage='IN_PROGRESS' WHERE id=?",doc);
            }
            case "COMPLETE" -> {
                check(owner(f)&&purchase&&"IN_PROGRESS".equals(stage),"采购未执行");
                var lines=parse(d.get("form")).path("items");
                int index=0;
                for(var line:lines)((ObjectNode)line).put("price",field(form.path("items").path(index++),"price"));
                var actual=items(lines);
                check(actual.compareTo(approved)<=0,"实际采购超出审批额度");
                funds.update("UPDATE activity_expense SET stage='COMPLETED',execution=?,actual=? WHERE id=?",funds.encode(lines),actual,doc);
                funds.update("UPDATE activity_fund_application SET awaiting_amount=awaiting_amount-?,used_amount=used_amount+? WHERE id=?",approved,actual,fund);
            }
            case "APPROVE","RETURN","REJECT" -> {
                check("PENDING".equals(stage) && funds.has(APPROVER) && funds.uid()!=id(d,"creator"),"无权审批或不能自审");
                var step=funds.one("SELECT id FROM activity_expense_step WHERE doc=? AND org_id=? AND stage='PENDING' FOR UPDATE",doc,funds.org());
                boolean pass=op.equals("APPROVE");
                var value=pass?decimal(form,"amount",true):BigDecimal.ZERO;
                check(value.compareTo(amount(d,"requested"))<=0,"核定超过申请金额");
                String opinion=field(form,"opinion");
                String decision=pass?"APPROVED":op.equals("RETURN")?"RETURNED":"REJECTED";
                funds.update("UPDATE activity_expense_step SET stage=?,actor=?,opinion=?,amount=?,handled=NOW() WHERE id=? AND stage='PENDING'",decision,funds.uid(),opinion,value,step.get("id"));
                var next=db.queryForList("SELECT * FROM activity_expense_step WHERE doc=? AND stage='WAITING' ORDER BY id LIMIT 1",doc);
                if(pass && !next.isEmpty()){
                    var n=next.get(0);
                    var users=funds.recipients(id(n,"org_id"),id(d,"creator"),id(d,"creator"));
                    funds.update("UPDATE activity_expense_step SET stage='PENDING' WHERE id=?",n.get("id"));
                    funds.notice(fund,users,"EXPENSE_PENDING","待审批单据 #"+doc);
                }else{
                    db.update("UPDATE activity_expense_step SET stage='CANCELLED' WHERE doc=? AND stage='WAITING'",doc);
                    funds.update("UPDATE activity_expense SET stage=?,approved=? WHERE id=? AND stage='PENDING'",decision,value,doc);
                    if(purchase)reserve(fund,value.subtract(amount(d,"requested")));
                    else distribute(doc,value,false);
                    funds.notice(fund,List.of(id(d,"creator")),"EXPENSE_RESULT","单据 #"+doc+(pass?" 已通过":op.equals("RETURN")?" 已退回":" 已驳回"));
                }
            }
            case "PAY" -> {
                check(manager(f)&&!purchase&&"APPROVED".equals(stage),"无权核销");
                var value=decimal(form,"amount",true);
                var total=amount(d,"actual").add(value);
                check(total.compareTo(approved)<=0,"累计核销超额");
                try{
                    funds.update("INSERT INTO activity_expense_payment(doc,actor,voucher,amount,paid_date,method) VALUES(?,?,?,?,?,?)",doc,funds.uid(),field(form,"voucher"),value,date(form),field(form,"method"));
                }catch(org.springframework.dao.DuplicateKeyException e){throw new BusinessException("凭证重复");}
                distribute(doc,total,true);
                funds.update("UPDATE activity_expense SET actual=?,stage=? WHERE id=?",total,total.compareTo(approved)==0?"SETTLED":"APPROVED",doc);
                funds.notice(fund,List.of(id(d,"creator")),"EXPENSE_PAID","核销登记 "+value+" 元");
            }
            default -> throw new BusinessException("无效操作");
        }
        funds.update("UPDATE activity_expense SET revision=revision+1 WHERE id=? AND revision=?",doc,d.get("revision"));
    }
    private void reserve(long fund,BigDecimal delta){
        funds.update("UPDATE activity_fund_application SET awaiting_amount=awaiting_amount+? WHERE id=? AND approved_amount>=used_amount+awaiting_amount+?",delta,fund,delta);
    }
    private void link(long fund,long claim,JsonNode n){
        long invoice=n.path("invoice").asLong(),purchase=n.path("purchase").asLong();
        int line=n.path("line").asInt();
        var value=decimal(n,"amount",true);
        field(n,"purpose");
        var inv=funds.one("SELECT requested FROM activity_expense WHERE id=? AND fund_id=? AND kind='INVOICE' AND stage IN ('AVAILABLE','PARTIALLY_REIMBURSED') FOR UPDATE",invoice,fund);
        var p=funds.one("SELECT execution FROM activity_expense WHERE id=? AND fund_id=? AND kind='PURCHASE' AND stage='COMPLETED' FOR UPDATE",purchase,fund);
        check(value.add(sum("SELECT SUM(reserved) FROM activity_invoice_link WHERE invoice_id=?",invoice)).compareTo(amount(inv,"requested"))<=0,"发票剩余额度不足");
        check(value.add(sum("SELECT SUM(reserved) FROM activity_invoice_link WHERE purchase_id=? AND line_no=?",purchase,line))
                .compareTo(decimal(parse(p.get("execution")).path(line-1),"amount",true))<=0,"超过采购明细金额");
        funds.update("INSERT INTO activity_invoice_link(claim_id,invoice_id,purchase_id,line_no,requested,reserved) VALUES(?,?,?,?,?,?)",claim,invoice,purchase,line,value,value);
    }
    // 按申请明细顺序分配最终核准额和累计核销额，退回时释放全部占用。
    private void distribute(long doc,BigDecimal total,boolean pay){
        for(var l:db.queryForList("SELECT * FROM activity_invoice_link WHERE claim_id=? ORDER BY id FOR UPDATE",doc)){
            var part=total.min(amount(l,pay?"reserved":"requested"));
            total=total.subtract(part);
            funds.update("UPDATE activity_invoice_link SET "+(pay?"settled":"reserved")+"=? WHERE id=?",part,l.get("id"));
            if(pay){
                var invoice=l.get("invoice_id");
                var used=sum("SELECT SUM(settled) FROM activity_invoice_link WHERE invoice_id=?",invoice);
                if(used.signum()>0)funds.update("UPDATE activity_expense SET stage=IF(requested=?,'FULLY_REIMBURSED','PARTIALLY_REIMBURSED') WHERE id=?",used,invoice);
            }
        }
        check(total.signum()==0,"核销分配超额");
    }
}
