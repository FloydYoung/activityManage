package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.common.annotation.RequiresPermission;
import com.xingong.activitymanage.common.security.DynamicAccess;
import com.xingong.activitymanage.activity.dto.ActivityAuditDTO;
import com.xingong.activitymanage.activity.dto.ActivityCancelDTO;
import com.xingong.activitymanage.activity.dto.ActivityConditionDTO;
import com.xingong.activitymanage.activity.dto.ActivityCreateDTO;
import com.xingong.activitymanage.activity.dto.ActivityInterestTagSaveDTO;
import com.xingong.activitymanage.activity.dto.ActivityKeyChangeDTO;
import com.xingong.activitymanage.activity.dto.ActivityPosterDTO;
import com.xingong.activitymanage.activity.dto.ActivityOwnerChangeDTO;
import com.xingong.activitymanage.activity.dto.ActivityPostponeDTO;
import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.dto.ActivityUpdateDTO;
import com.xingong.activitymanage.activity.service.ActivityOwnerService;
import com.xingong.activitymanage.activity.service.ActivityPosterService;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.vo.ActivityChangeVO;
import com.xingong.activitymanage.activity.vo.ActivityConditionOptionVO;
import com.xingong.activitymanage.activity.vo.ActivityConditionVO;
import com.xingong.activitymanage.activity.vo.ActivityDetailVO;
import com.xingong.activitymanage.activity.vo.ActivityOwnerCandidateVO;
import com.xingong.activitymanage.activity.vo.ActivityOwnerChangeResultVO;
import com.xingong.activitymanage.activity.vo.ActivityOwnerChangeVO;
import com.xingong.activitymanage.activity.vo.ActivityPosterVO;
import com.xingong.activitymanage.activity.vo.ActivityStatsVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.util.ExcelExportUtils;
import com.xingong.activitymanage.system.file.FileAccessService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;

import java.util.ArrayList;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 活动基础管理接口
 */
@RestController
@RequestMapping("/api/activity")
public class ActivityController {

    @org.springframework.beans.factory.annotation.Autowired
    private com.xingong.activitymanage.activity.service.ScopedActivityQueries scoped;
    private boolean custom(){return DynamicAccess.custom(com.xingong.activitymanage.common.security.SecurityUtils.getLoginUser().activeWorkspace);}
    private final ActivityService activityService;
    private final ActivityPosterService activityPosterService;
    private final ActivityOwnerService activityOwnerService;
    private final FileAccessService fileAccessService;

    public ActivityController(ActivityService activityService,
                              ActivityPosterService activityPosterService,
                              ActivityOwnerService activityOwnerService,
                              FileAccessService fileAccessService) {
        this.activityService = activityService;
        this.activityPosterService = activityPosterService;
        this.activityOwnerService = activityOwnerService;
        this.fileAccessService = fileAccessService;
    }

    @PostMapping
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Long> create(@Valid @RequestBody ActivityCreateDTO dto) {
        return Result.success("新增成功", activityService.create(dto));
    }

    @PutMapping("/{id}")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    @RequiresPermission("activity:update")
    public Result<Void> update(@PathVariable Long id, @RequestBody ActivityUpdateDTO dto) {
        if(custom()){
            scoped.require("activity:update",id);
            if(dto.getHostOrganizationId()!=null||dto.getUndertakingOrganizationIds()!=null)throw DynamicAccess.denied();
        }
        activityService.update(id, dto);
        return Result.success();
    }

    /**
     * 存量活动 AI 兴趣标签补全保存：只更新兴趣标签关联，
     * 不修改活动字段/状态，不触发审核、通知或报名数据变更。
     */
    @PutMapping("/{id}/interest-tags")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Void> updateInterestTags(@PathVariable Long id,
                                           @Valid @RequestBody ActivityInterestTagSaveDTO dto) {
        activityService.updateInterestTags(id, dto.getInterestTagIds());
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Void> delete(@PathVariable Long id) {
        activityService.delete(id);
        return Result.success();
    }

    @GetMapping("/page")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT}, activityAdmin = true)
    @RequiresPermission("activity:view")
    public Result<?> page(ActivityQuery query) {
        if(custom())return Result.success(scoped.page(query));
        PageResult<ActivityVO> page = activityService.page(query);
        fileAccessService.signPosterUrls(page.getRows());
        return Result.success(page);
    }

    /**
     * 按当前列表筛选条件导出 Excel（XLSX）。权限、可见范围与列表完全一致：
     * 管理员导出全部，负责人仅导出本人创建的活动。
     */
    @GetMapping("/export")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    @RequiresPermission("activity:export")
    public ResponseEntity<byte[]> export(ActivityQuery query) {
        if(custom())return scoped.export(query);
        List<ActivityVO> rows = activityService.listForExport(query);
        if (rows.isEmpty()) {
            throw new BusinessException("当前筛选条件下没有可导出的数据");
        }
        return ExcelExportUtils.xlsx("活动列表", EXPORT_HEADERS, toExportRows(rows),
                "活动列表", "activity-list.xlsx");
    }

    private static final String[] EXPORT_HEADERS = {
            "活动ID", "活动名称", "活动类型", "主办组织", "承办组织", "负责人", "活动状态", "最近审核结果",
            "活动开始时间", "活动结束时间", "报名开始时间", "报名截止时间",
            "活动地点", "人数上限", "当前有效报名数", "创建时间", "取消原因"
    };

    private static List<Object[]> toExportRows(List<ActivityVO> rows) {
        List<Object[]> result = new ArrayList<>(rows.size());
        for (ActivityVO row : rows) {
            result.add(new Object[]{
                    row.getId(),
                    row.getActivityName(),
                    row.getTypeName(),
                    row.getHostOrganizationName(),
                    String.join("、", row.getUndertakingOrganizations().stream().map(ActivityVO.Undertaking::orgName).toList()),
                    row.getCreatorName(),
                    statusText(row.getStatus()),
                    auditText(row.getLatestAuditResult()),
                    ExcelExportUtils.formatMinute(row.getStartTime()),
                    ExcelExportUtils.formatMinute(row.getEndTime()),
                    ExcelExportUtils.formatMinute(row.getSignupStartTime()),
                    ExcelExportUtils.formatMinute(row.getSignupEndTime()),
                    row.getLocation(),
                    row.getMaxParticipants() != null && row.getMaxParticipants() == 0
                            ? "不限制" : row.getMaxParticipants(),
                    row.getCurrentRegistrationCount(),
                    ExcelExportUtils.formatTime(row.getCreateTime()),
                    row.getCancelReason()
            });
        }
        return result;
    }

    private static String statusText(Integer status) {
        return status == null ? "未知" : com.xingong.activitymanage.activity.constant.ActivityStatus.statusName(status);
    }

    private static String auditText(Integer auditResult) {
        if (auditResult == null) {
            return "未审核";
        }
        return auditResult == 1 ? "审核通过" : "审核驳回";
    }

    @GetMapping("/{id}")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT}, activityAdmin = true)
    @RequiresPermission("activity:view")
    public Result<?> getDetail(@PathVariable Long id) {
        if(custom())return Result.success(scoped.detail(id));
        ActivityDetailVO detail = activityService.getDetail(id);
        fileAccessService.signPosterUrl(detail);
        return Result.success(detail);
    }

    // ==================== 活动海报 ====================

    /**
     * 上传活动海报文件（jpg/png/webp，≤5MB）。
     * 只返回文件信息，不绑定活动；创建活动时可用 posterFileId 一并提交，
     * 已有活动使用 PUT /{id}/poster 绑定或替换。
     */
    @PostMapping("/poster/upload")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<ActivityPosterVO> uploadPoster(@RequestParam("file") MultipartFile file) {
        ActivityPosterVO vo = activityPosterService.upload(file);
        vo.setUrl(fileAccessService.signedUrl(vo.getFileId()));
        return Result.success("上传成功", vo);
    }

    /** 删除尚未绑定活动的海报文件（创建页取消/换图时清理孤儿文件） */
    @DeleteMapping("/poster/{fileId}")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Void> deleteUnattachedPoster(@PathVariable Long fileId) {
        activityPosterService.deleteUnattached(fileId);
        return Result.success();
    }

    /** 绑定或替换活动海报（管理员全部；负责人仅本人活动） */
    @PutMapping("/{id}/poster")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Void> attachPoster(@PathVariable Long id, @Valid @RequestBody ActivityPosterDTO dto) {
        activityPosterService.attach(id, dto.getFileId());
        return Result.success();
    }

    /** 移除活动海报（管理员全部；负责人仅本人活动） */
    @DeleteMapping("/{id}/poster")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Void> removePoster(@PathVariable Long id) {
        activityPosterService.remove(id);
        return Result.success();
    }

    @GetMapping("/{id}/conditions")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT}, activityAdmin = true)
    public Result<ActivityConditionVO> getConditions(@PathVariable Long id) {
        return Result.success(activityService.getConditions(id));
    }

    /**
     * 条件配置页所需的专业/年级/班级/技能字典。
     * 组织管理接口仍是 ADMIN-only，此处仅下发配置条件所需的选项数据，
     * 使负责人能够打开自己的活动条件配置页。
     */
    @GetMapping("/condition/options")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<ActivityConditionOptionVO> conditionOptions() {
        return Result.success(activityService.getConditionOptions());
    }

    @PutMapping("/{id}/conditions")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Void> saveConditions(@PathVariable Long id, @RequestBody ActivityConditionDTO dto) {
        activityService.saveConditions(id, dto);
        return Result.success();
    }

    @PostMapping("/{id}/submit")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Void> submit(@PathVariable Long id) {
        activityService.submit(id);
        return Result.success();
    }

    @PostMapping("/{id}/publish")
    @RequiresRole(Constants.ROLE_ACTIVITY_OWNER)
    public Result<Void> publish(@PathVariable Long id) {
        activityService.publish(id);
        return Result.success();
    }

    @PostMapping("/{id}/audit")
    @RequiresRole(value={},activityAdmin=true)
    public Result<Void> audit(@PathVariable Long id, @Valid @RequestBody ActivityAuditDTO dto) {
        activityService.audit(id, dto);
        return Result.success();
    }

    @PostMapping("/{id}/cancel")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Void> cancel(@PathVariable Long id, @Valid @RequestBody ActivityCancelDTO dto) {
        activityService.cancel(id, dto);
        return Result.success();
    }

    /** 活动延期（独立操作） */
    @PostMapping("/{id}/postpone")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Void> postpone(@PathVariable Long id, @Valid @RequestBody ActivityPostponeDTO dto) {
        throw new com.xingong.activitymanage.common.exception.BusinessException("请从活动变更申请办理改期");
    }

    /** 关键信息变更（地点/时间/报名截止/人数/报名条件） */
    @PostMapping("/{id}/change")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Void> changeKeyInfo(@PathVariable Long id, @Valid @RequestBody ActivityKeyChangeDTO dto) {
        throw new com.xingong.activitymanage.common.exception.BusinessException("请从活动变更申请办理");
    }

    /** 归档（已结束/已取消 → 已归档） */
    @PostMapping("/{id}/archive")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<Void> archive(@PathVariable Long id) {
        activityService.archive(id);
        return Result.success();
    }

    /** 变更历史（管理员/活动负责人） */
    @GetMapping("/{id}/changes")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<List<ActivityChangeVO>> changes(@PathVariable Long id) {
        return Result.success(activityService.changes(id));
    }

    /** 活动状态统计（管理员=全部，负责人=自己创建） */
    @GetMapping("/stats")
    @RequiresRole(value = {Constants.ROLE_ACTIVITY_OWNER}, activityAdmin = true)
    public Result<ActivityStatsVO> stats() {
        return Result.success(activityService.stats());
    }

    /** 可选活动负责人（启用且具有 ACTIVITY_OWNER 角色） */
    @GetMapping("/owner/candidates")
    @RequiresRole(value={},activityAdmin=true)
    public Result<List<ActivityOwnerCandidateVO>> ownerCandidates(
            @RequestParam(required = false) String keyword) {
        return Result.success(activityOwnerService.listCandidates(keyword));
    }

    /** 管理员指派/更换活动负责人 */
    @PutMapping("/{id}/owner")
    @RequiresRole(value={},activityAdmin=true)
    public Result<ActivityOwnerChangeResultVO> changeOwner(@PathVariable Long id,
                                                           @Valid @RequestBody ActivityOwnerChangeDTO dto) {
        return Result.success(activityOwnerService.changeOwner(id, dto));
    }

    /** 负责人变更历史（管理员可查全部；负责人仅可查本人活动） */
    @GetMapping("/{id}/owner/history")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<List<ActivityOwnerChangeVO>> ownerHistory(@PathVariable Long id) {
        return Result.success(activityOwnerService.history(id));
    }
}
