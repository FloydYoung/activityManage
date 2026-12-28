package com.xingong.activitymanage.activity.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.time.*;
import java.util.*;

@Service
public class PreparationService {
    public enum State { TODO, DOING, DONE }
    public enum Action { ADD, EDIT, REMOVE, CONFIRM, REOPEN }
    public record Fields(@NotBlank @Size(max=100) String title, @NotNull State state,
                         @Size(max=80) String assignee, LocalDate due, @Size(max=500) String note) {}
    public record Item(UUID id,Fields fields) {}
    public record Command(@PositiveOrZero int revision,@NotNull Action action,UUID id,@Valid Fields fields) {}
    public record Summary(boolean recorded,int completed,int total,int percent,LocalDateTime confirmedAt) {}
    public record Checklist(int revision,List<Item> items,Summary progress,boolean writable) {}

    private final ActivityMapper activities;
    private final ActivityOrganizationService access;
    private final JdbcTemplate db;
    private final ObjectMapper json;

    public PreparationService(ActivityMapper activities,ActivityOrganizationService access,JdbcTemplate db,ObjectMapper json){
        this.activities=activities;
        this.access=access;
        this.db=db;
        this.json=json;
    }

    private boolean owner(Activity a){
        return "OWNER".equals(SecurityUtils.getLoginUser().activeWorkspace) && access.isAuthorizedOwner(a);
    }

    private boolean visible(Activity a){
        if(a==null || SecurityUtils.hasRole("STUDENT") || SecurityUtils.getLoginUser()==null) return false;
        String workspace=SecurityUtils.getLoginUser().activeWorkspace;
        return owner(a) || (workspace!=null && Set.of("SCHOOL","COLLEGE","DEPARTMENT","FUNCTIONAL_DEPARTMENT").contains(workspace)
                && access.isOrganizationAdmin(a));
    }

    private boolean editable(Activity a){
        return "OWNER".equals(SecurityUtils.getLoginUser().activeWorkspace) && a.getStatus()==ActivityStatus.PUBLISHED && a.getStartTime()!=null
                && LocalDateTime.now().isBefore(a.getStartTime());
    }

    private static Summary summarize(int revision,List<Item> items,LocalDateTime confirmed){
        int done=(int)items.stream().filter(i->i.fields().state()==State.DONE).count();
        return new Summary(revision>0,done,items.size(),items.isEmpty()?0:done*100/items.size(),confirmed);
    }

    private Checklist load(long id,boolean writable){
        var rows=db.query("SELECT revision,items,confirmed_at FROM activity_preparation WHERE activity_id=?",(rs,n)->{
            try{
                var items=List.of(json.readValue(rs.getString("items"),Item[].class));
                int revision=rs.getInt("revision");
                return new Checklist(revision,items,summarize(revision,items,rs.getObject("confirmed_at",LocalDateTime.class)),writable);
            }catch(JsonProcessingException ex){throw new IllegalStateException("筹备记录读取失败",ex);}
        },id);
        return rows.isEmpty()?new Checklist(0,List.of(),summarize(0,List.of(),null),writable):rows.get(0);
    }

    public Summary summary(Activity a){
        return visible(a) && a.getStatus()>=ActivityStatus.PUBLISHED ? load(a.getId(),false).progress():null;
    }

    public Checklist get(long id){
        Activity a=activities.selectById(id);
        if(!visible(a)) throw new BusinessException(403,"无权查看该活动的筹备清单");
        if(a.getStatus()<ActivityStatus.PUBLISHED) throw new BusinessException("活动发布后才能查看筹备清单");
        return load(id,editable(a));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Checklist change(long id,Command cmd){
        Activity a=activities.selectByIdForUpdate(id);
        if(!visible(a) || !"OWNER".equals(SecurityUtils.getLoginUser().activeWorkspace)) throw new BusinessException(403,"仅当前活动的授权负责人可以维护筹备事项");
        if(!editable(a)) throw new BusinessException("仅已发布且尚未开始的活动可修改筹备清单");
        var old=load(id,true);
        if(old.revision()!=cmd.revision()) throw new BusinessException("筹备清单已更新，请刷新后重试");
        var items=new ArrayList<>(old.items());
        boolean confirmed=old.progress().confirmedAt()!=null;
        if(confirmed!=(cmd.action()==Action.REOPEN)) throw new BusinessException("请检查清单确认状态，已确认的清单需先重新打开");
        switch(cmd.action()){
            case ADD,EDIT -> {
                if(cmd.fields()==null) throw new BusinessException("请填写筹备事项");
                if(cmd.action()==Action.ADD) items.add(new Item(UUID.randomUUID(),cmd.fields()));
                else items.set(index(items,cmd.id()),new Item(cmd.id(),cmd.fields()));
            }
            case REMOVE -> items.remove(index(items,cmd.id()));
            case CONFIRM -> {
                if(items.isEmpty() || items.size()!=old.progress().completed())
                    throw new BusinessException("请先完成清单内的全部事项");
            }
            case REOPEN -> { }
        }
        String payload;
        try{payload=json.writeValueAsString(items);}
        catch(JsonProcessingException ex){throw new IllegalStateException("筹备记录保存失败",ex);}
        Long user=SecurityUtils.getUserId();
        int count=old.revision()==0
                ? db.update("INSERT INTO activity_preparation(activity_id,revision,items,updated_by) VALUES(?,1,?,?)",id,payload,user)
                : db.update("""
                    UPDATE activity_preparation SET items=?,revision=revision+1,confirmed_at=IF(?,NOW(),NULL),updated_by=?
                    WHERE activity_id=? AND revision=?
                    """,payload,cmd.action()==Action.CONFIRM,user,id,old.revision());
        if(count!=1) throw new BusinessException("筹备清单保存失败，请刷新后重试");
        return load(id,true);
    }

    private static int index(List<Item> items,UUID id){
        for(int i=0;i<items.size();i++) if(items.get(i).id().equals(id)) return i;
        throw new BusinessException("当前清单中不存在该事项");
    }
}
