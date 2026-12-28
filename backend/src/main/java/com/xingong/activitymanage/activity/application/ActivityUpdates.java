package com.xingong.activitymanage.activity.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.notice.entity.Notice;
import com.xingong.activitymanage.notice.mapper.NoticeMapper;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.*;
import org.springframework.transaction.support.*;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.util.stream.Collectors;
import static com.xingong.activitymanage.activity.application.AmendmentController.Form;

@RestController
@RequestMapping("/api/activity-updates")
public class ActivityUpdates {
    private final JdbcTemplate db;
    private final NoticeMapper notices;
    private final ActivityMapper activities;
    private final ActivityOrganizationService owners;
    private final OrganizationPermissionService permissions;
    private final ObjectMapper json;
    private final TransactionTemplate delivery;
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(ActivityUpdates.class);

    public ActivityUpdates(JdbcTemplate db,NoticeMapper notices,ActivityMapper activities,ActivityOrganizationService owners,
            OrganizationPermissionService permissions,ObjectMapper json,PlatformTransactionManager manager){
        this.db=db;this.notices=notices;this.activities=activities;this.owners=owners;this.permissions=permissions;this.json=json;
        delivery=new TransactionTemplate(manager);
        delivery.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }
    private String encode(Object value){
        try{return json.writeValueAsString(value);}catch(Exception ex){throw new IllegalStateException(ex);}
    }
    static void diff(List<String> lines,String field,Object before,Object after){
        if(!Objects.equals(before,after))lines.add(field+"："+text(before)+" → "+text(after));
    }
    private static String text(Object v){
        return v==null||v.toString().isBlank()?"未设置":v instanceof java.time.LocalDateTime?v.toString().replace('T',' '):v.toString();
    }
    private String range(Form f){
        return f.targets().stream().map(ApplicationForm.Target::name).collect(Collectors.joining("、"));
    }
    private String names(List<Long> ids){
        if(ids.isEmpty())return "无";
        return String.join("、",db.queryForList("SELECT org_name FROM organization WHERE id IN ("+
            String.join(",",Collections.nCopies(ids.size(),"?"))+") ORDER BY id",String.class,ids.toArray()));
    }
    void approved(Activity a,long amendment,int revision,Form x,Form y,String reason,boolean ack){
        var lines=new ArrayList<String>();
        diff(lines,"活动名称",x.title(),y.title());
        diff(lines,"开始时间",x.start(),y.start());diff(lines,"结束时间",x.end(),y.end());
        diff(lines,"地点",x.location(),y.location());
        diff(lines,"报名开始",x.signupStart(),y.signupStart());diff(lines,"报名截止",x.signupEnd(),y.signupEnd());
        diff(lines,"人数上限",x.capacity()==0?"不限":x.capacity(),y.capacity()==0?"不限":y.capacity());
        diff(lines,"参与要求",x.forced()?"强制参与":"自主报名",y.forced()?"强制参与":"自主报名");
        diff(lines,"参与范围",range(x),range(y));
        if(!x.host().equals(y.host()))diff(lines,"主办组织",names(List.of(x.host())),names(List.of(y.host())));
        if(!x.partners().equals(y.partners()))diff(lines,"承办组织",names(x.partners()),names(y.partners()));
        diff(lines,"简介",x.description(),y.description());diff(lines,"联系方式",x.contact(),y.contact());
        diff(lines,"材料",x.material(),y.material());
        if(!Objects.equals(x.plan(),y.plan()))lines.add("实施方案已调整，请关注负责人公布的最新安排");
        capture(a,amendment,revision,"#"+amendment+" V"+revision,y.title(),
            "GENERAL".equals(AmendmentController.classify(x,y))?"一般变更":"重大变更",reason,lines,ack);
    }
    public void cancelled(Activity a,String batch,String reason,boolean ack){
        capture(a,null,1,batch,a.getActivityName(),"活动取消",reason,
            List.of("活动状态："+(a.getStatus()==3?"进行中":"已发布")+" → 已取消"),ack);
    }
    // 业务事务仅冻结版本和接收人，发送任务只读取已提交的快照。
    private void capture(Activity a,Long amendment,int revision,String key,String title,String kind,String reason,List<String> lines,boolean ack){
        db.update("""
            INSERT INTO activity_update_version(activity_id,amendment_id,revision,version_key,title,kind,reason,changes,ack_required)
            VALUES(?,?,?,?,?,?,?,?,?)
            """,a.getId(),amendment,revision,key,title,kind,reason,encode(lines),ack);
        long id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        db.update("""
            INSERT INTO activity_update_recipient(version_id,user_id,student_id)
            SELECT ?,audience.uid,MAX(audience.sid) FROM (
              SELECT s.user_id uid,s.id sid FROM registration r JOIN student s ON s.id=r.student_id
              WHERE r.activity_id=? AND r.status IN (1,2)
              UNION ALL SELECT ?,NULL
              UNION ALL SELECT u.id,NULL FROM activity_organization l JOIN organization o ON o.id=l.organization_id AND o.status=1
              JOIN sys_user_organization m ON m.organization_id=o.id AND m.status=1
              JOIN sys_user u ON u.id=m.user_id AND u.status=1
              JOIN org_builtin_assignment g ON g.user_id=u.id AND g.organization_id=o.id AND g.status=1 AND (g.expires_at IS NULL OR g.expires_at>NOW())
              JOIN builtin_org_role roleDef ON roleDef.id=g.role_id AND roleDef.role_code='ACTIVITY_OWNER'
              JOIN global_builtin_assignment ur ON ur.user_id=u.id AND ur.role_id=(SELECT id FROM builtin_global_role WHERE role_code='ACTIVITY_OWNER')
              WHERE l.activity_id=? AND l.organization_role='UNDERTAKING'
            ) audience GROUP BY audience.uid
            """,id,a.getId(),a.getCreatorId(),a.getId());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
            public void afterCommit(){dispatch(id);}
        });
    }
    @Scheduled(fixedDelay=60000)
    public void retry(){
        for(long id:db.queryForList("SELECT DISTINCT version_id FROM activity_update_recipient WHERE notice_id IS NULL ORDER BY version_id LIMIT 30",Long.class))
            dispatch(id);
    }
    private void dispatch(long id){
        try{
            var version=version(id);
            if(version.get("amendment_id")==null){
                version.put("pending",new HashSet<>(db.queryForList("""
                    SELECT s.user_id FROM registration r JOIN student s ON s.id=r.student_id
                    WHERE r.activity_id=? AND r.status=0
                    """,Long.class,version.get("activity_id"))));
            }
            for(int batch=0;batch<10;batch++){
                boolean more=Boolean.TRUE.equals(delivery.execute(tx->{
                    var users=db.queryForList("""
                        SELECT user_id FROM activity_update_recipient WHERE version_id=? AND notice_id IS NULL
                        ORDER BY user_id LIMIT 100 FOR UPDATE SKIP LOCKED
                        """,Long.class,id);
                    for(long user:users){
                        long notice=send(version,user,false);
                        if(db.update("UPDATE activity_update_recipient SET notice_id=? WHERE version_id=? AND user_id=? AND notice_id IS NULL",notice,id,user)!=1)
                            throw new IllegalStateException("通知版本已变化");
                    }
                    return users.size()==100;
                }));
                if(!more)break;
            }
        }catch(RuntimeException e){log.warn("活动变更通知等待重试 version={}",id,e);}
    }
    private Map<String,Object> version(long id){
        return db.queryForMap("SELECT * FROM activity_update_version WHERE id=?",id);
    }
    static String clip(String s,int max){
        return s.codePointCount(0,s.length())<=max?s:s.substring(0,s.offsetByCodePoints(0,max-1))+"…";
    }
    private long send(Map<String,Object> v,long user,boolean reminder){
        var n=new Notice();
        n.setUserId(user);n.setBizType("ACTIVITY");n.setBizId((Long)v.get("activity_id"));
        boolean cancelled=v.get("amendment_id")==null && !reminder;
        boolean pending=cancelled && ((Set<?>)v.get("pending")).contains(user);
        n.setNoticeType(pending?"REGISTRATION_AUTO_CANCELLED":cancelled?"ACTIVITY_CANCELLED":"ACTIVITY_CHANGED");
        n.setTitle(clip((reminder?"再次提醒 · ":"")+v.get("kind")+" · "+v.get("title"),200));
        String lines;
        try{lines=String.join("\n",json.readValue(v.get("changes").toString(),String[].class));}
        catch(Exception ex){throw new IllegalStateException(ex);}
        n.setContent(clip((pending?"待确认报名已自动取消。":"")+"《"+v.get("title")+"》 "+v.get("version_key")+" · "+v.get("kind")+"\n生效时间 "+v.get("effective_at").toString().replace('T',' ')
            +"\n原因 "+v.get("reason")+"\n"+lines,1000));
        if(notices.insert(n)!=1 || n.getId()==null)throw new IllegalStateException("通知写入失败");
        return n.getId();
    }
    private long uid(){return SecurityUtils.getUserId();}
    private boolean canManage(long activity){

        if(SecurityUtils.hasRole("ACTIVITY_OWNER"))return owners.isAuthorizedOwner(activities.selectById(activity));
        if(!permissions.hasCurrentRole("ADMIN"))return false;
        var hosts=db.queryForList("SELECT organization_id FROM activity_organization WHERE activity_id=? AND organization_role='HOST'",Long.class,activity);
        return !hosts.isEmpty()&&permissions.canManageOrganization(hosts.get(0));
    }
    private void authorize(Map<String,Object> v){
        if(!canManage((Long)v.get("activity_id")))throw new BusinessException(403,"没有通知管理权限");
    }
    @GetMapping("/mine")
    @RequiresRole("STUDENT")
    public Result<?> mine(@RequestParam(required=false) Long activity){
        String sql="""
            FROM activity_update_recipient r JOIN activity_update_version v ON v.id=r.version_id
            JOIN student s ON s.id=r.student_id AND s.user_id=r.user_id WHERE r.user_id=?
            """;
        if(activity==null)return Result.success(db.queryForList("SELECT DISTINCT v.activity_id "+sql,uid()));
        var rows=db.queryForList("SELECT v.*,r.acknowledged_at "+sql+" AND v.activity_id=? ORDER BY v.id DESC",uid(),activity);
        return Result.success(rows);
    }
    @PostMapping("/{id}/ack")
    @RequiresRole("STUDENT")
    public Result<?> ack(@PathVariable long id){
        int n=db.update("""
            UPDATE activity_update_recipient r JOIN activity_update_version v ON v.id=r.version_id
            JOIN student s ON s.id=r.student_id AND s.user_id=r.user_id
            SET r.acknowledged_at=NOW() WHERE r.user_id=? AND r.version_id=? AND v.ack_required=1 AND r.acknowledged_at IS NULL
            """,uid(),id);
        if(n==0&&db.queryForList("SELECT 1 FROM activity_update_recipient WHERE user_id=? AND version_id=? AND student_id IS NOT NULL AND acknowledged_at IS NOT NULL",uid(),id).isEmpty())
            throw new BusinessException(403,"无权确认此版本");
        return Result.success();
    }
    @GetMapping
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> list(){
        var sql=new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(db);
        var args=new HashMap<String,Object>();
        String where="1=0";
        if(permissions.hasCurrentRole("ADMIN")){
            var scope=permissions.dataRange().organizationIds();
            if(!scope.isEmpty()){where="l.organization_role='HOST' AND l.organization_id IN (:scope)";args.put("scope",scope);}
        }else if(SecurityUtils.hasRole("ACTIVITY_OWNER")&&permissions.hasCurrentRole("ACTIVITY_OWNER")){
            where="a.creator_id=:uid AND (l.organization_id=:org OR l.id IS NULL)";
            args.put("uid",uid());args.put("org",permissions.current().currentOrganizationId());
        }
        return Result.success(sql.queryForList("""
            SELECT DISTINCT v.id,v.title,v.kind,v.version_key,v.effective_at,v.ack_required
            FROM activity_update_version v JOIN activity a ON a.id=v.activity_id
            LEFT JOIN activity_organization l ON l.activity_id=a.id WHERE
            """+where+" ORDER BY v.id DESC",args));
    }
    @GetMapping("/{id}")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> detail(@PathVariable long id){
        var v=version(id);authorize(v);
        v.put("students",db.queryForList("""
            SELECT s.student_no,u.real_name,r.notice_id,n.read_status,n.read_time,r.acknowledged_at,r.last_reminded,r.reminders
            FROM activity_update_recipient r JOIN student s ON s.id=r.student_id JOIN sys_user u ON u.id=r.user_id
            LEFT JOIN sys_notice n ON n.id=r.notice_id AND n.user_id=r.user_id WHERE r.version_id=? ORDER BY s.student_no
            """,id));
        return Result.success(v);
    }
    @PostMapping("/{id}/remind")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> remind(@PathVariable long id,@RequestParam String mode){
        var v=version(id);authorize(v);
        if(!Set.of("UNREAD","UNACK").contains(mode))throw new BusinessException("提醒类型无效");
        int sent=0;
        for(int i=0;i<10;i++){
            int count=delivery.execute(tx->{
                var users=db.queryForList("""
                    SELECT r.user_id FROM activity_update_recipient r JOIN sys_notice n ON n.id=r.notice_id
                    JOIN activity_update_version v ON v.id=r.version_id
                    WHERE r.version_id=? AND r.student_id IS NOT NULL
                    AND (r.last_reminded IS NULL OR r.last_reminded<=NOW()-INTERVAL 24 HOUR)
                    AND (v.amendment_id IS NULL OR EXISTS(SELECT 1 FROM registration reg
                        WHERE reg.student_id=r.student_id AND reg.activity_id=v.activity_id AND reg.status IN(1,2)))
                    AND r.acknowledged_at IS NULL AND
                    """+("UNREAD".equals(mode)?" n.read_status=0":" v.ack_required=1")+
                    " ORDER BY r.user_id LIMIT 100 FOR UPDATE SKIP LOCKED",Long.class,id);
                for(long user:users){
                    long notice=send(v,user,true);
                    db.update("""
                        UPDATE activity_update_recipient SET last_reminded=NOW(),
                        reminders=JSON_ARRAY_APPEND(COALESCE(reminders,JSON_ARRAY()),'$',JSON_OBJECT('time',NOW(),'actor',?,'notice',?,'mode',?))
                        WHERE version_id=? AND user_id=?
                        """,uid(),notice,mode,id,user);
                }
                return users.size();
            });
            sent+=count;if(count<100)break;
        }
        return Result.success(sent);
    }
}