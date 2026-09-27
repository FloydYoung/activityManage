package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.service.TagService;
import com.xingong.activitymanage.activity.vo.TagVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 标签接口（只读，用于技能/兴趣标签下拉）
 */
@RestController
@RequestMapping("/api/activity/tag")
public class TagController {

    private final TagService tagService;

    public TagController(TagService tagService) {
        this.tagService = tagService;
    }

    @GetMapping("/list")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT})
    public Result<List<TagVO>> list(@RequestParam(required = false) Integer tagType) {
        return Result.success(tagService.list(tagType));
    }
}
