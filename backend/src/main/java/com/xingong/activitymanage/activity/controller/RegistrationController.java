package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.dto.RegistrationCancelDTO;
import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.activity.vo.ConflictCheckVO;
import com.xingong.activitymanage.activity.vo.MyRegistrationVO;
import com.xingong.activitymanage.activity.vo.RegistrationStatsVO;
import com.xingong.activitymanage.activity.vo.RegistrationVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.util.ExcelExportUtils;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * 活动报名接口
 */
@RestController
@RequestMapping("/api/activity/{activityId}/registration")
public class RegistrationController {

    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    /** 学生报名 */
    @PostMapping
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<Void> register(@PathVariable Long activityId) {
        registrationService.register(activityId);
        return Result.success();
    }

    /** 取消报名 */
    @DeleteMapping
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<Void> cancel(@PathVariable Long activityId) {
        registrationService.cancel(activityId);
        return Result.success();
    }

    /** 管理员/当前活动负责人代取消有效报名（仅 status=1） */
    @PutMapping("/{registrationId}/cancel")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<Void> cancelByManager(@PathVariable Long activityId,
                                        @PathVariable Long registrationId,
                                        @Valid @RequestBody RegistrationCancelDTO dto) {
        registrationService.cancelByManager(activityId, registrationId, dto.getReason());
        return Result.success();
    }

    /** 管理员/当前活动负责人代确认待确认报名（仅 status=2） */
    @PostMapping("/{registrationId}/confirm")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<Void> confirmByManager(@PathVariable Long activityId,
                                         @PathVariable Long registrationId) {
        registrationService.confirmByManager(activityId, registrationId);
        return Result.success();
    }

    /** 管理员/当前活动负责人代取消待确认报名（仅 status=2） */
    @PutMapping("/{registrationId}/pending-cancel")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<Void> cancelPendingByManager(@PathVariable Long activityId,
                                               @PathVariable Long registrationId,
                                               @Valid @RequestBody RegistrationCancelDTO dto) {
        registrationService.cancelPendingByManager(activityId, registrationId, dto.getReason());
        return Result.success();
    }

    /** 活动延期后确认继续参加 */
    @PostMapping("/confirm")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<Void> confirm(@PathVariable Long activityId) {
        registrationService.confirm(activityId);
        return Result.success();
    }

    /** 查询当前学生的报名状态 */
    @GetMapping("/my")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<MyRegistrationVO> getMy(@PathVariable Long activityId) {
        return Result.success(registrationService.getMy(activityId));
    }

    /** 报名前时间冲突预检（课表课程 + 已报名活动，当前学生） */
    @GetMapping("/conflict")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<ConflictCheckVO> checkConflict(@PathVariable Long activityId) {
        return Result.success(registrationService.checkConflict(activityId));
    }

    /** 报名名单分页查询（管理员/活动负责人） */
    @GetMapping("/page")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<PageResult<RegistrationVO>> page(@PathVariable Long activityId, RegistrationQuery query) {
        query.setActivityId(activityId);
        return Result.success(registrationService.page(query));
    }

    /** 报名名单统计（有效 / 待确认 / 已取消） */
    @GetMapping("/stats")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<RegistrationStatsVO> stats(@PathVariable Long activityId) {
        return Result.success(registrationService.stats(activityId));
    }

    /** 导出报名名单（活动维度，权限与名单分页一致） */
    @GetMapping("/export")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public ResponseEntity<byte[]> export(@PathVariable Long activityId, RegistrationQuery query) {
        query.setActivityId(activityId);
        List<RegistrationVO> rows = registrationService.listForExport(query);
        if (rows.isEmpty()) {
            throw new BusinessException("该活动暂无报名记录");
        }
        List<Object[]> data = new ArrayList<>(rows.size());
        for (RegistrationVO row : rows) {
            data.add(new Object[]{
                    row.getActivityId(),
                    row.getActivityName(),
                    row.getId(),
                    row.getStudentName(),
                    row.getStudentNo(),
                    row.getMajorName(),
                    row.getGradeName(),
                    row.getClassName(),
                    "FORCED".equals(row.sourceType) ? "强制参与自动报名" : "学生自主报名",
                    row.getStatusName(),
                    row.getCheckTime() == null ? "未签到" : "已签到",
                    ExcelExportUtils.formatTime(row.getRegisterTime()),
                    ExcelExportUtils.formatTime(row.getConfirmTime()),
                    ExcelExportUtils.formatTime(row.getCancelTime()),
                    row.getCancelReason(),
                    ExcelExportUtils.formatMinute(row.getCheckTime()),
                    "CHECK_IN_OUT".equals(row.attendanceMode)?"签到及签退":"单次签到",
                    row.checkMethod==null?"":("QR".equals(row.checkMethod)?"扫码":"补签"),
                    ExcelExportUtils.formatMinute(row.checkoutTime),
                    row.checkoutMethod==null?"":("QR".equals(row.checkoutMethod)?"扫码":"补签"),
                    row.isEffective()?"已满足":"未满足"
            });
        }
        return ExcelExportUtils.xlsx("报名名单", EXPORT_HEADERS, data,
                "活动报名名单", "activity-registrations.xlsx");
    }

    private static final String[] EXPORT_HEADERS = {
            "活动ID", "活动名称", "报名记录ID", "姓名", "学号", "专业", "年级", "班级", "报名来源",
            "报名状态", "签到状态", "报名时间", "确认时间", "取消时间", "取消原因", "签到时间","签到模式","签到方式","签退时间","签退方式","出勤要求"
    };
}
