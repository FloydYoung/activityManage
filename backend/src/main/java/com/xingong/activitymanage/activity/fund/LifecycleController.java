package com.xingong.activitymanage.activity.fund;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.result.Result;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/activity")
public class LifecycleController {
    private final LifecycleService service;
    public LifecycleController(LifecycleService service){this.service=service;}

    @GetMapping("/{id}/lifecycle")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true,finance=true)
    public Result<?> detail(@PathVariable long id){
        return Result.success(service.detail(id));
    }
}
