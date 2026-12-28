package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.dto.TagAdminQuery;
import com.xingong.activitymanage.activity.dto.TagReviewDTO;
import com.xingong.activitymanage.activity.dto.TagSaveDTO;
import com.xingong.activitymanage.activity.service.TagAdminService;
import com.xingong.activitymanage.activity.vo.TagAdminVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 标签管理接口（系统管理，仅 ADMIN）
 */
@RestController
@RequestMapping("/api/system/tag")
public class TagAdminController {

    private final TagAdminService tagAdminService;

    public TagAdminController(TagAdminService tagAdminService) {
        this.tagAdminService = tagAdminService;
    }

    @GetMapping("/page")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<PageResult<TagAdminVO>> page(TagAdminQuery query) {
        return Result.success(tagAdminService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<TagAdminVO> getById(@PathVariable Long id) {
        return Result.success(tagAdminService.getById(id));
    }

    @PostMapping
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Long> add(@Valid @RequestBody TagSaveDTO dto) {
        return Result.success("新增成功", tagAdminService.add(dto));
    }

    @PutMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody TagSaveDTO dto) {
        tagAdminService.update(id, dto);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> delete(@PathVariable Long id) {
        tagAdminService.delete(id);
        return Result.success();
    }

    /** 审核学生自定义标签：通过并启用 / 驳回并停用；已有学生关联不会被删除。 */
    @PostMapping("/{id}/review")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> review(@PathVariable Long id, @Valid @RequestBody TagReviewDTO dto) {
        tagAdminService.review(id, dto.getReviewStatus());
        return Result.success();
    }
}
