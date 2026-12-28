package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.activity.vo.ActivityOwnerCandidateVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/activity/organization")
public class ActivityOrganizationController {
    private final ActivityOrganizationService organizations;

    public ActivityOrganizationController(ActivityOrganizationService organizations) {
        this.organizations = organizations;
    }

    @GetMapping("/options")
    @RequiresRole(value = {Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<ActivityOrganizationService.Options> options() {
        return Result.success(organizations.options());
    }

    @GetMapping("/owners")
    @RequiresRole(value={},activityAdmin=true)
    public Result<List<ActivityOwnerCandidateVO>> owners(@RequestParam Long hostOrganizationId,
            @RequestParam(required = false) List<Long> undertakingOrganizationIds,
            @RequestParam(required = false) String keyword) {
        return Result.success(organizations.candidates(hostOrganizationId, undertakingOrganizationIds, keyword));
    }
}
