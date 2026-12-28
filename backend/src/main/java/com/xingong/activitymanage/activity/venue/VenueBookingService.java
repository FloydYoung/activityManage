package com.xingong.activitymanage.activity.venue;

import com.xingong.activitymanage.activity.application.ApplicationForm;
import com.xingong.activitymanage.activity.application.ApplicationMapper.Header;
import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

import java.time.*;
import java.util.*;
import static com.xingong.activitymanage.activity.venue.VenueModels.*;
import static com.xingong.activitymanage.activity.venue.VenueCatalog.check;

@Service
public class VenueBookingService {
    private final JdbcTemplate sql;
    private final VenueCatalog catalog;
    private final ActivityMapper activities;
    private final ActivityOrganizationService owners;
    private final OrganizationPermissionService permissions;

    public VenueBookingService(JdbcTemplate sql,VenueCatalog catalog,ActivityMapper activities,
                               ActivityOrganizationService owners,OrganizationPermissionService permissions) {
        this.sql=sql;
        this.catalog=catalog;
        this.activities=activities;
        this.owners=owners;
        this.permissions=permissions;
    }

    private static final RowMapper<Booking> BOOKING=(r,i)->new Booking(r.getLong("id"),r.getLong("venue_id"),
            r.getLong("application_id"),r.getObject("activity_id",Long.class),r.getLong("organizer_org_id"),
            r.getLong("creator_id"),r.getInt("participant_count"),r.getInt("revision"),r.getString("booking_status"),
            new Window(r.getTimestamp("start_time").toLocalDateTime(),r.getTimestamp("end_time").toLocalDateTime(),
                    r.getTimestamp("setup_start_time").toLocalDateTime(),r.getTimestamp("cleanup_end_time").toLocalDateTime()));

    private void log(long id,String op,String reason,Long user) {
        check(sql.update("""
            INSERT INTO venue_booking_history(booking_id,operation,reason,operator_id,snapshot)
            SELECT b.id,?,?,?,JSON_OBJECT('venueId',b.venue_id,'venueName',v.name,'campus',c.name,'address',v.address,
             'start',b.start_time,'end',b.end_time,'setup',b.setup_start_time,'cleanup',b.cleanup_end_time,
             'status',b.booking_status,'participants',b.participant_count,'activityId',b.activity_id,'revision',b.revision)
            FROM venue_booking b JOIN venue v ON v.id=b.venue_id JOIN campus c ON c.id=v.campus_id WHERE b.id=?
            """,op,reason.length()>500?reason.substring(0,500):reason,user,id)==1,"预约历史保存失败");
    }

    static String location(List<String> labels) {
        String value=String.join("；",labels);
        check(!value.isBlank() && value.length()<=200,"确认场地的名称与地址合计须在200字以内");
        return value;
    }

    // 调用方先锁申请或活动；所有写路径再按主键顺序锁场地，最后锁定读占用记录。
    @Transactional(propagation=Propagation.MANDATORY)
    public void confirm(Header h,ApplicationForm f) {
        if(f.venues().isEmpty()) return;
        var ids=f.venues().stream().map(Need::venueId).toList();
        check(new HashSet<>(ids).size()==ids.size(),"不可重复申请同一场地");
        catalog.lock(ids);
        List<String> labels=new ArrayList<>();
        for(Need n:f.venues()) {
            Window w=Window.of(f.startTime(),f.endTime(),n.setupMinutes(),n.cleanupMinutes());
            check(w.end().isAfter(LocalDateTime.now()),"活动已结束，请调整立项时间");
            labels.add(catalog.require(n.venueId(),n.campusId(),w,f.participants(),0));
        }
        location(labels);
        for(Need n:f.venues()) {
            Window w=Window.of(f.startTime(),f.endTime(),n.setupMinutes(),n.cleanupMinutes());
            String no="VB"+UUID.randomUUID().toString().replace("-","");
            sql.update("""
                INSERT INTO venue_booking(booking_no,venue_id,application_id,application_version,organizer_org_id,creator_id,
                start_time,end_time,setup_start_time,cleanup_end_time,participant_count,usage_note,booking_status)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?,'PENDING')
                """,no,n.venueId(),h.id,h.revision,h.hostOrganizationId,h.creatorId,w.start(),w.end(),w.setup(),w.cleanup(),f.participants(),n.note());
            long id=sql.queryForObject("SELECT id FROM venue_booking WHERE booking_no=?",Long.class,no);
            log(id,"CREATE","立项终审创建",SecurityUtils.getUserId());
            sql.update("UPDATE venue_booking SET booking_status='CONFIRMED',confirmation_time=NOW() WHERE id=?",id);
            log(id,"CONFIRM","立项终审确认",SecurityUtils.getUserId());
        }
    }

    private List<Booking> forApp(long app) {
        return sql.query("SELECT * FROM venue_booking WHERE application_id=? ORDER BY id",BOOKING,app);
    }

    private List<Booking> forActivity(long activity) {
        return sql.query("SELECT * FROM venue_booking WHERE activity_id=? ORDER BY id",BOOKING,activity);
    }

    private List<Booking> active(List<Booking> rows) {
        return rows.stream().filter(b->"CONFIRMED".equals(b.status())).toList();
    }

    private void lock(List<Booking> rows,Long extra) {
        List<Long> ids=new ArrayList<>();
        rows.forEach(b->ids.add(b.venue()));
        if(extra!=null) ids.add(extra);
        catalog.lock(ids);
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public String prepare(Header h,ApplicationForm form) {
        if(form.venues().isEmpty()) return form.location();
        var rows=active(forApp(h.id));
        check(rows.size()==form.venues().size(),"场地预约缺失或已取消，请恢复预约后再生成草稿");
        lock(rows,null);
        return location(rows.stream().map(b->{
            check(b.activity()==null && covers(b.window(),form.startTime(),form.endTime())
                    && b.window().end().isAfter(LocalDateTime.now()),"预约已失效或未覆盖活动时间");
            return catalog.require(b.venue(),null,b.window(),form.participants(),b.id());
        }).toList());
    }

    static boolean covers(Window w,LocalDateTime start,LocalDateTime end) {
        return !w.start().isAfter(start.withSecond(0).withNano(0)) && !w.end().isBefore(end.withSecond(0).withNano(0));
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void link(long app,long activity,int count) {
        if(count==0) return;
        check(sql.update("UPDATE venue_booking SET activity_id=?,revision=revision+1 WHERE application_id=? AND activity_id IS NULL AND booking_status='CONFIRMED'",activity,app)==count,
                "场地预约已变化，请刷新");
        for(Booking b:forActivity(activity)) log(b.id(),"LINK","关联正式活动草稿",SecurityUtils.getUserId());
    }

    private boolean allowed(long org,long creator,Activity a) {
        var range=permissions.dataRange();
        return switch(range.scope()) {
            case GLOBAL -> false;
            case CURRENT_ORGANIZATION,ORGANIZATION_AND_DESCENDANTS -> range.organizationIds().contains(org);
            case SELF -> a!=null ? owners.isAuthorizedOwner(a) :
                    Objects.equals(creator,SecurityUtils.getUserId()) && SecurityUtils.hasRole("ACTIVITY_OWNER")
                    && permissions.hasCurrentRole("ACTIVITY_OWNER") && Objects.equals(range.currentOrganizationId(),org);
        };
    }

    private void authorize(Booking b,Activity a) {
        if(!allowed(b.org(),b.creator(),a)) throw new BusinessException(403,"没有该预约的管理权限");
    }

    private void close(Booking b,boolean complete,String reason,Long operator) {
        String status=complete?"COMPLETED":"CANCELLED";
        check(sql.update("UPDATE venue_booking SET booking_status=?,"+(complete?"finish_time":"cancel_time")+
                "=NOW(),revision=revision+1 WHERE id=? AND revision=? AND booking_status='CONFIRMED'",status,b.id(),b.revision())==1,"预约已变化");
        log(b.id(),complete?"COMPLETE":"CANCEL",reason,operator);
    }

    private void adjust(Booking b,long venue,Window w,int count,String reason) {
        catalog.require(venue,null,w,count,b.id());
        check(sql.update("""
            UPDATE venue_booking SET venue_id=?,start_time=?,end_time=?,setup_start_time=?,cleanup_end_time=?,
            participant_count=?,revision=revision+1,confirmation_time=IF(booking_status='CANCELLED',NOW(),confirmation_time),booking_status='CONFIRMED',cancel_time=NULL
            WHERE id=? AND revision=? AND booking_status IN ('CONFIRMED','CANCELLED')
            """,venue,w.start(),w.end(),w.setup(),w.cleanup(),count,b.id(),b.revision())==1,"预约已变化");
        log(b.id(),venue!=b.venue()?"MOVE":"CANCELLED".equals(b.status())?"RESTORE":"ADJUST",reason,SecurityUtils.getUserId());
    }

    private List<Booking> byId(long id) {
        var list=sql.query("SELECT * FROM venue_booking WHERE id=?",BOOKING,id);
        check(!list.isEmpty(),"预约不存在");
        return list;
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void change(long id,Change c) {
        if(permissions.hasCurrentRole("ADMIN") && !VenueCatalog.canMaintain())
            throw new BusinessException(403,"当前组织仅可查看预约");
        Booking initial=byId(id).get(0);
        var app=sql.queryForMap("SELECT activity_id,estimated_start_time,estimated_end_time FROM activity_application WHERE id=? FOR UPDATE",initial.app());
        Long aid=(Long)app.get("activity_id");
        Activity a=aid==null?null:activities.selectByIdForUpdate(aid);
        var rows=forApp(initial.app());
        Booking b=rows.stream().filter(r->r.id()==id).findFirst().orElseThrow();
        authorize(b,a);
        check(c.revision()==b.revision(),"预约已变化，请刷新");
        check(a==null || Set.of(ActivityStatus.DRAFT,ActivityStatus.PUBLISHED,ActivityStatus.IN_PROGRESS).contains(a.getStatus()),
                "当前活动状态不允许调整预约");
        check(a==null || a.getStatus()==ActivityStatus.DRAFT || "COMPLETE".equals(c.operation()),"正式活动请提交活动变更申请");
        boolean adjust="ADJUST".equals(c.operation());
        check("CONFIRMED".equals(b.status()) || (adjust && "CANCELLED".equals(b.status())),"当前预约不可修改");
        lock(rows,adjust?c.venueId():null);
        if(adjust) {
            check(c.venueId()!=null,"请选择场地");
            Window w=Window.of(c.start(),c.end(),c.setupMinutes(),c.cleanupMinutes());
            LocalDateTime start=a==null?date(app.get("estimated_start_time")):a.getStartTime();
            LocalDateTime end=a==null?date(app.get("estimated_end_time")):a.getEndTime();
            check(covers(w,start,end) && end.isAfter(LocalDateTime.now()),"预约须覆盖活动起止时间，活动改期请通过活动管理操作");
            check(active(rows).stream().noneMatch(x->x.id()!=id && x.venue()==c.venueId()),"同一活动不可重复预约同一场地");
            adjust(b,c.venueId(),w,a==null?b.count():a.getMaxParticipants(),c.reason());
        } else {
            boolean complete="COMPLETE".equals(c.operation());
            if(complete) check(a!=null && !LocalDateTime.now().isBefore(a.getStartTime()),"活动尚未开始，不能提前结束使用");
            else check(a==null || a.getStatus()==ActivityStatus.DRAFT || active(rows).size()>1,
                    "已发布活动的最后一个场地请改用更换场地或取消活动");
            close(b,complete,c.reason(),SecurityUtils.getUserId());
        }
        if(!"COMPLETE".equals(c.operation())) {
            var current=active(forApp(b.app()));
            String text=current.isEmpty()?"场地待恢复":location(current.stream().map(x->catalog.label(catalog.room(x.venue()))).toList());
            if(a!=null) activities.updateLocation(aid,text);
        }
    }

    private static LocalDateTime date(Object value) {
        return value instanceof java.sql.Timestamp ts ? ts.toLocalDateTime() : (LocalDateTime)value;
    }

    // 正式活动统一由原活动服务持有活动行锁；改期时按原布置和撤场时长平移占用边界。
    @Transactional(propagation=Propagation.MANDATORY)
    public String amend(Activity a,LocalDateTime start,LocalDateTime end,int count,String place,List<Long> venues,String reason,boolean apply){
        var rows=active(forActivity(a.getId()));
        check(rows.size()==venues.size() && new HashSet<>(venues).size()==venues.size(),"预约数量已变或存在重复场地");
        if(rows.isEmpty())return place;
        var ids=new ArrayList<>(venues);
        rows.forEach(b->ids.add(b.venue()));
        catalog.lock(ids);
        for(int i=0;i<rows.size();i++){
            var b=rows.get(i);
            var w=b.window();
            var next=new Window(start,end,start.minus(Duration.between(w.setup(),w.start())),
                    end.plus(Duration.between(w.end(),w.cleanup())));
            long room=venues.get(i);
            if(room==b.venue() && start.equals(a.getStartTime()) && end.equals(a.getEndTime()))next=w;
            if(apply && (room!=b.venue() || !w.equals(next) || count!=b.count()))adjust(b,room,next,count,reason);
            else catalog.require(room,null,next,count,b.id());
        }
        return location(venues.stream().map(id->catalog.label(catalog.room(id))).toList());
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void sync(Activity a,LocalDateTime start,LocalDateTime end,int count,String location,String reason) {
        var rows=forActivity(a.getId());
        if(rows.isEmpty()) return;
        check(Objects.equals(location,a.getLocation()),"关联场地请通过场地预约更换，不能直接改写地点");
        var current=active(rows);
        check(!current.isEmpty(),"请先恢复场地预约");
        lock(current,null);
        for(Booking b:current) {
            Window old=b.window();
            Window next=new Window(start,end,start.minus(Duration.between(old.setup(),old.start())),
                    end.plus(Duration.between(old.end(),old.cleanup())));
            if(!start.equals(a.getStartTime()) || !end.equals(a.getEndTime()) || count!=b.count())
                adjust(b,b.venue(),next,count,reason);
            else catalog.require(b.venue(),null,old,count,b.id());
        }
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void cancelActivity(long id,String reason) {
        var rows=active(forActivity(id));
        lock(rows,null);
        for(Booking b:rows) close(b,false,reason,SecurityUtils.getUserId());
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void expire(long id) {
        Booking b=byId(id).get(0);
        sql.queryForList("SELECT id FROM activity_application WHERE id=? FOR UPDATE",b.app());
        if(b.activity()!=null) activities.selectByIdForUpdate(b.activity());
        catalog.lock(List.of(b.venue()));
        if(sql.update("UPDATE venue_booking SET booking_status='COMPLETED',finish_time=cleanup_end_time,revision=revision+1 WHERE id=? AND revision=? AND booking_status='CONFIRMED' AND cleanup_end_time<=NOW()",id,b.revision())==1)
            log(id,"COMPLETE","撤场时间到达",null);
    }

    public List<Map<String,Object>> history(long id) {
        Booking b=byId(id).get(0);
        authorize(b,b.activity()==null?null:activities.selectById(b.activity()));
        return sql.queryForList("""
            SELECT h.operation,COALESCE(u.real_name,u.username,'系统') operatorName,h.create_time created,h.reason,
              CAST(h.snapshot AS CHAR CHARACTER SET utf8mb4) snapshot
            FROM venue_booking_history h LEFT JOIN sys_user u ON u.id=h.operator_id
            WHERE h.booking_id=? ORDER BY h.id DESC
            """,id);
    }

    public List<Map<String,Object>> calendar(LocalDate start,LocalDate end) {
        check(start.isBefore(end) && !end.isAfter(start.plusDays(62)),"查询范围限62天");
        var range=permissions.dataRange();
        List<Map<String,Object>> result=new ArrayList<>();
        sql.query("""
            SELECT b.*,COALESCE(a.activity_name,p.title) title,o.org_name,COALESCE(u.real_name,u.username) person,
                   COALESCE(a.creator_id,b.creator_id) owner_id,
                   EXISTS(SELECT 1 FROM activity_organization l WHERE l.activity_id=b.activity_id AND l.organization_id=?) linked
            FROM venue_booking b JOIN activity_application p ON p.id=b.application_id
            LEFT JOIN activity a ON a.id=b.activity_id JOIN organization o ON o.id=b.organizer_org_id
            JOIN sys_user u ON u.id=COALESCE(a.creator_id,b.creator_id)
            WHERE b.setup_start_time<? AND b.cleanup_end_time>=DATE_ADD(?,INTERVAL 1 MINUTE) ORDER BY b.setup_start_time
            """,rs->{
                Booking b=BOOKING.mapRow(rs,0);
                boolean visible=switch(range.scope()) {
                    case GLOBAL -> false;
                    case CURRENT_ORGANIZATION,ORGANIZATION_AND_DESCENDANTS -> range.organizationIds().contains(b.org());
                    case SELF -> SecurityUtils.hasRole("ACTIVITY_OWNER") && rs.getLong("owner_id")==range.userId()
                            && permissions.hasCurrentRole("ACTIVITY_OWNER")
                            && (b.activity()==null ? Objects.equals(b.org(),range.currentOrganizationId()) : rs.getBoolean("linked"));
                };
                if(!visible && !"CONFIRMED".equals(b.status())) return;
                Map<String,Object> event=new LinkedHashMap<>();
                event.put("venueId",b.venue());
                event.put("start",b.window().setup());
                event.put("end",b.window().cleanup());
                event.put("status",b.status());
                if(visible) {
                    event.put("id",b.id());
                    event.put("revision",b.revision());
                    event.put("activityId",b.activity());
                    event.put("window",b.window());
                    event.put("title",rs.getString("title"));
                    event.put("person",rs.getString("person"));
                    event.put("organization",rs.getString("org_name"));
                    event.put("count",b.count());
                    event.put("note",rs.getString("usage_note"));
                    event.put("finished",rs.getObject("finish_time",LocalDateTime.class));
                    event.put("manageable",range.scope()==com.xingong.activitymanage.system.vo.OrganizationContext.Scope.SELF ? allowed(b.org(),b.creator(),b.activity()==null?null:activities.selectById(b.activity())) : VenueCatalog.canMaintain());
                }
                result.add(event);
            },range.currentOrganizationId(),end,start);
        sql.query("SELECT * FROM venue_block WHERE released_at IS NULL AND start_time<? AND end_time>=DATE_ADD(?,INTERVAL 1 MINUTE)",rs->{
            Map<String,Object> event=new LinkedHashMap<>();
            event.put("venueId",rs.getLong("venue_id"));
            event.put("start",rs.getObject("start_time",LocalDateTime.class));
            event.put("end",rs.getObject("end_time",LocalDateTime.class));
            event.put("status",rs.getString("block_type"));
            if(VenueCatalog.canMaintain()) {
                event.put("blockId",rs.getLong("id"));
                event.put("note",rs.getString("reason"));
            }
            result.add(event);
        },end,start);
        return result;
    }
}
