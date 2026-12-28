package com.xingong.activitymanage.activity.service;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xingong.activitymanage.activity.fund.ExecutionService;
import com.xingong.activitymanage.common.annotation.RequiresPermission;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.security.*;
import com.xingong.activitymanage.system.file.FileAccessService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;

@RestController
@RequestMapping("/api/scoped/{id}/materials")
public class ScopedMaterialsController {
    private final JdbcTemplate db;
    private final ScopedActivityQueries scope;
    private final ActivityResultService results;
    private final ExecutionService execution;
    private final FileAccessService files;
    public ScopedMaterialsController(JdbcTemplate db,ScopedActivityQueries scope,ActivityResultService results,
                                     ExecutionService execution,FileAccessService files){
        this.db=db;this.scope=scope;this.results=results;this.execution=execution;this.files=files;
    }
    private static final String RESULTS="""
         FROM activity_result r JOIN sys_file f ON r.file_id=f.id
         WHERE r.activity_id=? AND LEFT(f.url,23)='/files/activity_result/'
        """;
    @GetMapping @RequiresPermission("execution:view")
    public Result<?> details(@PathVariable long id){
        scope.require("execution:view",id);
        var user=SecurityUtils.getLoginUser();
        var access=DynamicAccess.current();
        var row=db.queryForMap("""
            SELECT a.status,a.end_time<=NOW() ended,COALESCE(e.stage,'OPEN') stage,COALESCE(e.revision,0) revision,
             EXISTS(SELECT 1 FROM activity_organization h JOIN organization o ON o.id=h.organization_id AND o.status=1
               JOIN sys_user_organization m ON m.organization_id=h.organization_id AND m.user_id=a.creator_id AND m.status=1
               JOIN org_builtin_assignment g ON g.user_id=m.user_id AND g.organization_id=m.organization_id
               JOIN builtin_org_role r ON r.id=g.role_id AND r.role_code='ACTIVITY_OWNER'
               JOIN global_builtin_assignment ur ON ur.role_id=(SELECT id FROM builtin_global_role WHERE role_code='ACTIVITY_OWNER') AND ur.user_id=m.user_id
               WHERE h.activity_id=a.id AND h.organization_role='HOST' AND h.organization_id=? AND a.creator_id=?
                 AND g.status=1 AND (g.expires_at IS NULL OR g.expires_at>NOW())) eligible
            FROM activity a LEFT JOIN activity_execution_record e ON e.activity_id=a.id AND e.revision=(
             SELECT MAX(x.revision) FROM activity_execution_record x WHERE x.activity_id=a.id) WHERE a.id=?
            """,user.getCurrentOrganizationId(),user.getUserId(),id);
        boolean owner="1".equals(row.get("eligible").toString())&&Set.of("2","3","4").contains(row.get("status").toString());
        boolean download=false;
        if(access.has("execution:download")){
            var args=new HashMap<String,Object>();args.put("id",id);
            download=new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(db).queryForObject(
                "SELECT COUNT(*)"+ScopedActivityQueries.FROM+ScopedActivityQueries.scope("execution:download",args)+" AND a.id=:id",args,Long.class)>0;
        }
        return Result.success(Map.of("revision",row.get("revision"),"download",download,
            "manage",owner&&access.has("execution:manage")&&"OPEN".equals(row.get("stage")),
            "upload",owner&&access.has("execution:upload")&&"1".equals(String.valueOf(row.get("ended")))&&Set.of("OPEN","RECTIFY").contains(row.get("stage")),
            "items",db.queryForList("SELECT r.id,f.original_name,r.create_time"+RESULTS,id)));
    }
    @GetMapping("/{result}") @RequiresPermission("execution:download")
    public ResponseEntity<FileSystemResource> download(@PathVariable long id,@PathVariable long result){
        scope.require("execution:download",id);
        var ids=db.queryForList("SELECT f.id"+RESULTS+" AND r.id=?",Long.class,id,result);
        if(ids.size()!=1)throw DynamicAccess.denied();
        var file=files.scopedResult(ids.get(0));
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment()
                .filename(file.file().getOriginalName(),java.nio.charset.StandardCharsets.UTF_8).build().toString())
            .body(new FileSystemResource(file.path()));
    }
    @PostMapping @RequiresPermission("execution:upload")
    public Result<?> upload(@PathVariable long id,@RequestParam MultipartFile file){
        scope.require("execution:upload",id);
        results.upload(id,file);
        return Result.success();
    }
    @PostMapping("/record") @RequiresPermission("execution:manage")
    public Result<?> append(@PathVariable long id,@RequestBody ObjectNode data){
        scope.require("execution:manage",id);
        if(!data.path("form").isObject())throw DynamicAccess.denied();
        ((ObjectNode)data.path("form")).retain("phase","start","end","location","leader","count","content","difference","problem","solution");
        execution.act(id,data.put("action","EXECUTE"),null);
        return Result.success();
    }
}
