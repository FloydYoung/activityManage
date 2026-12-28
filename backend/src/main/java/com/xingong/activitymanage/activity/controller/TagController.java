package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.service.TagCategoryService;
import com.xingong.activitymanage.activity.service.TagService;
import com.xingong.activitymanage.activity.vo.TagCategoryVO;
import com.xingong.activitymanage.activity.vo.TagVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.security.SecurityUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 标签接口（技能/兴趣标签下拉）
 *
 * <p>默认只返回启用标签；显式查询停用标签仅 ADMIN 可用。</p>
 */
@RestController
@RequestMapping("/api/activity/tag")
public class TagController {

    private final TagService tagService;
    private final TagCategoryService tagCategoryService;

    public TagController(TagService tagService, TagCategoryService tagCategoryService) {
        this.tagService = tagService;
        this.tagCategoryService = tagCategoryService;
    }

    @GetMapping("/list")
    @RequiresRole(value = {Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT}, activityAdmin = true)
    public Result<List<TagVO>> list(@RequestParam(required = false) Integer tagType,
                                    @RequestParam(required = false) Integer status) {
        int effectiveStatus = status == null ? 1 : status;
        if (effectiveStatus != 0 && effectiveStatus != 1) {
            throw new BusinessException("标签状态不合法");
        }
        if (effectiveStatus == 0 && !SecurityUtils.hasRole(Constants.ROLE_ADMIN)) {
            throw new BusinessException("无权查看停用标签");
        }
        return Result.success(tagService.list(tagType, effectiveStatus));
    }

    /** 学生可选的一级分类（自定义标签手动分类使用） */
    @GetMapping("/category/list")
    @RequiresRole(value = {Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT}, activityAdmin = true)
    public Result<List<TagCategoryVO>> categoryList(@RequestParam(required = false) Integer tagType) {
        if (tagType != null && tagType != 1 && tagType != 2) {
            throw new BusinessException("标签类型不合法");
        }
        return Result.success(tagCategoryService.list(tagType));
    }
}
