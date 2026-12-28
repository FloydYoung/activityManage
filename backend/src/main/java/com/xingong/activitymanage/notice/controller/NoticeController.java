package com.xingong.activitymanage.notice.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.notice.dto.NoticeQuery;
import com.xingong.activitymanage.notice.service.NoticeService;
import com.xingong.activitymanage.notice.vo.NoticeVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 站内通知接口（所有已登录角色，仅能访问自己的通知）
 */
@RestController
@RequestMapping("/api/notice")
public class NoticeController {

    private final NoticeService noticeService;

    public NoticeController(NoticeService noticeService) {
        this.noticeService = noticeService;
    }

    @GetMapping("/page")
    @RequiresRole(value={Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT},activityAdmin=true,finance=true)
    public Result<PageResult<NoticeVO>> page(NoticeQuery query) {
        return Result.success(noticeService.page(query));
    }

    @GetMapping("/unread-count")
    @RequiresRole(value={Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT},activityAdmin=true,finance=true)
    public Result<Long> unreadCount() {
        return Result.success(noticeService.unreadCount());
    }

    @PutMapping("/{id}/read")
    @RequiresRole(value={Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT},activityAdmin=true,finance=true)
    public Result<Void> markRead(@PathVariable Long id) {
        noticeService.markRead(id);
        return Result.success();
    }

    @PutMapping("/read-all")
    @RequiresRole(value={Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT},activityAdmin=true,finance=true)
    public Result<Void> markAllRead() {
        noticeService.markAllRead();
        return Result.success();
    }
}
