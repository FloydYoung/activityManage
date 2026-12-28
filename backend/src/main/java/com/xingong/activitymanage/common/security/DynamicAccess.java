package com.xingong.activitymanage.common.security;

import com.xingong.activitymanage.common.exception.BusinessException;
import java.util.*;
import java.util.stream.Collectors;

/** 不序列化。每一条权限带有自己的来源，绝不把不同操作的范围合并。 */
public record DynamicAccess(List<Grant> grants, Set<Long> tree) {
    public static final DynamicAccess EMPTY=new DynamicAccess(List.of(),Set.of());
    public static final String GLOBAL="CUSTOM_GLOBAL", ORG="CUSTOM_ORGANIZATION";
    public record Grant(long directoryId,String roleName,Long organizationId,String range,String permission,String kind,String description,Long startsAt,Long endsAt){}
    public static boolean custom(String workspace){return GLOBAL.equals(workspace)||ORG.equals(workspace);}
    public static DynamicAccess current(){
        var user=SecurityUtils.getLoginUser();
        return user==null||user.dynamic==null?EMPTY:user.dynamic;
    }
    public boolean assigned(Long org){return grants.stream().anyMatch(g->Objects.equals(org,g.organizationId));}
    public List<Grant> active(LoginUser user){
        if(user.miniSession||!custom(user.activeWorkspace))return List.of();
        Long id=user.getOrganizationContext().currentOrganizationId();
        if(ORG.equals(user.activeWorkspace)&&id==null)return List.of();
        return grants.stream().filter(g->Objects.equals(g.organizationId,GLOBAL.equals(user.activeWorkspace)?null:id)).toList();
    }
    public Set<String> codes(LoginUser user,String kind){
        return active(user).stream().filter(g->g.permission!=null&&(kind==null||kind.equals(g.kind)))
            .map(Grant::permission).collect(Collectors.toSet());
    }
    public boolean has(String code){return codes(SecurityUtils.getLoginUser(),null).contains(code);}
    public boolean any(String... codes){return Arrays.stream(codes).anyMatch(this::has);}
    public boolean all(String... codes){return codes.length>0&&Arrays.stream(codes).allMatch(this::has);}
    public static BusinessException denied(){return new BusinessException(403,"当前工作空间未授权该操作或数据超出范围");}

    // 列名仅允许由服务端固定 SQL 提供。每次查询独立绑定一个权限。
    public String predicate(String code,String host,String creator,Map<String,Object> args){
        var user=SecurityUtils.getLoginUser();
        Set<Long> ids=new HashSet<>();
        boolean self=false;
        for(var grant:active(user)){
            if(!code.equals(grant.permission))continue;
            switch(grant.range){
                case "SELF" -> self=true;
                case "CURRENT_ORGANIZATION" -> ids.add(grant.organizationId);
                case "ORGANIZATION_AND_DESCENDANTS" -> ids.addAll(tree);
                default -> throw denied();
            }
        }
        if(!ids.isEmpty()){
            args.put("dynamicIds",ids);
            return host+" IN (:dynamicIds)";
        }
        if(!self)throw denied();
        args.put("dynamicUid",user.getUserId());
        if(GLOBAL.equals(user.activeWorkspace))return creator+"=:dynamicUid";
        args.put("dynamicOrg",user.getOrganizationContext().currentOrganizationId());
        return "("+creator+"=:dynamicUid AND "+host+"=:dynamicOrg)";
    }
}
