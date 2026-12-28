package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.service.PreparationService;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/activity/{id}/preparation")
public class PreparationController {
    private final PreparationService service;
    public PreparationController(PreparationService service){this.service=service;}

    @GetMapping
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> get(@PathVariable long id){return Result.success(service.get(id));}

    @PostMapping
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> change(@PathVariable long id,@Valid @RequestBody PreparationService.Command command){
        return Result.success(service.change(id,command));
    }
}
