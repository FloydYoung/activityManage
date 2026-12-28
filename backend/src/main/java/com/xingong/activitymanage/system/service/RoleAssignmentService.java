package com.xingong.activitymanage.system.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.dto.AssignRoleDTO;
import com.xingong.activitymanage.system.dto.RoleAssignmentQuery;
import com.xingong.activitymanage.system.dto.RoleAssignmentRequest;
import com.xingong.activitymanage.system.mapper.RoleAssignmentMapper;
import com.xingong.activitymanage.system.mapper.UserOrganizationMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class RoleAssignmentService {
    private final RoleDirectory directory;
    private final UserService users;
    private final UserOrganizationService organizations;
    private final UserOrganizationMapper members;
    private final RoleAssignmentMapper mapper;
    private final JdbcTemplate db;
    private final ObjectMapper json;

    public RoleAssignmentService(RoleDirectory directory, UserService users, UserOrganizationService organizations,
                                 UserOrganizationMapper members, RoleAssignmentMapper mapper, JdbcTemplate db, ObjectMapper json) {
        this.directory = directory;
        this.users = users;
        this.organizations = organizations;
        this.members = members;
        this.mapper = mapper;
        this.db = db;
        this.json = json;
    }

    public enum Page { USERS, ASSIGNMENTS, HISTORY }
    public Map<String,Object> page(RoleAssignmentQuery q, Page page) {
        return query(q,page,directory.actor());
    }

    public Map<String,Object> mine(RoleAssignmentQuery q) {
        var login = SecurityUtils.getLoginUser();
        if (login == null || login.miniSession || login.activeWorkspace == null || SecurityUtils.hasRole("STUDENT"))
            throw new BusinessException(403,"请使用有效的管理端工作空间");
        long uid = login.getUserId();
        if (db.queryForObject("SELECT COUNT(*) FROM sys_user WHERE id=? AND status=1", Integer.class,uid)!=1)
            throw new BusinessException(403,"账号已停用或不存在");
        return query(q.onlyUser(uid),Page.ASSIGNMENTS,uid);
    }

    private Map<String,Object> query(RoleAssignmentQuery q,Page page,long actor) {
        long total = mapper.count(q,actor,page.name());
        var rows = mapper.rows(q,actor,page.name(),q.limit(),q.offset());
        return Map.of("total",total,"rows",rows);
    }

    public Map<String,Object> impact(long id) {
        directory.actor();
        return mapper.impact(id);
    }

    private record Role(long id, Long baseId, String scope, String name, String code, String types,
                        String maximum, boolean available) {}
    private record Membership(long id, String type) {}
    private record Period(LocalDateTime start, LocalDateTime end) {}

    private Role lockRole(long id) {
        var rows = db.query("""
                SELECT id,base_id,scope,name,code,types,max_data_scope,enabled,deleted FROM role_directory
                WHERE id=? FOR UPDATE
                """, (r,n) -> new Role(id,r.getObject("base_id",Long.class),r.getString("scope"),
                r.getString("name"),r.getString("code"),r.getString("types"),r.getString("max_data_scope"),
                r.getInt("enabled")==1 && r.getInt("deleted")==0), id);
        if (rows.isEmpty()) throw new BusinessException("角色目录不存在，请刷新");
        return rows.get(0);
    }

    private Membership lockSubject(long id, Long orgId, long actor) {
        if (actor == id) throw new BusinessException("不能给当前登录账号自行授权");
        var rows = db.queryForList("SELECT status FROM sys_user WHERE id=? FOR UPDATE",Integer.class,id);
        if (rows.isEmpty() || rows.get(0)!=1) throw new BusinessException("用户 "+id+" 不存在或已停用");
        if (members.isStudent(id)) throw new BusinessException("用户 "+id+" 属于学生账号，请通过学籍维护学生身份");
        if (orgId==null) return null;
        var active = db.query("""
                SELECT m.id,o.org_type FROM sys_user_organization m JOIN organization o ON o.id=m.organization_id
                WHERE m.user_id=? AND o.id=? AND m.status=1 AND o.status=1 FOR SHARE
                """,(r,n) -> new Membership(r.getLong(1),r.getString(2)),id,orgId);
        if (active.isEmpty()) throw new BusinessException("用户 "+id+" 在该组织没有有效归属，或组织已停用");
        return active.get(0);
    }

    private void checkScope(Role role, Membership membership, String scope) {
        if (!role.available()) throw new BusinessException("角色已停用或删除，无法授权");
        if (role.scope().equals("GLOBAL") != (membership==null))
            throw new BusinessException("授权组织与角色作用域不一致");
        if (membership!=null && !Arrays.asList(role.types().split(",")).contains(membership.type()))
            throw new BusinessException("该角色不适用于所选组织类型");
        if (membership==null || role.baseId()!=null) {
            if(scope!=null) throw new BusinessException("系统或内置角色不可另行指定数据范围");
        } else if (!AssignmentScope.allows(role.maximum(),scope,membership.type())) {
            throw new BusinessException("数据范围不符合角色上限或授权组织边界");
        }
    }

    private Period period(LocalDateTime start,LocalDateTime end) {
        var now = db.queryForObject("SELECT NOW()",LocalDateTime.class);
        if (start==null) start=now.truncatedTo(ChronoUnit.MINUTES);
        if (!start.equals(start.truncatedTo(ChronoUnit.MINUTES)) ||
            end!=null && !end.equals(end.truncatedTo(ChronoUnit.MINUTES)))
            throw new BusinessException("授权时间请精确到分钟");
        if (end!=null && (!end.isAfter(now) || !end.isAfter(start)))
            throw new BusinessException("到期时间必须晚于当前时间及授权开始时间");
        return new Period(start,end);
    }

    // 写入同一目录角色前统一加锁。按 [start,end) 检测交叠，暂停中的授权也保留其时间段。
    private void checkOverlap(long role,long uid,Long org,Period term,long exclude) {
        if (db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM custom_assignment
                WHERE directory_id=? AND user_id=? AND org_key=IFNULL(?,0) AND id<>? AND revoked_at IS NULL
                AND (ends_at IS NULL OR ends_at>?) AND (? IS NULL OR starts_at<?))
                """,Integer.class,role,uid,org,exclude,term.start(),term.end(),term.end())!=0)
            throw new BusinessException("用户 "+uid+" 已有该角色授权或有效期重叠，请先调整原授权");
    }

    private static String note(String value) {
        String result=value==null?"":value.strip();
        if (result.length()>200) throw new BusinessException("授权备注不能超过200字");
        return result;
    }

    @Transactional(isolation=Isolation.READ_COMMITTED,rollbackFor=Exception.class)
    public int grant(RoleAssignmentRequest f) {
        long actor=directory.actor();
        var ids=new TreeSet<>(f.directoryIds());
        var people=new TreeSet<>(f.userIds());
        int count=ids.size()*people.size();
        if (ids.size()!=f.directoryIds().size() || people.size()!=f.userIds().size() || count==0 || count>200)
            throw new BusinessException("请勿重复选择用户或角色，每批最多200条授权");
        Long org=f.organizationId();
        if (!Set.of("GLOBAL","ORGANIZATION").contains(f.scope()) || "ORGANIZATION".equals(f.scope())!=(org!=null))
            throw new BusinessException("请核对授权作用域和组织");
        List<Role> roles=ids.stream().map(this::lockRole).toList();
        boolean builtin=roles.get(0).baseId()!=null;
        for (Role r:roles) {
            if (!r.scope().equals(f.scope()) || (r.baseId()!=null)!=builtin)
                throw new BusinessException("请按同一作用域、同一来源分批授权");
            if (!r.available()) throw new BusinessException("角色已停用或删除");
        }
        if (builtin && (f.startsAt()!=null || org==null && f.endsAt()!=null))
            throw new BusinessException("内置角色立即生效，系统内置角色不支持定时失效");
        var term=period(f.startsAt(),f.endsAt());
        String remark=note(f.remark());
        var subjects=new LinkedHashMap<Long,Membership>();
        for(long uid:people) {
            Membership member=lockSubject(uid,org,actor);
            for(Role r:roles) {
                checkScope(r,member,f.dataScope());
                if(!builtin) checkOverlap(r.id(),uid,org,term,0);
            }
            subjects.put(uid,member);
        }
        for(long uid:people) {
            if (builtin && org==null) {
                addGlobal(uid,roles,remark);
                continue;
            }
            for(Role r:roles) {
                if (builtin) {
                    organizations.grant(uid,org,r.baseId(),term.end(),remark);
                    continue;
                }
                var member=subjects.get(uid);
                db.update("""
                    INSERT INTO role_assignment(kind,directory_id,user_id,organization_id,membership_id,data_scope,
                        starts_at,ends_at,remark,operator_id) VALUES(?,?,?,?,?,?,?,?,?,?)
                    """,org==null?"CUSTOM_GLOBAL":"CUSTOM_ORG",r.id(),uid,org,member==null?null:member.id(),f.dataScope(),term.start(),term.end(),remark,actor);
                long id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
                record(id,actor,r,count>1?"BATCH_GRANT":"GRANT",null,remark);
            }
        }
        return count;
    }

    private void addGlobal(long uid,List<Role> roles,String remark) {
        var existing=users.getRoles(uid).stream().map(r->r.getId()).toList();
        var desired=new ArrayList<>(existing);
        for(var r:roles) {
            if ("STUDENT".equals(r.code())) throw new BusinessException("学生请通过学籍及学生账号管理维护");
            if (existing.contains(r.baseId())) throw new BusinessException("用户 "+uid+" 已有该内置角色");
            desired.add(r.baseId());
        }
        var dto=new AssignRoleDTO();
        dto.setPreviousRoleIds(existing);
        dto.setRoleIds(desired);
        dto.setRemark(remark);
        users.assignRoles(uid,dto);
    }

    private record Grant(long userId,Long organizationId,Long membershipId,String dataScope,LocalDateTime startsAt,
                         LocalDateTime endsAt,int enabled,LocalDateTime revokedAt,String remark,int version) {}

    private Grant read(long id) {
        return db.queryForObject("""
            SELECT user_id,organization_id,membership_id,data_scope,starts_at,ends_at,enabled,revoked_at,remark,version
            FROM custom_assignment WHERE id=? FOR UPDATE
            """,(r,n)->new Grant(r.getLong(1),r.getObject(2,Long.class),r.getObject(3,Long.class),r.getString(4),
                r.getObject(5,LocalDateTime.class),r.getObject(6,LocalDateTime.class),r.getInt(7),
                r.getObject(8,LocalDateTime.class),r.getString(9),r.getInt(10)),id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED,rollbackFor=Exception.class)
    public boolean change(long id, RoleAssignmentRequest.Change change) {
        long actor=directory.actor();
        var directories=db.queryForList("SELECT directory_id FROM custom_assignment WHERE id=?",Long.class,id);
        if (directories.isEmpty()) throw new BusinessException(404,"自定义角色授权不存在");
        Role role=lockRole(directories.get(0));
        Grant old=read(id);
        if (role.baseId()!=null || old.revokedAt()!=null) throw new BusinessException("非自定义授权或已撤销，不能修改");
        if (!Objects.equals(old.version(),change.version())) throw new BusinessException(409,"授权已变化，请刷新后再操作");
        String action=change.operation();
        String remark=note(change.remark());
        int enabled=old.enabled();
        Period term=new Period(old.startsAt(),old.endsAt());
        String range=old.dataScope();
        String description=old.remark();
        switch (action) {
            case "REVOKE" -> enabled=0;
            case "DISABLE" -> {
                if (enabled==0) return false;
                enabled=0;
            }
            case "EDIT","RESTORE" -> {
                if ("RESTORE".equals(action) && enabled==1) return false;
                Membership member=lockSubject(old.userId(),old.organizationId(),actor);
                if (member!=null && !Objects.equals(member.id(),old.membershipId()))
                    throw new BusinessException("原组织归属已解除，请撤销后重新授权");
                if ("EDIT".equals(action)) {
                    range=change.dataScope();
                    term=period(change.startsAt(),change.endsAt());
                    description=remark;
                    if (Objects.equals(term.start(),old.startsAt()) && Objects.equals(term.end(),old.endsAt()) &&
                        Objects.equals(range,old.dataScope()) && description.equals(old.remark())) return false;
                } else {
                    period(old.startsAt(),old.endsAt());
                    enabled=1;
                }
                checkScope(role,member,range);
                checkOverlap(role.id(),old.userId(),old.organizationId(),term,id);
            }
            default -> throw new BusinessException("无效授权操作");
        }
        if (db.update("""
            UPDATE role_assignment SET data_scope=?,starts_at=?,ends_at=?,remark=?,enabled=?,
                   revoked_at=IF(?='REVOKE',NOW(),NULL),operator_id=?,updated_at=NOW(),version=version+1
            WHERE id=? AND kind IN ('CUSTOM_GLOBAL','CUSTOM_ORG') AND revoked_at IS NULL AND version=?
            """,range,term.start(),term.end(),description,enabled,action,actor,id,old.version())!=1)
            throw new BusinessException(409,"授权已变化，请刷新");
        record(id,actor,role,action,old,remark);
        return true;
    }

    private void record(long id,long actor,Role role,String operation,Grant before,String note) {
        try {
            mapper.append(new com.xingong.activitymanage.system.mapper.AssignmentAudit.Event(
                    id,null,null,actor,operation,null,null,null,null,null,null,
                    before==null?null:json.writeValueAsString(before),json.writeValueAsString(read(id)),note));
        } catch (JsonProcessingException ex) {
            throw new BusinessException("授权快照生成失败，未保存修改");
        }
    }
}
