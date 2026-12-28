package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.common.annotation.RequiresPermission;
import com.xingong.activitymanage.common.result.*;
import com.xingong.activitymanage.common.security.DynamicAccess;
import com.xingong.activitymanage.common.util.ExcelExportUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static com.xingong.activitymanage.activity.service.ScopedActivityQueries.*;

/** 专用于自定义工作空间的受限数据投影。内置工作空间仍使用原业务接口。 */
@RestController
@RequestMapping("/api/scoped")
@Transactional(readOnly=true)
public class ScopedBusinessController {
    private final NamedParameterJdbcTemplate db;
    private final ScopedActivityQueries queries;
    public ScopedBusinessController(NamedParameterJdbcTemplate db,ScopedActivityQueries queries){
        this.db=db;this.queries=queries;
    }

    @GetMapping("/planner-options") @RequiresPermission("planner:view")
    public Result<?> plannerOptions(){
        return Result.success(Map.of(
            "types",db.queryForList("SELECT id,type_name typeName FROM activity_type WHERE status=1 ORDER BY sort_order,id",Map.of()),
            "tags",db.queryForList("SELECT id,tag_name tagName FROM tag WHERE status=1 AND tag_type=1 AND review_status=1 ORDER BY sort_order,id",Map.of())));
    }

    // 下拉框只投影对应业务权限范围内的活动名称；请求参数只能缩小候选集合。
    @GetMapping("/choices")
    @RequiresPermission(value={"participation:view","registration:view","attendance:view","feedback:view","execution:view","amendment:view","lifecycle:view"},all=false)
    public Result<?> choices(@RequestParam String feature,@RequestParam(defaultValue="") String keyword,
                             @RequestParam(required=false) Long id){
        String code=switch(feature){
            case "participation","registration","attendance","feedback","execution","amendment","lifecycle" -> feature+":view";
            default -> throw DynamicAccess.denied();
        };
        var args=new HashMap<String,Object>();
        args.put("keyword",keyword);args.put("id",id);
        return Result.success(db.queryForList("SELECT a.id,a.activity_name title"+FROM+scope(code,args)
            +" AND INSTR(a.activity_name,:keyword)>0 AND (:id IS NULL OR a.id=:id) ORDER BY a.id DESC LIMIT 60",args));
    }

    @GetMapping("/home") @RequiresPermission("home:view")
    public Result<?> home(){
        var args=new HashMap<String,Object>();
        return Result.success(db.queryForList("SELECT a.status,COUNT(*) total"+FROM+
            scope("home:view",args)+" GROUP BY a.status",args));
    }
    @GetMapping("/statistics") @RequiresPermission("statistics:view")
    public Result<?> statistics(){return aggregate("statistics:view","YEAR(a.start_time)");}
    @GetMapping("/statistics/types") @RequiresPermission("statistics:view")
    public Result<?> types(){return aggregate("statistics:view","t.type_name");}
    @GetMapping("/statistics/export") @RequiresPermission("statistics:export")
    public ResponseEntity<byte[]> yearly(){
        var rows=totals("statistics:export","YEAR(a.start_time)").stream().map(r->new Object[]{
            r.get("bucket"),r.get("activities"),r.get("registered"),r.get("attended"),r.get("effective")}).toList();
        return ExcelExportUtils.xlsx("年度统计",new String[]{"年度","活动","报名","签到","有效参与"},rows,"年度统计","annual.xlsx");
    }

    @GetMapping("/statistics/organizations") @RequiresPermission("statistics:organization")
    public Result<?> organizations(){return aggregate("statistics:organization","CONCAT(o.org_name,' #',h.organization_id)");}

    private Result<?> aggregate(String code,String column){return Result.success(totals(code,column));}
    private List<Map<String,Object>> totals(String code,String column){
        var args=new HashMap<String,Object>();
        String sql="WITH visible AS (SELECT a.id,"+column+" bucket"+FROM+scope(code,args)+"""
            ) SELECT v.bucket,COUNT(DISTINCT v.id) activities,COUNT(r.id) registered,
              COUNT(att.id) attended,COUNT(att.checkout_time) checkedOut,COUNT(IF(/*effective*/,1,NULL)) effective
            FROM visible v JOIN activity act ON act.id=v.id LEFT JOIN registration r ON r.activity_id=v.id AND r.status=1
            LEFT JOIN attendance att ON att.registration_id=r.id GROUP BY v.bucket ORDER BY v.bucket
            """;
        return db.queryForList(sql.replace("/*effective*/",AttendanceSessionService.EFFECTIVE_SQL),args);
    }
    private Result<?> page(String fields,String from,Map<String,Object> args,int page){
        args.put("offset",Math.max(0L,page-1L)*30);
        return Result.success(new PageResult<>(db.queryForObject("SELECT COUNT(*) "+from,args,Long.class),
            db.queryForList("SELECT "+fields+" "+from+" ORDER BY 1 DESC LIMIT 30 OFFSET :offset",args)));
    }
    private String applications(String code,Map<String,Object> args){
        return " FROM activity_application p WHERE "+DynamicAccess.current().predicate(code,"p.host_organization_id","p.creator_id",args);
    }
    @GetMapping("/applications") @RequiresPermission("application:view")
    public Result<?> applications(@RequestParam(defaultValue="1") int page,@RequestParam(required=false) Long id,
                                  @RequestParam(defaultValue="") String keyword){
        var args=new HashMap<String,Object>();args.put("id",id);args.put("kw",keyword);
        return page("p.id,p.title,p.application_no,p.application_status,p.revision,p.host_organization_id,p.submit_time,p.estimated_start_time,p.estimated_end_time,p.activity_location",
            applications("application:view",args)+" AND (:id IS NULL OR p.id=:id) AND INSTR(p.title,:kw)>0",args,page);
    }
    @GetMapping("/applications/{id}/history") @RequiresPermission("application:history")
    public Result<?> history(@PathVariable long id){
        var args=new HashMap<String,Object>();args.put("id",id);
        return Result.success(db.queryForList("""
            SELECT i.application_version,i.approval_status,i.current_step,n.node_name,n.node_status,n.process_time,r.action,r.create_time
            FROM activity_approval_instance i LEFT JOIN activity_approval_node n ON n.instance_id=i.id
            LEFT JOIN activity_approval_record r ON r.node_id=n.id WHERE i.application_id IN (SELECT p.id
            """+applications("application:history",args)+" AND p.id=:id) ORDER BY i.id,n.node_sequence,r.id",args));
    }

    private Result<?> records(long id,String code,String sql){
        queries.require(code,id);
        return Result.success(db.queryForList(sql,Map.of("id",id)));
    }
    @GetMapping("/{id}/amendments") @RequiresPermission("amendment:view")
    public Result<?> amendments(@PathVariable long id){
        return records(id,"amendment:view","SELECT id,kind,revision,stage,submitted FROM activity_amendment WHERE activity_id=:id ORDER BY id DESC");
    }
    @GetMapping("/{id}/execution") @RequiresPermission("execution:view")
    public Result<?> execution(@PathVariable long id){
        return records(id,"execution:view","SELECT revision,action,stage,created,deadline,payload->>'$.form.phase' phase,payload->>'$.form.content' content,payload->>'$.form.outcomes' outcomes,payload->>'$.form.improvement' improvement FROM activity_execution_record WHERE activity_id=:id ORDER BY revision");
    }
    @GetMapping("/{id}/lifecycle") @RequiresPermission("lifecycle:view")
    public Result<?> lifecycle(@PathVariable long id){
        return records(id,"lifecycle:view","""
            SELECT a.activity_name,a.status,a.start_time,a.end_time,p.application_status,p.submit_time,p.completion_time,
              c.confirmed_at prepared,(SELECT stage FROM activity_execution_record e WHERE e.activity_id=a.id ORDER BY revision DESC LIMIT 1) executionStage,
              ar.created archived FROM activity a LEFT JOIN activity_application p ON p.activity_id=a.id
              LEFT JOIN activity_preparation c ON c.activity_id=a.id LEFT JOIN activity_archive ar ON ar.activity_id=a.id WHERE a.id=:id
            """);
    }
    @GetMapping("/{id}/feedback") @RequiresPermission("feedback:view")
    public Result<?> feedback(@PathVariable long id){
        return records(id,"feedback:view","""
            SELECT e.rating,e.content,e.create_time FROM evaluation e JOIN registration r ON r.id=e.registration_id
            JOIN attendance att ON att.registration_id=r.id JOIN activity act ON act.id=r.activity_id
            WHERE r.activity_id=:id AND act.status IN (4,6) AND act.end_time<=NOW() AND
            """+AttendanceSessionService.EFFECTIVE_SQL);
    }
    private static final String ROSTER="""
         FROM registration r JOIN student s ON s.id=r.student_id JOIN sys_user u ON u.id=s.user_id
         LEFT JOIN attendance att ON att.registration_id=r.id WHERE r.activity_id=:id AND r.status=1
        """;
    private static final String PERSON="r.id,u.real_name,RIGHT(s.student_no,4) studentSuffix,r.source_type";
    private static final String TIMES=",att.check_time,att.checkout_time";
    @GetMapping("/{id}/registrations") @RequiresPermission("registration:view")
    public Result<?> registration(@PathVariable long id,@RequestParam(defaultValue="1") int page){
        queries.require("registration:view",id);
        return page(PERSON,ROSTER,new HashMap<>(Map.of("id",id)),page);
    }
    @GetMapping("/{id}/attendance") @RequiresPermission("attendance:view")
    public Result<?> attendance(@PathVariable long id,@RequestParam(defaultValue="1") int page){
        queries.require("attendance:view",id);
        return page(PERSON+TIMES,ROSTER,new HashMap<>(Map.of("id",id)),page);
    }
    @GetMapping("/{id}/attendance/history") @RequiresPermission("attendance:history")
    public Result<?> operations(@PathVariable long id){
        return records(id,"attendance:history","SELECT x.registration_id,x.action,x.operated_at FROM attendance_operation x JOIN registration r ON r.id=x.registration_id WHERE r.activity_id=:id ORDER BY x.id DESC");
    }
    @GetMapping("/{id}/registrations/export") @RequiresPermission("registration:export")
    public ResponseEntity<byte[]> registrationsExport(@PathVariable long id){return export(id,false);}
    @GetMapping("/{id}/attendance/export") @RequiresPermission("attendance:export")
    public ResponseEntity<byte[]> attendanceExport(@PathVariable long id){return export(id,true);}
    private ResponseEntity<byte[]> export(long id,boolean attendance){
        queries.require(attendance?"attendance:export":"registration:export",id);
        var rows=db.query("SELECT "+PERSON+(attendance?TIMES:"")+ROSTER+" ORDER BY r.id DESC",Map.of("id",id),
            (r,i)->attendance?new Object[]{r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6)}
                :new Object[]{r.getString(2),r.getString(3),r.getString(4)});
        return ExcelExportUtils.xlsx("名单",attendance?new String[]{"姓名","学号末四位","来源","签到","签退"}:
            new String[]{"姓名","学号末四位","来源"},rows,"名单","roster.xlsx");
    }

    @GetMapping("/venues") @RequiresPermission("venue:view")
    public Result<?> venues(){
        return Result.success(db.queryForList("""
            SELECT v.id,v.name,c.name campus,t.name category,v.capacity,v.address,v.facilities,v.building,v.floor,v.description,v.opening_time,v.closing_time
            FROM venue v JOIN campus c ON c.id=v.campus_id JOIN venue_type t ON t.id=v.type_id
            WHERE v.status='ENABLED' AND c.status=1 AND t.status=1
            """,Map.of()));
    }
    @GetMapping("/venues/{id}/calendar") @RequiresPermission("venue:calendar")
    public Result<?> calendar(@PathVariable long id){
        return Result.success(db.queryForList("""
            SELECT setup_start_time startTime,cleanup_end_time endTime FROM venue_booking
            WHERE venue_id=:id AND booking_status IN ('CONFIRMED','PENDING') AND cleanup_end_time>NOW()
            UNION ALL SELECT start_time,end_time FROM venue_block WHERE venue_id=:id AND released_at IS NULL AND end_time>NOW()
            """,Map.of("id",id)));
    }
    @GetMapping("/bookings") @RequiresPermission("venue:booking")
    public Result<?> bookings(@RequestParam(defaultValue="1") int page){
        var args=new HashMap<String,Object>();
        return page("b.id,b.venue_id,b.start_time,b.end_time,b.booking_status","FROM venue_booking b WHERE "+
            DynamicAccess.current().predicate("venue:booking","b.organizer_org_id","b.creator_id",args),args,page);
    }
    @GetMapping("/notices") @RequiresPermission("home:notice")
    public Result<?> notices(){
        return Result.success(db.queryForList("SELECT id,title,content,create_time FROM sys_notice WHERE user_id=:uid AND biz_type='ANNOUNCEMENT' ORDER BY id DESC LIMIT 30",
            Map.of("uid",com.xingong.activitymanage.common.security.SecurityUtils.getUserId())));
    }
    @GetMapping("/applications/{id}/plan") @RequiresPermission("application:plan")
    public Result<?> plan(@PathVariable long id){
        var args=new HashMap<String,Object>();args.put("id",id);
        return Result.success(db.queryForList("""
            SELECT p.revision,(SELECT h.snapshot->>'$.form.implementationPlan' FROM activity_application_history h
              WHERE h.application_id=p.id AND h.revision=p.revision) plan
            """+applications("application:plan",args)+" AND p.id=:id",args));
    }
    @GetMapping("/{id}/participation") @RequiresPermission("participation:view")
    public Result<?> participation(@PathVariable long id){
        return records(id,"participation:view",("""
            SELECT COUNT(r.id) registered,COUNT(att.id) attended,COUNT(att.checkout_time) checkedOut,
            COUNT(IF(/*effective*/,1,NULL)) effective FROM activity act
            LEFT JOIN registration r ON r.activity_id=act.id AND r.status=1
            LEFT JOIN attendance att ON att.registration_id=r.id WHERE act.id=:id
            """).replace("/*effective*/",AttendanceSessionService.EFFECTIVE_SQL));
    }
    @GetMapping("/{id}/sessions") @RequiresPermission("attendance:sessions")
    public Result<?> sessions(@PathVariable long id){
        return records(id,"attendance:sessions","SELECT kind,starts_at,ends_at,closed_at FROM activity_attendance_session WHERE activity_id=:id ORDER BY id DESC");
    }
    @GetMapping("/{id}/receipts") @RequiresPermission("amendment:receipts")
    public Result<?> receipts(@PathVariable long id){
        return records(id,"amendment:receipts","""
            SELECT v.revision,COUNT(r.student_id) recipients,COUNT(n.id) sent,COUNT(IF(n.read_status=1,1,NULL)) readers,
             IF(v.ack_required,COUNT(r.acknowledged_at),NULL) acknowledged
            FROM activity_update_version v LEFT JOIN activity_update_recipient r ON r.version_id=v.id
            LEFT JOIN sys_notice n ON n.id=r.notice_id WHERE v.activity_id=:id GROUP BY v.id ORDER BY v.id DESC
            """);
    }
    private String exceptions(String code, Map<String,Object> args){
        return " FROM business_exception x WHERE x.business_type IN ('ACTIVITY_SUMMARY','ACTIVITY_RECTIFICATION','ACTIVITY_ACCEPTANCE','VENUE') AND x.activity_id IN (SELECT a.id"+FROM+scope(code,args)+")";
    }
    @GetMapping("/alerts") @RequiresPermission("alert:view")
    public Result<?> alerts(@RequestParam(defaultValue="1") int page){
        var args=new HashMap<String,Object>();
        return page("x.id,x.activity_id,x.exception_title,x.severity,x.status alert_status,x.first_detected_time",exceptions("alert:view",args),args,page);
    }
    @GetMapping("/alerts/{id}") @RequiresPermission("alert:history")
    public Result<?> events(@PathVariable long id){
        var args=new HashMap<String,Object>();args.put("id",id);
        return Result.success(db.queryForList("SELECT action,created FROM business_exception_history WHERE exception_id IN (SELECT x.id"+exceptions("alert:history",args)+" AND x.id=:id) ORDER BY id",args));
    }
    private String students(String code,Map<String,Object> args){
        String filter=DynamicAccess.current().predicate(code,"m.organization_id","s.user_id",args);
        if(!args.containsKey("dynamicIds"))throw DynamicAccess.denied();
        return """
            FROM student s JOIN sys_user u ON u.id=s.user_id JOIN student_class c ON c.id=s.class_id
            JOIN grade g ON g.id=c.grade_id JOIN major m ON m.id=g.major_id WHERE
            """+filter;
    }
    @GetMapping("/students") @RequiresPermission("student:view")
    public Result<?> roster(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="") String keyword){
        var args=new HashMap<String,Object>();args.put("kw",keyword);
        return page("s.id,u.real_name,RIGHT(s.student_no,4) studentSuffix,m.major_name,g.grade_name,c.class_name",
            students("student:view",args)+" AND INSTR(CONCAT_WS(' ',u.real_name,m.major_name,g.grade_name,c.class_name),:kw)>0",args,page);
    }
    @GetMapping("/students/{id}") @RequiresPermission("student:profile")
    public Result<?> profile(@PathVariable long id){
        var args=new HashMap<String,Object>();args.put("id",id);
        return Result.success(db.queryForList("""
            SELECT act.activity_name,act.start_time,att.check_time,att.checkout_time,IF(/*effective*/,'是','否') completed
            FROM registration r JOIN activity act ON act.id=r.activity_id LEFT JOIN attendance att ON att.registration_id=r.id
            JOIN activity_organization h ON h.activity_id=act.id AND h.organization_role='HOST'
            WHERE r.status=1 AND h.organization_id IN (:dynamicIds) AND r.student_id IN (SELECT s.id
            """.replace("/*effective*/",AttendanceSessionService.EFFECTIVE_SQL)+students("student:profile",args)+" AND s.id=:id) ORDER BY act.start_time DESC",args));
    }
    @GetMapping("/students/export") @RequiresPermission("student:export")
    public ResponseEntity<byte[]> classes(){
        var args=new HashMap<String,Object>();
        var rows=db.query("SELECT m.major_name,g.grade_name,c.class_name,COUNT(*),SUM((SELECT COUNT(*) FROM registration r JOIN activity_organization h ON h.activity_id=r.activity_id AND h.organization_role='HOST' WHERE r.status=1 AND r.student_id=s.id AND h.organization_id IN (:dynamicIds))) "+students("student:export",args)
            +" GROUP BY m.id,g.id,c.id,m.major_name,g.grade_name,c.class_name",args,(rs,i)->new Object[]{rs.getString(1),rs.getString(2),rs.getString(3),rs.getLong(4),rs.getLong(5)});
        return ExcelExportUtils.xlsx("班级汇总",new String[]{"专业","年级","班级","人数","范围内报名人次"},rows,"班级汇总","classes.xlsx");
    }
    @GetMapping("/venues/blocks") @RequiresPermission("venue:block")
    public Result<?> blocks(){
        return Result.success(db.queryForList("SELECT id,venue_id,start_time,end_time,block_type FROM venue_block WHERE released_at IS NULL AND end_time>NOW() ORDER BY start_time",Map.of()));
    }
    @GetMapping("/venues/usage") @RequiresPermission("venue:usage")
    public Result<?> usage(){
        return Result.success(db.queryForList("""
            SELECT v.name,b.booking_status,COUNT(*) total,MAX(b.end_time) lastEnd
            FROM venue_booking b JOIN venue v ON v.id=b.venue_id WHERE b.end_time<=NOW()
            GROUP BY v.id,b.booking_status ORDER BY lastEnd DESC
            """,Map.of()));
    }
}
