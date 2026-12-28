package com.xingong.activitymanage.system.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class RoleDirectory {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    public RoleDirectory(JdbcTemplate db,ObjectMapper json){this.db=db;this.json=json;}

    Long actor(){
        var login=SecurityUtils.getLoginUser();
        if(login==null || login.miniSession || !"SYSTEM".equals(login.activeWorkspace) || !SecurityUtils.hasRole("ADMIN") || SecurityUtils.hasRole("STUDENT")
            || db.queryForObject("""
            SELECT COUNT(*) FROM global_builtin_assignment g JOIN sys_user u ON u.id=g.user_id
            JOIN builtin_global_role r ON r.id=g.role_id WHERE u.status=1 AND u.id=? AND r.role_code='ADMIN'
            """,Integer.class,SecurityUtils.getUserId())!=1)
            throw new BusinessException(403,"仅平台管理员可管理角色");
        return SecurityUtils.getUserId();
    }

    private static final String LINKS="""
        SELECT d.id directoryId,u.id uid,u.username,u.real_name realName,u.status accountStatus,
        NULL orgId,NULL orgName,NULL orgType,NULL isPrimary,NULL expires,
        (SELECT MAX(h.created) FROM role_assignment_history h WHERE h.kind='GLOBAL' AND h.user_id=u.id AND h.directory_id=d.id AND h.operation='GRANT') granted
        FROM role_directory d JOIN global_builtin_assignment g ON g.role_id=d.id JOIN sys_user u ON u.id=g.user_id
        WHERE d.scope='GLOBAL' AND u.status=1
        UNION ALL
        SELECT d.id,u.id,u.username,u.real_name,u.status,o.id,o.org_name,o.org_type,m.is_primary,g.expires_at,g.create_time
        FROM role_directory d JOIN org_builtin_assignment g ON g.role_id=d.id
        JOIN sys_user u ON u.id=g.user_id AND u.status=1
        JOIN organization o ON o.id=g.organization_id AND o.status=1
        JOIN sys_user_organization m ON m.user_id=u.id AND m.organization_id=o.id AND m.status=1
        WHERE d.scope='ORGANIZATION' AND g.status=1 AND (g.expires_at IS NULL OR g.expires_at>NOW())
        UNION ALL
        SELECT g.directory_id,u.id,u.username,u.real_name,u.status,o.id,o.org_name,o.org_type,m.is_primary,g.ends_at,g.created_at
        FROM custom_role_status g JOIN sys_user u ON u.id=g.user_id
        LEFT JOIN organization o ON o.id=g.organization_id
        LEFT JOIN sys_user_organization m ON m.organization_id=o.id AND m.user_id=u.id
        WHERE g.grant_status IN ('ACTIVE','EXPIRING')
        """;

    public List<Map<String,Object>> list(boolean org){
        actor();
        return db.queryForList("""
            SELECT d.*,d.code roleCode,d.name roleName,d.max_data_scope maxDataScope,
            IF(d.base_id IS NULL,(SELECT COUNT(*) FROM directory_permission p WHERE p.directory_id=d.id),
              (SELECT COUNT(*) FROM function_permission p WHERE FIND_IN_SET(CONCAT(d.scope,':',d.code),p.builtin_roles))) permissionCount,
            IF(d.base_id IS NULL,'CUSTOM','BUILT_IN') source,
            a.username createdBy,b.username updatedBy,COALESCE(t.people,0) users,COALESCE(t.orgs,0) organizations,
            COALESCE(t.grantsCount,0) grantsCount FROM role_directory d
            LEFT JOIN sys_user a ON a.id=d.creator LEFT JOIN sys_user b ON b.id=d.updater
            LEFT JOIN (SELECT directoryId,COUNT(DISTINCT uid) people,COUNT(DISTINCT orgId) orgs,
            COUNT(*) grantsCount FROM (
            """+LINKS+"""
            ) l GROUP BY directoryId) t ON t.directoryId=d.id
            WHERE d.deleted=0 AND d.scope=? ORDER BY d.sort_order,d.id
            """,org?"ORGANIZATION":"GLOBAL");
    }

    public List<Map<String,Object>> users(long id){
        actor();
        return db.queryForList("SELECT l.*,p.org_name primaryName FROM ("+LINKS+"""
            ) l LEFT JOIN sys_user_organization m ON m.user_id=l.uid AND m.is_primary=1 AND m.status=1
            LEFT JOIN organization p ON p.id=m.organization_id WHERE l.directoryId=? ORDER BY l.uid,l.orgId
            """,id);
    }

    public List<Map<String,Object>> history(long id){
        actor();
        return db.queryForList("""
            SELECT h.operation,h.created,u.username,h.before_data,h.after_data FROM role_directory_history h
            JOIN sys_user u ON u.id=h.actor WHERE h.directory_id=? ORDER BY h.id DESC
            """,id);
    }

    public record Form(String scope,String code,String name,String description,String types,
                       Integer sort,Integer enabled,Integer version,String source,Boolean builtIn,String maxDataScope){}
    private static String clean(String s){return s==null?"":s.strip();}

    private Map<String,Object> lock(long id,Integer version){
        var rows=db.queryForList("SELECT * FROM role_directory WHERE id=? AND deleted=0 FOR UPDATE",id);
        if(rows.isEmpty() || !Objects.equals(rows.get(0).get("version"),version))
            throw new BusinessException("角色已变化或已删除，请刷新");
        return rows.get(0);
    }

    // 保留内置编码及已有审批规则的引用保护。
    private void protect(String code,boolean delete){
        var links=db.queryForMap("""
            SELECT (SELECT COUNT(*) FROM global_builtin_assignment g JOIN builtin_global_role r ON r.id=g.role_id WHERE r.role_code=?) people,
            (SELECT COUNT(*) FROM org_builtin_assignment g JOIN builtin_org_role r ON r.id=g.role_id WHERE r.role_code=?) grantsCount
            """,code,code);
        if(delete && links.values().stream().anyMatch(v->((Number)v).longValue()>0))
            throw new BusinessException("仍关联用户 "+links.get("people")+" 人、组织授权 "+links.get("grantsCount")+" 条，请先解除关联");
        if(db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM role_directory WHERE base_id IS NOT NULL AND code=?)
            OR EXISTS(SELECT 1 FROM activity_approval_rule WHERE JSON_SEARCH(definition,'one',REPLACE(?,'_','!_'),'!') IS NOT NULL)
            OR EXISTS(SELECT 1 FROM activity_fund_approval_rule WHERE JSON_SEARCH(definition,'one',REPLACE(?,'_','!_'),'!') IS NOT NULL)
            """,Integer.class,code,code,code)!=0) throw new BusinessException("编码已被授权体系或审批规则引用");
    }

    @Transactional(rollbackFor=Exception.class,isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public long save(Long id,Form f,boolean delete) throws Exception {
        Long operator=actor();
        var old=id==null?null:lock(id,f.version());
        boolean builtin=old!=null && old.get("base_id")!=null;
        String action="新增角色";
        try{
            if(delete){
                if(builtin)throw new BusinessException("内置角色不可删除");
                protect(old.get("code").toString(),true);
                validateLinks(id,null,null);
                db.update("UPDATE role_directory SET deleted=1,enabled=0,version=version+1,updater=?,updated=NOW() WHERE id=?",operator,id);
                action="删除角色";
            }else{
                String code=clean(f.code()), name=clean(f.name()), desc=clean(f.description()), types=clean(f.types());
                if(f.source()!=null || f.builtIn()!=null || name.isBlank() || name.length()>50 || desc.length()>200
                    || !code.matches("[A-Z][A-Z0-9_]{0,49}") || f.sort()==null || f.sort()<0 || f.sort()>99999
                    || f.enabled()==null || (f.enabled()!=0 && f.enabled()!=1))
                    throw new BusinessException("请检查名称、编码、说明、排序和状态，禁止指定角色来源");
                if("ORGANIZATION".equals(f.scope())){
                    var allowed=Set.of("SCHOOL","COLLEGE","DEPARTMENT","FUNCTIONAL_DEPARTMENT");
                    if(types.length()>100 || !allowed.containsAll(Arrays.asList(types.split(",",-1))))
                        throw new BusinessException("请选择适用组织类型");
                }else if(!"GLOBAL".equals(f.scope()) || !types.isEmpty()) throw new BusinessException("作用域错误");
                String maximum=f.maxDataScope()==null ? (old==null?"SELF":(String)old.get("max_data_scope")) : f.maxDataScope();
                if(!AssignmentScope.valid(maximum) || ((builtin || "GLOBAL".equals(f.scope())) && !"SELF".equals(maximum)))
                    throw new BusinessException("仅自定义组织角色可设置最大数据范围");
                if(old==null){
                    if(code.startsWith("ROLE_") || code.startsWith("SCOPE_") || code.matches("SYSTEM|OWNER|FINANCE|ANONYMOUS|SUPER_ADMIN|ROOT|ALL|SCHOOL|COLLEGE|DEPARTMENT|FUNCTIONAL_DEPARTMENT"))
                        throw new BusinessException("保留编码不可使用");
                    protect(code,false);
                    db.update("INSERT INTO role_directory(scope,code,name,description,types,sort_order,enabled,creator,created,max_data_scope) VALUES(?,?,?,?,?,?,?,?,NOW(),?)",
                        f.scope(),code,name,desc,types,f.sort(),f.enabled(),operator,maximum);
                    id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
                }else{
                    if(!code.equals(old.get("code")) || !f.scope().equals(old.get("scope")))throw new BusinessException("编码与作用域不可修改");
                    boolean changeTypes=!types.equals(old.get("types")), toggle=!f.enabled().equals(old.get("enabled"));
                    if(builtin && (changeTypes || toggle))throw new BusinessException("内置角色的状态和组织范围受保护");
                    boolean rangeChange=!maximum.equals(old.get("max_data_scope"));
                    if(changeTypes || toggle)protect(code,false);
                    if(changeTypes || rangeChange) validateLinks(id,types,maximum);
                    action="编辑角色"+(rangeChange?" · 调整数据范围":"")+(changeTypes?" · 修改适用组织类型":"")+(toggle?(f.enabled()==1?" · 启用":" · 停用"):"");
                    db.update("UPDATE role_directory SET name=?,description=?,types=?,sort_order=?,enabled=?,max_data_scope=?,version=version+1,updater=?,updated=NOW() WHERE id=?",
                        name,desc,types,f.sort(),f.enabled(),maximum,operator,id);
                }
            }
        }catch(DuplicateKeyException e){throw new BusinessException("同一作用域内名称或编码已使用（含历史记录）");}
        var after=db.queryForMap("SELECT * FROM role_directory WHERE id=?",id);
        db.update("INSERT INTO role_directory_history(directory_id,actor,operation,before_data,after_data) VALUES(?,?,?,?,?)",
            id,operator,action,old==null?null:json.writeValueAsString(old),json.writeValueAsString(after));
        return id;
    }

    private void validateLinks(long id,String types,String max) {
        var rows=db.queryForList("""
            SELECT COALESCE(o.org_name,'系统') orgName, o.org_type orgType,g.data_scope dataScope,COUNT(*) amount
            FROM custom_assignment g LEFT JOIN organization o ON o.id=g.organization_id
            WHERE g.directory_id=? AND g.revoked_at IS NULL AND (g.ends_at IS NULL OR g.ends_at>NOW())
            GROUP BY o.id,o.org_name,o.org_type,g.data_scope FOR UPDATE
            """,id);
        var conflicts=new LinkedHashMap<String,Long>();
        for(var row:rows) {
            if(types==null || !Arrays.asList(types.split(",")).contains(row.get("orgType"))
                || !AssignmentScope.allows(max,(String)row.get("dataScope"),(String)row.get("orgType")))
                conflicts.merge((String)row.get("orgName"),((Number)row.get("amount")).longValue(),Long::sum);
        }
        if(!conflicts.isEmpty()) throw new BusinessException("请先处理以下未解除的授权（组织及条数）"+conflicts);
    }

    public record PermissionForm(int version, String dictionaryVersion, List<String> codes, boolean confirmClear) {}

    private static final String DICTIONARY = """
        SELECT code,parent_code parentCode,title,kind,scope,builtin_roles mappings,
               requirement,is_sensitive,configurable,enabled FROM function_permission ORDER BY sort_order,code
        """;

    private String revision(List<Map<String,Object>> entries) {
        return UUID.nameUUIDFromBytes(entries.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }

    private Map<String,Object> directory(long id, boolean lock) {
        var rows=db.queryForList("SELECT id,scope,code,name,base_id,version,enabled FROM role_directory WHERE deleted=0 AND id=?"
                +(lock?" FOR UPDATE":""),id);
        if(rows.isEmpty()) throw new BusinessException(404,"角色不存在或已删除");
        return rows.get(0);
    }

    private Set<String> selection(long id) {
        return new TreeSet<>(db.queryForList("SELECT permission_code FROM directory_permission WHERE directory_id=?",String.class,id));
    }

    private boolean allowed(Map<String,Object> entry,Object scope) {
        if ("GLOBAL".equals(scope) && entry.get("code").toString().startsWith("student:")) return false;
        return Integer.valueOf(1).equals(entry.get("enabled")) && Integer.valueOf(1).equals(entry.get("configurable"))
            && (Integer.valueOf(0).equals(entry.get("is_sensitive")) || DynamicPermissionService.MAPPED.contains(entry.get("code"))) && !"MODULE".equals(entry.get("kind"))
            && ("BOTH".equals(entry.get("scope")) || scope.equals(entry.get("scope")));
    }

    @Transactional(readOnly=true)
    public Object permissions(Long id) {
        actor();
        var entries=db.queryForList(DICTIONARY);
        entries.forEach(DynamicPermissionService::describe);
        if(id==null) return entries;
        var version=revision(entries);
        var role=directory(id,false);
        boolean builtin=role.get("base_id")!=null;
        var codes=builtin?new TreeSet<String>():selection(id);
        for(var e:entries){
            boolean mapped=DynamicPermissionService.MAPPED.contains(e.get("code"));
            e.put("integrated",mapped);
            e.put("editable",!builtin && mapped && allowed(e,role.get("scope")));
            if(builtin && Arrays.asList(e.get("mappings").toString().split(",")).contains(role.get("scope")+":"+role.get("code")))
                codes.add(e.get("code").toString());
        }
        return Map.of("role",role,"entries",entries,"codes",codes,"dictionaryVersion",version);
    }

    @Transactional(rollbackFor=Exception.class)
    public boolean configure(long id,PermissionForm form) throws Exception {
        long operator=actor();
        var role=directory(id,true);
        if(role.get("base_id")!=null) throw new BusinessException(403,"内置角色映射不可修改");
        var entries=db.queryForList(DICTIONARY+" FOR SHARE");
        entries.forEach(DynamicPermissionService::describe);
        if(!role.get("version").equals(form.version()) || !revision(entries).equals(form.dictionaryVersion()))
            throw new BusinessException(409,"角色或权限字典已更新，请重新加载");
        if(form.codes()==null || form.codes().stream().anyMatch(Objects::isNull))
            throw new BusinessException(400,"缺少权限集合");
        var next=new TreeSet<>(form.codes());
        if(next.isEmpty()&&!form.confirmClear()) throw new BusinessException(400,"请明确确认清空权限");
        var before=selection(id);
        var valid=new HashSet<String>();
        for(var e:entries){
            String code=e.get("code").toString();
            if(!DynamicPermissionService.MAPPED.contains(code)){
                if(before.contains(code)) {next.add(code);valid.add(code);}
                continue;
            }
            if(!next.contains(code)||!allowed(e,role.get("scope"))) continue;
            if("ACTION".equals(e.get("kind"))&&!next.contains(e.get("parentCode")))
                throw new BusinessException(400,"缺少前置页面权限 "+e.get("parentCode"));
            valid.add(code);
        }
        if(!valid.equals(next)) throw new BusinessException(403,"包含不存在、停用、受限或作用域不匹配的权限");

        if(before.equals(next)) return false;
        var added=new TreeSet<>(next);
        added.removeAll(before);
        var removed=new TreeSet<>(before);
        removed.removeAll(next);
        for(String code:removed) db.update("DELETE FROM directory_permission WHERE directory_id=? AND permission_code=?",id,code);
        for(String code:added) db.update("INSERT INTO directory_permission(directory_id,permission_code) VALUES(?,?)",id,code);
        db.update("UPDATE role_directory SET version=version+1,updater=?,updated=NOW() WHERE id=?",operator,id);
        db.update("INSERT INTO role_directory_history(directory_id,actor,operation,before_data,after_data) VALUES(?,?,'配置权限',?,?)",
            id,operator,json.writeValueAsString(Map.of("role",role,"codes",before)),
            json.writeValueAsString(Map.of("role",directory(id,false),"codes",next,"added",added,"removed",removed)));
        return true;
    }

    public Object permissionChanges(long id,int page) {
        actor();
        String from=" FROM role_directory_history h JOIN sys_user u ON u.id=h.actor WHERE directory_id=? AND operation='配置权限'";
        return Map.of("total",db.queryForObject("SELECT COUNT(*)"+from,Long.class,id),
            "rows",db.queryForList("SELECT h.created,u.username,h.before_data,h.after_data"+from+
                " ORDER BY h.id DESC LIMIT 10 OFFSET ?",id,Math.max(0L,page-1L)*10));
    }
}
