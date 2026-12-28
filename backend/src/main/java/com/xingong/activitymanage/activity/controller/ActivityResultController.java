package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.service.ActivityResultService;
import com.xingong.activitymanage.activity.vo.ActivityResultVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.system.file.FileAccessService;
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
    private final FileAccessService fileAccessService;

    public ActivityResultController(ActivityResultService activityResultService,
                                    FileAccessService fileAccessService) {
        this.activityResultService = activityResultService;
        this.fileAccessService = fileAccessService;
    }

    /** 上传成果照片（管理员/活动负责人） */
    @PostMapping("/{activityId}/result")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<ActivityResultVO> upload(@PathVariable Long activityId,
                                           @RequestParam("file") MultipartFile file) {
        ActivityResultVO vo = activityResultService.upload(activityId, file);
        fileAccessService.signResultUrl(vo);
        return Result.success("上传成功", vo);
    }

    /** 查询活动成果照片列表 */
    @GetMapping("/{activityId}/result/list")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT},activityAdmin=true)
    public Result<List<ActivityResultVO>> list(@PathVariable Long activityId) {
        List<ActivityResultVO> list = activityResultService.list(activityId);
        list.forEach(fileAccessService::signResultUrl);
        return Result.success(list);
    }

    /** 删除成果照片（管理员/活动负责人） */
    @DeleteMapping("/result/{id}")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<Void> delete(@PathVariable Long id) {
        activityResultService.delete(id);
        return Result.success();
    }
}
