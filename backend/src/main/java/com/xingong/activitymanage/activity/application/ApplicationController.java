package com.xingong.activitymanage.activity.application;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import com.xingong.activitymanage.activity.application.ApplicationForm.Target;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/activity-application")
public class ApplicationController {
    private final ApplicationService service;
    public ApplicationController(ApplicationService service) { this.service=service; }

    @GetMapping
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> list(@RequestParam(required=false) String status,@RequestParam(defaultValue="false") boolean mine,
                          @RequestParam(defaultValue="1") int page) {
        var rows=service.list(status,mine,page);
        return Result.success(java.util.Map.of("rows",rows.stream().limit(20).toList(),"more",rows.size()>20));
    }

    @GetMapping("/{id}")
    @RequiresRole(value={"ADMIN","ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> detail(@PathVariable Long id) { return Result.success(service.detail(id)); }

    public record Participation(boolean forceParticipation,
            @jakarta.validation.constraints.Size(max=1000) List<@Valid @jakarta.validation.constraints.NotNull Target> participationScopes) {}

    @PutMapping("/{id}/participation")
    @RequiresRole(value={},activityAdmin=true)
    public Result<?> configure(@PathVariable Long id,@RequestParam int revision,@Valid @RequestBody Participation input) {
        service.configure(id,revision,input.forceParticipation(),input.participationScopes());
        return Result.success(id);
    }

    @GetMapping("/participation-options")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> participationOptions(@RequestParam Long host) {
        return Result.success(service.targets(host));
    }

    @GetMapping("/{id}/routes")
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> routes(@PathVariable Long id,@RequestParam int revision) {
        return Result.success(service.preview(id,revision));
    }

    @GetMapping("/owners")
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> owners(@RequestParam Long host,@RequestParam(required=false) List<Long> others,
                            @RequestParam(required=false) String keyword) {
        return Result.success(service.candidates(host,others,keyword));
    }

    @PostMapping
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> create(@Valid @RequestBody ApplicationForm form) {
        return Result.success(service.save(null,0,form));
    }

    @PutMapping("/{id}")
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> edit(@PathVariable Long id,@RequestParam int revision,@Valid @RequestBody ApplicationForm form) {
        return Result.success(service.save(id,revision,form));
    }

    @PostMapping("/{id}/convert")
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> convert(@PathVariable Long id,@RequestParam int revision) {
        return Result.success(service.convert(id,revision));
    }

    @PostMapping("/{id}/submit")
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> submit(@PathVariable Long id,@RequestParam int revision) {
        service.submit(id,revision);
        return Result.success();
    }

    @PostMapping("/{id}/withdraw")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> withdraw(@PathVariable Long id,@RequestParam int revision) {
        service.withdraw(id,revision);
        return Result.success();
    }

    @PostMapping("/{id}/files")
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> upload(@PathVariable Long id,@RequestParam int revision,@RequestParam String category,
                            @RequestParam MultipartFile file) {
        service.changeFile(id,revision,null,category,file);
        return Result.success();
    }

    @DeleteMapping("/{id}/files/{file}")
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> remove(@PathVariable Long id,@PathVariable Long file,@RequestParam int revision) {
        service.changeFile(id,revision,file,null,null);
        return Result.success();
    }

    @GetMapping("/{id}/files/{file}")
    @RequiresRole(value={"ADMIN","ACTIVITY_OWNER"},activityAdmin=true)
    public ResponseEntity<FileSystemResource> download(@PathVariable Long id,@PathVariable Long file) {
        var data=service.download(id,file);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment()
                        .filename(data.file().getOriginalName(),StandardCharsets.UTF_8).build().toString())
                .body(new FileSystemResource(data.path()));
    }
}
