package com.xingong.activitymanage.activity.application;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

@RestController
@RequestMapping("/api/activity-approval")
public class ApprovalController {
    private final ApprovalService service;
    public ApprovalController(ApprovalService service) { this.service=service; }

    @GetMapping("/rules")
    @RequiresRole("ADMIN")
    public Result<?> rules() { return Result.success(service.rules()); }

    @PostMapping("/rules")
    @RequiresRole("ADMIN")
    public Result<?> save(@Valid @RequestBody ApprovalRule rule) {
        service.save(rule);
        return Result.success();
    }

    @GetMapping("/initialization")
    @RequiresRole("ADMIN")
    public Result<?> initialization(){return Result.success(service.initialization());}

    @GetMapping("/role-history")
    @RequiresRole("ADMIN")
    public Result<?> history(@RequestParam long org){return Result.success(service.history(org));}

    @GetMapping("/scope")
    @RequiresRole("ADMIN")
    public Result<?> scope(){return Result.success(service.scope());}
    @GetMapping("/staff")
    @RequiresRole("ADMIN")
    public Result<?> staff(@RequestParam long org){return Result.success(service.staff(org));}
    @PostMapping("/staff")
    @RequiresRole("ADMIN")
    public Result<?> configure(@RequestBody ApprovalService.Person person){service.configure(person);return Result.success();}
    @GetMapping("/preview")
    @RequiresRole("ADMIN")
    public Result<?> preview(@RequestParam long org,@RequestParam long type,@RequestParam java.math.BigDecimal amount){
        return Result.success(service.inspect(org,type,amount));
    }

    @GetMapping("/inbox")
    @RequiresRole(value="ADMIN",activityAdmin=true)
    public Result<?> inbox(@RequestParam(required=false) Long org,@RequestParam(required=false) Long type,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return Result.success(service.inbox(org,type,fromDate,toDate));
    }

    public record Decision(@Positive int version,@NotNull Long nodeId,@NotBlank String action,@NotBlank String opinion) {}

    @PostMapping("/{id}/decision")
    @RequiresRole(value="ADMIN",activityAdmin=true)
    public Result<?> decide(@PathVariable Long id,@Valid @RequestBody Decision d) {
        service.decide(id,d.version(),d.nodeId(),d.action(),d.opinion());
        return Result.success();
    }
}
