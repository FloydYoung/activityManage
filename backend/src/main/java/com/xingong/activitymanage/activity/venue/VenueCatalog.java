package com.xingong.activitymanage.activity.venue;
import com.xingong.activitymanage.common.security.DynamicAccess;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.time.*;
import java.util.*;
import com.xingong.activitymanage.activity.venue.VenueModels.Dictionary;

import static com.xingong.activitymanage.activity.venue.VenueModels.*;

@Service
public class VenueCatalog {
    private final JdbcTemplate sql;
    public VenueCatalog(JdbcTemplate sql) { this.sql=sql; }

    static void check(boolean ok,String reason) {
        if(!ok) throw new BusinessException(reason);
    }
    static boolean canMaintain() {
        var user=SecurityUtils.getLoginUser();
        return user!=null && "SCHOOL".equals(user.activeWorkspace)
                && user.getOrganizationContext()!=null && user.getOrganizationContext().currentRoles().contains("ADMIN");
    }
    private static void resource(String code) {
        if (!DynamicAccess.custom(SecurityUtils.getLoginUser().activeWorkspace)) admin();
        else if(!DynamicAccess.current().has(code)) throw DynamicAccess.denied();
    }
    static void admin() {
        if(!canMaintain()) throw new BusinessException(403,"仅学校组织管理员可维护公共资源");
    }

    private static void authorizeResource(String kind) {
        if (!"type".equals(kind)) admin();
        else if (!SecurityUtils.hasRole("ADMIN")) throw new BusinessException(403,"仅平台管理员可配置场地类型");
    }

    private static String table(String kind) {
        return switch(kind) {
            case "campus" -> "campus";
            case "type" -> "venue_type";
            default -> throw new BusinessException("无效资源类别");
        };
    }

    public Map<String,Object> catalog() {
        return Map.of("campuses",sql.query("SELECT * FROM campus ORDER BY sort_order,id",new DataClassRowMapper<>(Dictionary.class)),
                "types",sql.query("SELECT * FROM venue_type ORDER BY sort_order,id",new DataClassRowMapper<>(Dictionary.class)),
                "rooms",rooms());
    }

    List<Room> rooms() {
        return sql.query("SELECT * FROM venue ORDER BY campus_id,building,name,id",new DataClassRowMapper<>(Room.class));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void dictionary(String kind,Dictionary d) {
        authorizeResource(kind);
        String table=table(kind);
        String set=" SET code=?,name=?,address=?,description=?,status=?,sort_order=?";
        if(d.id()==null) sql.update("INSERT INTO "+table+set,d.code(),d.name(),d.address(),d.description(),d.status(),d.sortOrder());
        else {
            check(!sql.queryForList("SELECT id FROM "+table+" WHERE id=? FOR UPDATE",d.id()).isEmpty(),"字典记录不存在");
            if(d.status()==0) {
                String fk=kind.equals("campus")?"campus_id":"type_id";
                check(sql.queryForList("SELECT id FROM venue WHERE "+fk+"=? AND status='ENABLED' LIMIT 1",d.id()).isEmpty(),
                        "请先停用关联的场地");
            }
            sql.update("UPDATE "+table+set+" WHERE id=?",d.code(),d.name(),d.address(),d.description(),d.status(),d.sortOrder(),d.id());
        }
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void delete(String kind,Long id) {
        authorizeResource(kind);
        String table="room".equals(kind)?"venue":table(kind);
        if("venue".equals(table)) {
            lock(List.of(id));
            check(sql.queryForList("SELECT id FROM venue_booking WHERE venue_id=? LIMIT 1",id).isEmpty()
                    && sql.queryForList("SELECT id FROM venue_block WHERE venue_id=? LIMIT 1",id).isEmpty(),
                    "已有预约或关闭历史，只能停用");
        } else {
            String fk="campus".equals(kind)?"campus_id":"type_id";
            check(sql.queryForList("SELECT id FROM venue WHERE "+fk+"=? LIMIT 1",id).isEmpty(),"已有场地引用，请改为停用");
        }
        check(sql.update("DELETE FROM "+table+" WHERE id=?",id)==1,"记录不存在");
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void save(Room v) {
        if(!DynamicAccess.custom(SecurityUtils.getLoginUser().activeWorkspace)) admin();
        else {
            check(v.openingTime().isBefore(v.closingTime()),"开放时间应早于关闭时间");
            if(v.id()==null) {
                resource("venue:create");
                check("ENABLED".equals(v.status()),"新增场地应为启用状态");
            } else {
                lock(List.of(v.id()));
                Room old=room(v.id());
                if(!old.status().equals(v.status()))resource("venue:disable");
                if(!old.equals(new Room(v.id(),v.campusId(),v.typeId(),v.code(),v.name(),v.building(),v.floor(),
                        v.capacity(),v.address(),v.facilities(),v.description(),v.openingTime(),v.closingTime(),old.status())))
                    resource("venue:update");
            }
        }
        if(v.id()!=null) {
            lock(List.of(v.id()));
            Room old=room(v.id());
            if(!old.equals(v)) {
                check(sql.queryForList("SELECT id FROM venue_booking WHERE venue_id=? AND booking_status IN ('PENDING','CONFIRMED') AND cleanup_end_time>NOW() LIMIT 1 FOR UPDATE",v.id()).isEmpty(),
                        "场地仍有有效预约，请先调整或取消预约");
            }
        }
        if("ENABLED".equals(v.status())) check(enabled(v,true),"校区或分类不可用");
        String fields=" SET campus_id=?,type_id=?,code=?,name=?,building=?,floor=?,capacity=?,address=?,facilities=?,description=?,opening_time=?,closing_time=?,status=?";
        List<Object> args=new ArrayList<>(Arrays.asList(v.campusId(),v.typeId(),v.code(),v.name(),v.building(),v.floor(),
                v.capacity(),v.address(),v.facilities(),v.description(),v.openingTime(),v.closingTime(),v.status()));
        if(v.id()!=null) args.add(v.id());
        sql.update(v.id()==null?"INSERT INTO venue"+fields:"UPDATE venue"+fields+" WHERE id=?",args.toArray());
    }

    void lock(Collection<Long> ids) {
        for(Long id:new TreeSet<>(ids))
            check(!sql.queryForList("SELECT id FROM venue WHERE id=? FOR UPDATE",id).isEmpty(),"场地不存在："+id);
    }

    Room room(long id) {
        var rows=sql.query("SELECT * FROM venue WHERE id=? FOR SHARE",new DataClassRowMapper<>(Room.class),id);
        check(!rows.isEmpty(),"场地不存在："+id);
        return rows.get(0);
    }

    private boolean enabled(Room v,boolean locked) {
        return !sql.queryForList("SELECT c.id FROM campus c JOIN venue_type t ON t.id=? WHERE c.id=? AND c.status=1 AND t.status=1"
                +(locked?" FOR SHARE":""),v.typeId(),v.campusId()).isEmpty();
    }

    String label(Room room) {
        String campus=sql.queryForObject("SELECT name FROM campus WHERE id=?",String.class,room.campusId());
        return campus+" · "+room.name()+"（"+room.address()+"）";
    }

    private static String period(java.sql.ResultSet row,int col) throws java.sql.SQLException {
        var fmt=java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        return row.getTimestamp(col).toLocalDateTime().format(fmt)+" 至 "+row.getTimestamp(col+1).toLocalDateTime().format(fmt);
    }

    private String conflict(long venue,Window w,long exclude,boolean locked) {
        // 锁定读确保即使外层事务已建立一致性快照，也读取最新提交的占用。
        String suffix=" LIMIT 1"+(locked?" FOR UPDATE":"");
        var blocks=sql.query("SELECT start_time,end_time,block_type FROM venue_block FORCE INDEX(idx_block) WHERE venue_id=? AND released_at IS NULL AND start_time<? AND end_time>=DATE_ADD(?,INTERVAL 1 MINUTE)"+suffix,
                (rs,i)->period(rs,1)+" "+switch(rs.getString(3)){
                    case "MAINTENANCE" -> "维修中";
                    case "SCHOOL" -> "学校统一占用";
                    default -> "临时关闭";
                },venue,w.cleanup(),w.setup());
        if(!blocks.isEmpty()) return blocks.get(0);
        var busy=sql.query("SELECT setup_start_time,cleanup_end_time FROM venue_booking FORCE INDEX(idx_occupancy) WHERE venue_id=? AND booking_status IN ('CONFIRMED','PENDING') AND setup_start_time<? AND cleanup_end_time>=DATE_ADD(?,INTERVAL 1 MINUTE) AND id<>?"+suffix,
                (rs,i)->period(rs,1)+" 已预约（含布置及撤场）",venue,w.cleanup(),w.setup(),exclude);
        return busy.isEmpty()?null:busy.get(0);
    }

    static String invalid(Room v,Window w,int count) {
        if(!"ENABLED".equals(v.status())) return "MAINTENANCE".equals(v.status())?"场地维护中":"场地已停用";
        if(count<=0 || v.capacity()<count) return "人数须在1至"+v.capacity()+"之间";
        if(!w.within(v.openingTime(),v.closingTime())) return "超出开放时段 "+v.openingTime()+" 至 "+v.closingTime();
        return null;
    }

    private String reason(Room v,Window w,int count,long exclude,boolean locked) {
        String invalid=invalid(v,w,count);
        if(invalid!=null) return invalid;
        if(!enabled(v,locked)) return "校区或场地类型已停用";
        return conflict(v.id(),w,exclude,locked);
    }

    public record Availability(long venueId,String reason) {}
    public List<Availability> availability(Window w,int count) {
        // 预检只读，批量获取冲突，不对全校所有场地逐一查库或加锁。
        Set<Long> open=new HashSet<>(sql.queryForList("""
            SELECT v.id FROM venue v JOIN campus c ON v.campus_id=c.id
            JOIN venue_type t ON t.id=v.type_id WHERE c.status=1 AND t.status=1
            """,Long.class));
        Map<Long,String> busy=new HashMap<>();
        sql.query("""
            SELECT venue_id,start_time,end_time,block_type FROM venue_block
            WHERE released_at IS NULL AND start_time<? AND end_time>=DATE_ADD(?,INTERVAL 1 MINUTE)
            UNION ALL
            SELECT venue_id,setup_start_time,cleanup_end_time,'BOOKED' FROM venue_booking
            WHERE booking_status IN ('PENDING','CONFIRMED') AND setup_start_time<? AND cleanup_end_time>=DATE_ADD(?,INTERVAL 1 MINUTE)
            ORDER BY start_time
            """,rs->{
                String kind=switch(rs.getString(4)) {
                    case "BOOKED" -> "已预约（含布置及撤场）";
                    case "MAINTENANCE" -> "维修中";
                    case "SCHOOL" -> "学校统一占用";
                    default -> "临时关闭";
                };
                busy.putIfAbsent(rs.getLong(1),period(rs,2)+" "+kind);
            },w.cleanup(),w.setup(),w.cleanup(),w.setup());
        return rooms().stream().map(v->{
            String reason=invalid(v,w,count);
            if(reason==null) reason=open.contains(v.id())?busy.get(v.id()):"校区或场地类型已停用";
            return new Availability(v.id(),reason);
        }).toList();
    }

    String require(long id,Long campus,Window w,int count,long exclude) {
        Room v=room(id);
        check(campus==null || v.campusId().equals(campus),"场地校区已变更，请重新选择");
        String reason=reason(v,w,count,exclude,true);
        check(reason==null,v.name()+" "+w.setup()+" 至 "+w.cleanup()+"："+reason+"，请调整时间或更换场地");
        return label(v);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void block(Block b) {
        resource("venue:block");
        Window w=Window.of(b.start(),b.end(),0,0);
        lock(List.of(b.venueId()));
        String reason=conflict(b.venueId(),w,0,true);
        check(reason==null,room(b.venueId()).name()+"："+reason);
        sql.update("INSERT INTO venue_block(venue_id,start_time,end_time,block_type,reason,creator_id) VALUES(?,?,?,?,?,?)",
                b.venueId(),b.start(),b.end(),b.type(),b.reason(),SecurityUtils.getUserId());
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void release(Long venue,Long id) {
        resource("venue:block");
        lock(List.of(venue));
        check(sql.update("UPDATE venue_block SET released_at=NOW(),released_by=? WHERE id=? AND venue_id=? AND released_at IS NULL",
                SecurityUtils.getUserId(),id,venue)==1,"关闭时段不存在或已解除");
    }
}
