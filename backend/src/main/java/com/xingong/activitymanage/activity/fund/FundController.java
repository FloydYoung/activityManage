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
@RequestMapping("/api/funds")
public class FundController {
    private final FundService service;
    public FundController(FundService service){this.service=service;}

    @GetMapping
    @RequiresRole(value={"ACTIVITY_OWNER"},finance=true)
    public Result<?> list(){ return Result.success(service.dashboard()); }

    @GetMapping("/{id}")
    @RequiresRole(value={"ACTIVITY_OWNER"},finance=true)
    public Result<?> detail(@PathVariable long id){ return Result.success(service.detail(id)); }

    @GetMapping("/sources")
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> sources(){ return Result.success(service.sources()); }

    @GetMapping("/rules")
    @RequiresRole("ADMIN")
    public Result<?> rules(){ return Result.success(service.rules()); }

    @PostMapping("/rules")
    @RequiresRole("ADMIN")
    public Result<?> save(@Valid @RequestBody com.xingong.activitymanage.activity.application.ApprovalRule rule){
        service.save(rule); return Result.success();
    }

    @PostMapping
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> submit(@Valid @RequestPart("data") FundModels.Form data,
                            @RequestPart(value="file",required=false) MultipartFile file){
        return Result.success(service.submit(data,file));
    }

    @PostMapping("/{id}/decision")
    @RequiresRole(value={},financeRole="FINANCE_APPROVER")
    public Result<?> decide(@PathVariable long id,@Valid @RequestBody FundModels.Decision data){
        service.decide(id,data); return Result.success();
    }

    @PostMapping("/{id}/payments")
    @RequiresRole(value={},financeRole="FINANCE_MANAGER")
    public Result<?> pay(@PathVariable long id,@Valid @RequestBody FundModels.Payment data){
        service.pay(id,data); return Result.success();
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
