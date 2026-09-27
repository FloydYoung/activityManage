package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.service.ActivityResultService;
import com.xingong.activitymanage.activity.vo.ActivityResultVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 活动成果照片接口
 */
@RestController
@RequestMapping("/api/activity")
public class ActivityResultController {

    private final ActivityResultService activityResultService;

    public ActivityResultController(ActivityResultService activityResultService) {
        this.activityResultService = activityResultService;
    }

    /** 上传成果照片（管理员/活动负责人） */
    @PostMapping("/{activityId}/result")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<ActivityResultVO> upload(@PathVariable Long activityId,
                                           @RequestParam("file") MultipartFile file) {
        return Result.success("上传成功", activityResultService.upload(activityId, file));
    }

    /** 查询活动成果照片列表 */
    @GetMapping("/{activityId}/result/list")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT})
    public Result<List<ActivityResultVO>> list(@PathVariable Long activityId) {
        return Result.success(activityResultService.list(activityId));
    }

    /** 删除成果照片（管理员/活动负责人） */
    @DeleteMapping("/result/{id}")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<Void> delete(@PathVariable Long id) {
        activityResultService.delete(id);
        return Result.success();
    }
}
