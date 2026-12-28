package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.service.AttendanceSessionService;
import com.xingong.activitymanage.activity.dto.AttendanceManualDTO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
public class AttendanceSessionController {
    private static final String BASE="/api/activity/{activityId}/attendance";
    private final AttendanceSessionService sessions;
    public AttendanceSessionController(AttendanceSessionService sessions) { this.sessions=sessions; }

    public record Start(AttendanceSessionService.Kind type,Integer minutes) {}
    public record Scan(String credential, Long expectedActivityId) {}

    @GetMapping("/api/attendance/mine")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<?> mine(@RequestParam java.util.List<Long> ids) {
        return Result.success(sessions.mine(ids));
    }

    @PostMapping("/api/attendance/scan")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<?> scan(@RequestBody Scan body) {
        return Result.success(sessions.scan(body.credential(),body.expectedActivityId()));
    }

    @GetMapping(BASE+"/sessions")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<?> history(@PathVariable long activityId) {
        return Result.success(sessions.history(activityId));
    }

    @PostMapping(BASE+"/sessions")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<?> start(@PathVariable long activityId,@RequestBody Start body) {
        return Result.success(sessions.start(activityId,body.type(),body.minutes()));
    }

    @PostMapping(BASE+"/sessions/{sid}/credential")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<?> issue(@PathVariable long activityId,@PathVariable long sid,
                           jakarta.servlet.http.HttpServletResponse response) {
        response.setHeader("Cache-Control","no-store");
        return Result.success(sessions.issue(activityId,sid));
    }

    @PostMapping(BASE+"/sessions/{sid}/extend")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<?> extend(@PathVariable long activityId,@PathVariable long sid,
                            @RequestParam(defaultValue="10") int minutes) {
        sessions.extend(activityId,sid,minutes);
        return Result.success();
    }

    @PostMapping(BASE+"/sessions/{sid}/close")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<?> close(@PathVariable long activityId,@PathVariable long sid) {
        sessions.close(activityId,sid);
        return Result.success();
    }

    @PostMapping(BASE+"/manual-out")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<?> supplement(@PathVariable long activityId,@Valid @RequestBody AttendanceManualDTO body) {
        sessions.checkout(activityId,body.getRegistrationId(),body.getReason(),false);
        return Result.success();
    }

    @DeleteMapping(BASE+"/checkout/{registrationId}")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<?> undo(@PathVariable long activityId,@PathVariable long registrationId,@RequestParam String reason) {
        sessions.checkout(activityId,registrationId,reason,true);
        return Result.success();
    }
}
