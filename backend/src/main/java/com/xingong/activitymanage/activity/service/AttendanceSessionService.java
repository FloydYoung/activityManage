package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.*;
import java.util.*;

@Service
@Transactional
public class AttendanceSessionService {
    public static final String EFFECTIVE_SQL="r.status=1 AND act.status<>5 AND att.id IS NOT NULL AND (act.attendance_mode='CHECK_IN_ONLY' OR att.checkout_time IS NOT NULL)";
    public static final String SUMMARY_SQL="""
        SELECT COUNT(*) registrations, COUNT(IF(r.status=1,1,NULL)) active_count,
          COUNT(IF(r.status=1,1,NULL)) registered,COUNT(att.id) attendance,
          IF(MAX(act.attendance_mode)='CHECK_IN_OUT',COUNT(att.checkout_time),NULL) checkedOut,
          COUNT(IF(/*effective*/,1,NULL)) effective,
          COALESCE(ROUND(100*COUNT(IF(/*effective*/,1,NULL))/NULLIF(COUNT(IF(r.status=1,1,NULL)),0),2),0) effectiveRate,
          COUNT(e.id) evaluations, ROUND(AVG(e.rating),2) rating
        FROM registration r JOIN activity act ON act.id=r.activity_id
        LEFT JOIN attendance att ON att.registration_id=r.id AND r.status=1
        LEFT JOIN evaluation e ON e.registration_id=r.id AND act.status IN (4,6) AND act.end_time<=NOW() AND /*effective*/
        WHERE r.activity_id=?
        """.replace("/*effective*/",EFFECTIVE_SQL);

    public enum Kind { CHECK_IN, CHECK_OUT }
    public record Session(long id, Kind kind, long initiator, LocalDateTime start, LocalDateTime end,
                          LocalDateTime closedAt, String status) {}
    public record Ticket(String credential, long expiresInMillis, Kind type) {}
    private static final String PREFIX="attendance:qr:";
    private final SecureRandom random=new SecureRandom();
    private final JdbcTemplate db;
    private final ActivityMapper activities;
    private final ActivityOrganizationService roles;
    private final StringRedisTemplate redis;

    public AttendanceSessionService(JdbcTemplate db, ActivityMapper activities, ActivityOrganizationService roles,
                                    StringRedisTemplate redis) {
        this.db=db;
        this.activities=activities;
        this.roles=roles;
        this.redis=redis;
    }

    private Activity lock(long id, boolean manage) {
        Activity a=activities.selectByIdForUpdate(id);
        if(a==null) throw new BusinessException("活动不存在");
        if(manage && !roles.isAuthorizedOwner(a) && !roles.isOrganizationAdmin(a))
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(),"无权管理该活动签到");
        return a;
    }

    public static boolean effective(Activity a, boolean registered, boolean signed, boolean left) {
        return registered && !Objects.equals(a.getStatus(),5) && signed && (!dual(a) || left);
    }

    static boolean dual(Activity a) { return "CHECK_IN_OUT".equals(a.getAttendanceMode()); }

    static LocalDateTime limit(Activity a, Kind kind, LocalDateTime now) {
        if(kind==null) throw new BusinessException("请选择签到或签退");
        if(!Set.of(2,3,4).contains(a.getStatus())) throw new BusinessException("当前活动状态不允许扫码");
        if(kind==Kind.CHECK_OUT) {
            if(!dual(a)) throw new BusinessException("单次签到活动无需签退");
            if(now.isBefore(a.getEndTime().minusMinutes(30)) || !now.isBefore(a.getEndTime().plusMinutes(30)))
                throw new BusinessException("仅限结束前后30分钟内签退");
            return a.getEndTime().plusMinutes(30);
        }
        if(a.getStatus()==4 || now.isBefore(a.getStartTime().minusMinutes(30)) || !now.isBefore(a.getEndTime()))
            throw new BusinessException("仅限活动开始前30分钟至活动结束前签到");
        return a.getEndTime();
    }

    private List<Session> rows(long id) {
        return db.query("select * from activity_attendance_session where activity_id=? order by id desc for update",
            (rs,i)->{
                var closed=rs.getObject("closed_at",LocalDateTime.class);
                var end=rs.getObject("ends_at",LocalDateTime.class);
                return new Session(rs.getLong("id"),Kind.valueOf(rs.getString("kind")),rs.getLong("initiator_id"),
                    rs.getObject("starts_at",LocalDateTime.class),end,closed,
                    closed!=null?"CLOSED":LocalDateTime.now().isBefore(end)?"OPEN":"EXPIRED");
            },id);
    }

    public List<Session> history(long id) {
        lock(id,true);
        return rows(id);
    }

    private Session open(long id,long sid) {
        return rows(id).stream().filter(s->s.id==sid && "OPEN".equals(s.status)).findFirst()
            .orElseThrow(()->new BusinessException("场次不存在、已关闭或已过期"));
    }

    private LocalDateTime deadline(LocalDateTime from,Integer minutes,LocalDateTime max) {
        int m=minutes==null?10:minutes;
        if(m<1 || m>60) throw new BusinessException("时长须为1至60分钟");
        var end=from.plusMinutes(m);
        if(!from.isBefore(max)) throw new BusinessException("已到可用时段上限");
        return end.isAfter(max)?max:end;
    }

    public Session start(long id,Kind kind,Integer minutes) {
        Activity a=lock(id,true);
        for(var s:rows(id)) {
            if("OPEN".equals(s.status)) throw new BusinessException("请先关闭当前场次");
            if(s.kind==Kind.CHECK_OUT) throw new BusinessException("签退已开启，不可再次发起");
            if(s.kind==kind) throw new BusinessException("不支持多轮签到，请使用手动补签");
        }
        var now=LocalDateTime.now().withNano(0);
        var end=deadline(now,minutes,limit(a,kind,now));
        db.update("insert into activity_attendance_session(activity_id,kind,initiator_id,starts_at,ends_at) values(?,?,?,?,?)",
            id,kind.name(),SecurityUtils.getUserId(),now,end);
        return rows(id).get(0);
    }

    public void extend(long id,long sid,Integer minutes) {
        var a=lock(id,true);
        var s=open(id,sid);
        db.update("update activity_attendance_session set ends_at=? where id=?",
            deadline(s.end,minutes,limit(a,s.kind,LocalDateTime.now())),sid);
    }

    public void close(long id,long sid) {
        lock(id,true);
        open(id,sid);
        db.update("update activity_attendance_session set closed_at=now() where id=?",sid);
    }

    private String binding(long id,Session s) { return id+":"+s.id+":"+s.kind; }

    public Ticket issue(long id,long sid) {
        var a=lock(id,true);
        var s=open(id,sid);
        var now=LocalDateTime.now();
        var max=limit(a,s.kind,now);
        long ttl=Math.min(30000,Duration.between(now,s.end.isBefore(max)?s.end:max).toMillis());
        if(ttl<=0) throw new BusinessException("场次已过期");
        byte[] bytes=new byte[32];
        random.nextBytes(bytes);
        String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        try {
            redis.opsForValue().set(PREFIX+token,binding(id,s),Duration.ofMillis(ttl));
        } catch(RuntimeException e) { throw unavailable(); }
        return new Ticket(token,ttl,s.kind);
    }

    private BusinessException unavailable() { return new BusinessException("签到凭证服务暂不可用，请稍后重试"); }

    private String resolve(String token) {
        String value;
        try { value=redis.opsForValue().get(PREFIX+token); }
        catch(RuntimeException e) { throw unavailable(); }
        if(value==null) throw new BusinessException("二维码无效或已过期，请重新扫码");
        return value;
    }

    static void validate(boolean out,boolean signed,boolean left) {
        if(out && !signed) throw new BusinessException("请先签到");
        if(out?left:signed) throw new BusinessException(out?"已签退":"已签到");
    }

    public static String participation(Activity a,boolean signed,boolean left,LocalDateTime now) {
        if(!signed) return "未签到";
        if(!dual(a)) return "已完成参与";
        if(left) return "已签退";
        return now.isBefore(a.getEndTime().plusMinutes(30))?"等待签退":"未签退";
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> mine(List<Long> ids) {
        if(ids.isEmpty() || ids.size()>100) throw new BusinessException("请选择1至100场活动");
        var args=new ArrayList<Object>();
        args.add(SecurityUtils.getUserId());
        args.addAll(ids);
        String sql="""
            select a.id activityId,a.activity_name activityName,a.location,a.status,a.end_time,
              a.attendance_mode attendanceMode,t.check_time checkTime,t.checkout_time checkoutTime,
              t.check_method checkMethod,t.checkout_method checkoutMethod,
              i.id started,o.id leaving,
              (i.closed_at is null and now()>=i.starts_at and now()<i.ends_at
                and now()>=date_sub(a.start_time,interval 30 minute) and now()<a.end_time) canIn,
              (o.closed_at is null and now()>=o.starts_at and now()<o.ends_at
                and now()>=date_sub(a.end_time,interval 30 minute) and now()<date_add(a.end_time,interval 30 minute)) canOut
            from registration r join student st on st.id=r.student_id join activity a on a.id=r.activity_id
            left join attendance t on t.registration_id=r.id
            left join activity_attendance_session i on i.activity_id=a.id and i.kind='CHECK_IN'
            left join activity_attendance_session o on o.activity_id=a.id and o.kind='CHECK_OUT'
            where st.user_id=? and r.status=1 and a.id in (
            """+String.join(",",Collections.nCopies(ids.size(),"?"))+")";
        return db.query(sql,(rs,index)->{
            var a=new Activity();
            a.setAttendanceMode(rs.getString("attendanceMode"));
            a.setEndTime(rs.getObject("end_time",LocalDateTime.class));
            int status=rs.getInt("status");
            boolean signed=rs.getObject("checkTime")!=null, left=rs.getObject("checkoutTime")!=null;
            boolean in=!signed && (status==2 || status==3) && rs.getBoolean("canIn");
            boolean out=dual(a) && signed && !left && status>=2 && status<=4 && rs.getBoolean("canOut");
            var now=LocalDateTime.now();
            String state=participation(a,signed,left,now);
            if(status==5) state="活动已取消";
            else if(in) state="签到中";
            else if(out) state="签退中";
            else if(!signed && status<4 && rs.getObject("started")==null && rs.getObject("leaving")==null && now.isBefore(a.getEndTime())) state="等待签到";
            else if(signed && dual(a) && !left && (status==6 || rs.getObject("leaving")!=null)) state="未签退";
            Map<String,Object> row=new HashMap<>();
            for(String key:List.of("activityId","activityName","location","attendanceMode","checkTime","checkoutTime","checkMethod","checkoutMethod"))
                row.put(key,rs.getObject(key));
            a.setStatus(status);
            boolean valid=effective(a,true,signed,left);
            boolean finished=(status==4 || status==6) && !now.isBefore(a.getEndTime());
            row.put("completed",valid);
            row.put("finished",finished && valid);
            row.put("canEvaluate",status==4 && finished && valid);
            row.put("ended",finished);
            row.put("participation",state);
            row.put("scanAction",in?"扫码签到":out?"扫码签退":"");
            return row;
        },args.toArray());
    }

    public Map<String,Object> scan(String token) { return scan(token,null); }

    public Map<String,Object> scan(String token,Long expectedActivityId) {
        if(token==null || !token.matches("[A-Za-z0-9_-]{43}")) throw new BusinessException("二维码格式无效");
        String[] fields=resolve(token).split(":");
        long id=Long.parseLong(fields[0]);
        if(expectedActivityId!=null && expectedActivityId!=id)
            throw new BusinessException("扫描的二维码与当前活动不一致");
        var a=lock(id,false);
        if(a.getStatus()==5) throw new BusinessException("当前活动已取消");
        var s=open(id,Long.parseLong(fields[1]));
        Long uid=SecurityUtils.getUserId();
        var regs=db.queryForList("""
            select r.id from registration r join student st on st.id=r.student_id
            join sys_user u on u.id=st.user_id join global_builtin_assignment ur on ur.user_id=u.id
            join builtin_global_role sr on sr.id=ur.role_id
            where u.id=? and u.status=1 and sr.role_code='STUDENT' and r.activity_id=? and r.status=1 for update
            """,Long.class,uid,id);
        if(regs.size()!=1) {
            Integer cancelled=db.queryForObject("select count(*) from registration r join student st on st.id=r.student_id where st.user_id=? and r.activity_id=? and r.status=0",Integer.class,uid,id);
            throw new BusinessException(cancelled!=null && cancelled>0?"你的报名已取消":"尚未有效报名该活动或学生身份无效");
        }
        long rid=regs.get(0);
        var record=db.queryForList("select checkout_time from attendance where registration_id=? for update",rid);
        boolean out=s.kind==Kind.CHECK_OUT;
        validate(out,!record.isEmpty(),!record.isEmpty() && record.get(0).get("checkout_time")!=null);
        // 排队等锁期间凭证可能过期，写入前再次检查。
        if(!binding(id,s).equals(resolve(token))) throw new BusinessException("二维码与场次不符");
        var now=LocalDateTime.now().withNano(0);
        limit(a,s.kind,now);
        if(now.isBefore(s.start)||!now.isBefore(s.end)) throw new BusinessException("场次已失效");
        if(out) db.update("update attendance set checkout_time=?,checkout_method='QR',checkout_operator_id=?,checkout_session_id=? where registration_id=?",now,uid,s.id,rid);
        else db.update("insert into attendance(check_time,operator_id,check_session_id,registration_id,check_method) values(?,?,?,?,'QR')",now,uid,s.id,rid);
        audit(rid,s.id,"QR_"+s.kind,null);
        return Map.of("activityId",id,"activityName",a.getActivityName(),"type",s.kind,"time",now,
            "participation",participation(a,true,out,now),"needsCheckout",dual(a)&&!out,
            "completed",!dual(a)||out,"message",out?"签退成功":"签到成功");
    }

    public void audit(long rid,Long sid,String action,String reason) {
        if(sid==null && (reason==null || reason.isBlank() || reason.length()>500))
            throw new BusinessException("请填写1至500字的操作原因");
        db.update("insert into attendance_operation(registration_id,session_id,action,operator_id,reason) values(?,?,?,?,?)",
            rid,sid,action,SecurityUtils.getUserId(),reason);
    }

    public void checkout(long id,long rid,String reason,boolean undo) {
        var a=lock(id,true);
        if(!dual(a)||!Set.of(2,3,4).contains(a.getStatus())||LocalDateTime.now().isBefore(a.getEndTime().minusMinutes(30)))
            throw new BusinessException("当前活动不可补签退或撤销签退");
        var regs=db.queryForList("select id from registration where id=? and activity_id=? and status=1 for update",Long.class,rid,id);
        if(regs.isEmpty()) throw new BusinessException("没有对应的有效报名");
        int changed=undo?db.update("update attendance set checkout_time=null,checkout_method=null,checkout_operator_id=null,checkout_session_id=null where registration_id=? and checkout_time is not null",rid)
            :db.update("update attendance set checkout_time=now(),checkout_method='MANUAL',checkout_operator_id=? where registration_id=? and checkout_time is null",SecurityUtils.getUserId(),rid);
        if(changed!=1) throw new BusinessException("请检查签到与签退状态");
        audit(rid,null,undo?"REVOKE_CHECK_OUT":"MANUAL_CHECK_OUT",reason);
    }
}
