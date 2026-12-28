package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.util.ExcelExportUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/activity/{activityId}/attendance")
@Transactional(readOnly=true)
public class AttendanceBoardController {
    private final JdbcTemplate db;
    private final ActivityMapper mapper;
    private final ActivityOrganizationService roles;

    public AttendanceBoardController(JdbcTemplate db, ActivityMapper mapper, ActivityOrganizationService roles) {
        this.db=db;
        this.mapper=mapper;
        this.roles=roles;
    }

    private Activity require(long id) {
        Activity a=mapper.selectById(id);
        if(a==null || (!roles.isAuthorizedOwner(a) && !roles.isOrganizationAdmin(a)))
            throw new BusinessException(403,"无权查看该活动签到");
        return a;
    }

    @GetMapping("/board")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<?> board(@PathVariable long activityId) {
        var a=require(activityId);
        var history=db.queryForList("""
            select s.id,s.kind,u.real_name initiator,s.starts_at,s.ends_at,s.closed_at,
                (select count(*) from attendance_operation o where o.session_id=s.id) scans,
                case when s.closed_at is not null then 'CLOSED' when s.ends_at<=now() then 'EXPIRED' else 'OPEN' end state,
                greatest(timestampdiff(microsecond,now(3),s.ends_at) div 1000,0) remaining
            from activity_attendance_session s join sys_user u on u.id=s.initiator_id
            where s.activity_id=? order by s.id desc
            """,activityId);
        return Result.success(Map.of("now",LocalDateTime.now(),"status",a.getStatus(),"start",a.getStartTime(),
            "end",a.getEndTime(),"sessions",history));
    }

    private static final String FROM="""
        from registration r join activity act on act.id=r.activity_id join student st on st.id=r.student_id join sys_user u on u.id=st.user_id
        left join student_class c on c.id=st.class_id left join grade g on g.id=c.grade_id
        left join major m on m.id=g.major_id left join organization d on d.id=m.organization_id
        left join organization p on p.id=d.parent_id
        left join attendance t on t.registration_id=r.id
        where r.activity_id=? and r.status=1
        """;
    private static final String COLLEGE="case when d.org_type='COLLEGE' then d.org_name when p.org_type='COLLEGE' then p.org_name end";
    private record Query(String fields,String from,List<Object> args) {}

    private Query rosterQuery(long id,Map<String,String> filters,boolean dual) {
        var args=new ArrayList<Object>();
        args.add(id);
        var from=new StringBuilder(FROM);
        Map.of("student","u.real_name","number","st.student_no","college",COLLEGE,"major","m.major_name","group","c.class_name")
            .forEach((k,col)->{
                String term=filters.getOrDefault(k,"").trim();
                if(!term.isEmpty()) {
                    from.append(" and locate(?,").append(col).append(")>0");
                    args.add(term);
                }
            });
        String complete="IF(act.status=5,NULL,"+(dual?"t.checkout_time":"t.check_time")+")";
        for(String term:List.of("source","method","arrival","departure","completion")) {
            String value=filters.getOrDefault(term,"");
            if(value.isBlank()) continue;
            from.append(" and ").append(switch(term+":"+value) {
                case "source:FORCED" -> "r.source_type='FORCED'";
                case "source:SELF" -> "r.source_type='SELF'";
                case "method:QR" -> "t.check_method='QR'";
                case "method:MANUAL" -> "(t.check_method='MANUAL' or t.checkout_method='MANUAL')";
                case "arrival:YES" -> "t.id is not null";
                case "arrival:NO" -> "t.id is null";
                case "departure:YES" -> "t.checkout_time is not null";
                case "departure:NO" -> "t.id is not null and t.checkout_time is null";
                case "completion:YES" -> complete+" is not null";
                case "completion:NO" -> complete+" is null";
                default -> throw new BusinessException("无效的签到筛选项");
            });
        }
        String fields="select r.id,act.status activityStatus,u.real_name,st.student_no,"+COLLEGE+" college,m.major_name,c.class_name,"+
            "r.source_type,t.check_method,t.check_time,t.checkout_method,t.checkout_time ";
        return new Query(fields,from.toString(),args);
    }

    private List<Map<String,Object>> batch(Query q,long offset,int size) {
        return db.queryForList(q.fields+q.from+" order by r.id limit "+size+" offset "+offset,q.args.toArray());
    }

    @GetMapping("/roster")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<?> roster(@PathVariable long activityId,@RequestParam Map<String,String> filters,
                            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size) {
        var a=require(activityId);
        if(page<1 || size<1 || size>100) throw new BusinessException("分页参数无效");
        var q=rosterQuery(activityId,filters,"CHECK_IN_OUT".equals(a.getAttendanceMode()));
        return Result.success(Map.of("rows",batch(q,(page-1L)*size,size),
            "total",db.queryForObject("select count(*) "+q.from,Long.class,q.args.toArray())));
    }

    private String method(Object m) { return m==null?"":("QR".equals(m)?"扫码":"补签"); }
    private String minute(Object t) { return t==null?"":t.toString().replace('T',' ').substring(0,16); }

    @GetMapping("/roster/export")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public ResponseEntity<byte[]> export(@PathVariable long activityId,@RequestParam Map<String,String> filters) {
        boolean dual="CHECK_IN_OUT".equals(require(activityId).getAttendanceMode());
        var q=rosterQuery(activityId,filters,dual);
        List<Object[]> data=new ArrayList<>();
        while(true) {
            var rows=batch(q,data.size(),1000);
            for(var r:rows) {
                var cells=new ArrayList<Object>(Arrays.asList(r.get("real_name"),r.get("student_no"),r.get("college"),
                    r.get("major_name"),r.get("class_name"),"FORCED".equals(r.get("source_type"))?"强制参与":"自愿报名",
                    method(r.get("check_method")),minute(r.get("check_time"))));
                if(dual) Collections.addAll(cells,method(r.get("checkout_method")),minute(r.get("checkout_time")));
                cells.add(dual?"签到及签退":"单次签到");
                cells.add("5".equals(String.valueOf(r.get("activityStatus"))) || r.get(dual?"checkout_time":"check_time")==null?"未完成":"已完成");
                data.add(cells.toArray());
            }
            if(rows.size()<1000) break;
        }
        var headers=new ArrayList<>(List.of("姓名","学号","学院","专业","班级","报名来源","签到方式","签到时间"));
        if(dual) Collections.addAll(headers,"签退方式","签退时间");
        headers.add("签到模式");
        headers.add("有效参与");
        return ExcelExportUtils.xlsx("签到名单",headers.toArray(String[]::new),data,"签到名单","attendance.xlsx");
    }

    @GetMapping("/operations")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<?> operations(@PathVariable long activityId,@RequestParam(defaultValue="1") int page) {
        require(activityId);
        if(page<1) throw new BusinessException("页码无效");
        String from="""
            from attendance_operation o join registration r on r.id=o.registration_id
            join student st on st.id=r.student_id join sys_user u on u.id=st.user_id
            join sys_user op on op.id=o.operator_id where r.activity_id=? and o.session_id is null
            """;
        return Result.success(Map.of("total",db.queryForObject("select count(*) "+from,Long.class,activityId),
            "rows",db.queryForList("select u.real_name,st.student_no,op.real_name actor,o.action,o.reason,o.operated_at "+
                from+" order by o.id desc limit 20 offset ?",activityId,(page-1L)*20)));
    }
}
