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
@RequestMapping("/api/expenses")
public class ExpenseController {
    private final ExpenseService service;
    public ExpenseController(ExpenseService service){this.service=service;}

    @GetMapping("/{id}")
    @RequiresRole(value={"ACTIVITY_OWNER"},finance=true)
    public Result<?> read(@PathVariable long id){return Result.success(service.read(id));}

    @PostMapping("/{id}")
    @RequiresRole(value={"ACTIVITY_OWNER"},finance=true)
    public Result<?> act(@PathVariable long id,@RequestPart("data") com.fasterxml.jackson.databind.node.ObjectNode data,
                         @RequestPart(value="file",required=false) MultipartFile file){
        service.act(id,data,file);return Result.success();
    }
    @GetMapping("/{id}/files/{file}")
    @RequiresRole(value={"ACTIVITY_OWNER"},finance=true)
    public ResponseEntity<FileSystemResource> download(@PathVariable Long id,@PathVariable Long file) {
        var data=service.download(id,file);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment()
                        .filename(data.file().getOriginalName(),StandardCharsets.UTF_8).build().toString())
                .body(new FileSystemResource(data.path()));
    }
}
