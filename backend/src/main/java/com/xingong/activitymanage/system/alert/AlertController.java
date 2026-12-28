package com.xingong.activitymanage.system.alert;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.result.Result;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/exceptions")
public class AlertController {
    private final AlertService service;
    private final AlertScanner scanner;
    public AlertController(AlertService service,AlertScanner scanner){this.service=service;this.scanner=scanner;}

    @GetMapping
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true,finance=true)
    public Result<?> list(@ModelAttribute AlertService.Filters filter){return Result.success(service.list(filter));}

    @GetMapping("/{id}")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true,finance=true)
    public Result<?> detail(@PathVariable long id){return Result.success(service.detail(id));}

    @PutMapping("/{id}")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true,finance=true)
    public Result<?> handle(@PathVariable long id,@RequestBody AlertService.Handling data){
        service.handle(id,data);return Result.success();
    }

    @GetMapping("/config")
    @RequiresRole("ADMIN")
    public Result<?> config(){return Result.success(service.config());}

    @PutMapping("/config")
    @RequiresRole("ADMIN")
    public Result<?> configure(@RequestBody AlertService.Config data){service.configure(data);return Result.success();}

    @PostMapping("/scan")
    @RequiresRole("ADMIN")
    public Result<?> scan(@RequestParam(required=false) String code){
        AlertService.admin();return Result.success(scanner.scan(code));
    }
}
