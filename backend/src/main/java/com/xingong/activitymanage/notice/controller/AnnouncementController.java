package com.xingong.activitymanage.notice.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.notice.dto.AnnouncementPreviewDTO;
import com.xingong.activitymanage.notice.dto.AnnouncementQuery;
import com.xingong.activitymanage.notice.dto.AnnouncementSaveDTO;
import com.xingong.activitymanage.notice.service.AnnouncementService;
import com.xingong.activitymanage.notice.vo.AnnouncementPreviewVO;
import com.xingong.activitymanage.notice.vo.AnnouncementVO;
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
 * 管理员公告管理（ADMIN only）。
 */
@RestController
@RequestMapping("/api/system/announcement")
public class AnnouncementController {

    private final AnnouncementService announcementService;

    public AnnouncementController(AnnouncementService announcementService) {
        this.announcementService = announcementService;
    }

    @GetMapping("/page")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<PageResult<AnnouncementVO>> page(AnnouncementQuery query) {
        return Result.success(announcementService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<AnnouncementVO> detail(@PathVariable Long id) {
        return Result.success(announcementService.detail(id));
    }

    @PostMapping
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Long> create(@Valid @RequestBody AnnouncementSaveDTO dto) {
        return Result.success("公告草稿已保存", announcementService.create(dto));
    }

    @PutMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody AnnouncementSaveDTO dto) {
        announcementService.update(id, dto);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> delete(@PathVariable Long id) {
        announcementService.delete(id);
        return Result.success();
    }

    @PostMapping("/preview")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<AnnouncementPreviewVO> preview(@Valid @RequestBody AnnouncementPreviewDTO dto) {
        return Result.success(announcementService.preview(dto));
    }

    @PostMapping("/{id}/send")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> send(@PathVariable Long id) {
        announcementService.send(id);
        return Result.success();
    }
}
