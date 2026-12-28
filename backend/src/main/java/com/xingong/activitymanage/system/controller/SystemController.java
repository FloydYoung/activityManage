package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.system.model.vo.DbCheckVO;
import com.xingong.activitymanage.system.service.SystemService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 系统基础接口
 */
@RestController
@RequestMapping("/api/system")
public class SystemController {

    private final SystemService systemService;

    public SystemController(SystemService systemService) {
        this.systemService = systemService;
    }

    /**
     * 数据库连接检查（运维接口，仅 ADMIN）
     */
    @GetMapping("/db-check")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<DbCheckVO> dbCheck() {
        return Result.success(systemService.dbCheck());
    }
}
