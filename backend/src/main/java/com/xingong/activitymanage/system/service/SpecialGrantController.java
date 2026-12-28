package com.xingong.activitymanage.system.service;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xingong.activitymanage.activity.fund.ExecutionService;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.result.Result;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/special-grants")
public class SpecialGrantController {
    private final SpecialGrantService service;
    private final ExecutionService execution;
    public SpecialGrantController(SpecialGrantService service,ExecutionService execution){
        this.service=service;this.execution=execution;
    }

    @GetMapping
    @RequiresRole(value="ADMIN",activityAdmin=true)
    public Result<?> list(@RequestParam(required=false) Long activity){return Result.success(service.list(activity));}

    @GetMapping("/options")
    @RequiresRole("ADMIN")
    public Result<?> options(){return Result.success(service.options());}

    @PostMapping
    @RequiresRole("ADMIN")
    public Result<?> create(@RequestBody SpecialGrantService.Request r){service.create(r);return Result.success();}

    @PutMapping("/{id}")
    @RequiresRole("ADMIN")
    public Result<?> change(@PathVariable long id,@RequestBody SpecialGrantService.Request r){
        service.change(id,r);return Result.success();
    }

    @PostMapping("/{id}/revoke")
    @RequiresRole("ADMIN")
    public Result<?> revoke(@PathVariable long id){service.change(id,null);return Result.success();}

    @GetMapping("/{id}/history")
    @RequiresRole(value="ADMIN",activityAdmin=true)
    public Result<?> history(@PathVariable long id){return Result.success(service.history(id));}

    @GetMapping("/{id}/activity/{activity}")
    @RequiresRole(value={},activityAdmin=true)
    public Result<?> brief(@PathVariable long id,@PathVariable long activity){
        return Result.success(service.brief(id,activity));
    }

    @PostMapping("/{id}/activity/{activity}")
    @RequiresRole(value={},activityAdmin=true)
    public Result<?> act(@PathVariable long id,@PathVariable long activity,@RequestPart("data") ObjectNode data,
                         @RequestPart(value="file",required=false) MultipartFile file){
        execution.actWithGrant(activity,data,file,id);
        return Result.success();
    }
}
