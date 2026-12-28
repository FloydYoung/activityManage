package com.xingong.activitymanage.activity.fund;



import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/execution")
public class ExecutionController {
    private final ExecutionService service;
    public ExecutionController(ExecutionService service){this.service=service;}

    @GetMapping
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> list(){return Result.success(service.list());}

    @GetMapping("/rules")
    @RequiresRole("ADMIN")
    public Result<?> rules(){return Result.success(service.rules());}

    @PostMapping("/rules")
    @RequiresRole("ADMIN")
    public Result<?> save(@RequestBody ExecutionService.Rule rule){service.save(rule);return Result.success();}

    @GetMapping("/{id}/results/{file}")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> result(@PathVariable long id,@PathVariable long file,@RequestParam(required=false) Long grant){
        return Result.success(grant==null?service.result(id,file):service.resultForReview(id,file,grant));
    }

    @GetMapping("/{id}")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> read(@PathVariable long id){return Result.success(service.detail(id));}

    @PostMapping("/{id}")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> act(@PathVariable long id,@RequestPart("data") com.fasterxml.jackson.databind.node.ObjectNode data,
                         @RequestPart(value="file",required=false) MultipartFile file){
        service.act(id,data,file);return Result.success();
    }
    @GetMapping("/{id}/files/{file}")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public ResponseEntity<FileSystemResource> download(@PathVariable Long id,@PathVariable Long file,
            @RequestParam(required=false) Long grant) {
        var data=grant==null?service.download(id,file):service.evidence(id,file,grant);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment()
                        .filename(data.file().getOriginalName(),StandardCharsets.UTF_8).build().toString())
                .body(new FileSystemResource(data.path()));
    }
}
