package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.dto.TagCategorySaveDTO;
import com.xingong.activitymanage.activity.service.TagCategoryService;
import com.xingong.activitymanage.activity.vo.TagCategoryVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学生标签一级分类管理接口（仅 ADMIN）。
 */
@RestController
@RequestMapping("/api/system/tag/category")
public class TagCategoryController {

    private final TagCategoryService tagCategoryService;

    public TagCategoryController(TagCategoryService tagCategoryService) {
        this.tagCategoryService = tagCategoryService;
    }

    @GetMapping("/list")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<List<TagCategoryVO>> list(@RequestParam(required = false) Integer tagType) {
        return Result.success(tagCategoryService.list(tagType));
    }

    @GetMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<TagCategoryVO> getById(@PathVariable Long id) {
        return Result.success(tagCategoryService.getById(id));
    }

    @PostMapping
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Long> add(@Valid @RequestBody TagCategorySaveDTO dto) {
        return Result.success("新增成功", tagCategoryService.add(dto));
    }

    @PutMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody TagCategorySaveDTO dto) {
        tagCategoryService.update(id, dto);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> delete(@PathVariable Long id) {
        tagCategoryService.delete(id);
        return Result.success();
    }
}
