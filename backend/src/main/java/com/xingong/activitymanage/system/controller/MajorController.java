package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.system.dto.MajorDTO;
import com.xingong.activitymanage.system.service.MajorService;
import com.xingong.activitymanage.system.vo.MajorVO;
import com.xingong.activitymanage.system.dto.MajorQuery;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 专业管理接口
 */
@RestController
@RequestMapping("/api/system/major")
public class MajorController {

    private final MajorService majorService;

    public MajorController(MajorService majorService) {
        this.majorService = majorService;
    }

    @GetMapping("/list")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<List<MajorVO>> list(MajorQuery query) {
        return Result.success(majorService.list(query));
    }

    @GetMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<MajorVO> getById(@PathVariable Long id) {
        return Result.success(majorService.getById(id));
    }

    @PostMapping
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Long> add(@Valid @RequestBody MajorDTO dto) {
        return Result.success("新增成功", majorService.add(dto));
    }

    @PutMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody MajorDTO dto) {
        majorService.update(id, dto);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> delete(@PathVariable Long id) {
        majorService.delete(id);
        return Result.success();
    }
}
