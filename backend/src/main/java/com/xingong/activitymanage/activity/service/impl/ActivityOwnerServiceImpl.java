package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.dto.ActivityOwnerChangeDTO;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.ActivityChangeLog;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.service.ActivityOwnerService;
import com.xingong.activitymanage.activity.vo.ActivityOwnerCandidateVO;
import com.xingong.activitymanage.activity.vo.ActivityOwnerChangeResultVO;
import com.xingong.activitymanage.activity.vo.ActivityOwnerChangeVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.notice.constant.NoticeType;
import com.xingong.activitymanage.notice.service.NoticeService;
import com.xingong.activitymanage.system.entity.SysRole;
import com.xingong.activitymanage.system.entity.SysUser;
import com.xingong.activitymanage.system.mapper.SysRoleMapper;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 活动负责人管理实现。
 *
 * <p>当前系统的活动负责人就是 activity.creator_id（活动列表与数据权限均以此字段为准），
 * 因此指派/转交实际更新 creator_id，不新增并行负责人字段。</p>
 */
@Service
public class ActivityOwnerServiceImpl implements ActivityOwnerService {

    private static final String CHANGE_OWNER_ASSIGN = "OWNER_ASSIGN";
    private static final String CHANGE_OWNER_TRANSFER = "OWNER_TRANSFER";
    private static final String FIELD_OWNER = "owner_id";
    private static final int CANDIDATE_LIMIT = 50;
    private static final int MAX_REASON_LENGTH = 500;
    private static final DateTimeFormatter NOTICE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ActivityMapper activityMapper;
    private final ActivityOrganizationService organizations;
    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final NoticeService noticeService;

    public ActivityOwnerServiceImpl(ActivityMapper activityMapper,
                                    SysUserMapper sysUserMapper,
                                    SysRoleMapper sysRoleMapper,
                                    NoticeService noticeService, ActivityOrganizationService organizations) {
        this.activityMapper = activityMapper;
        this.organizations = organizations;
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.noticeService = noticeService;
    }

    @Override
    public List<ActivityOwnerCandidateVO> listCandidates(String keyword) {
        return organizations.candidates(SecurityUtils.getLoginUser().getOrganizationContext().currentOrganizationId(), List.of(), keyword);
    }

    @Override
    @Transactional
    public ActivityOwnerChangeResultVO changeOwner(Long activityId, ActivityOwnerChangeDTO dto) {
        if (dto == null || dto.getOwnerId() == null) {
            throw new BusinessException("新负责人不能为空");
        }
        String reason = dto.getReason() == null ? null : dto.getReason().trim();
        if (reason == null || reason.isEmpty()) {
            throw new BusinessException("操作原因不能为空");
        }
        if (reason.length() > MAX_REASON_LENGTH) {
            throw new BusinessException("操作原因不能超过500字");
        }

        Activity activity = activityMapper.selectByIdForUpdate(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        if (!organizations.isOrganizationAdmin(activity))
            throw new BusinessException(403, "无权变更该组织的活动负责人");
        SysUser newOwner = sysUserMapper.selectById(dto.getOwnerId());
        if (newOwner == null) {
            throw new BusinessException("负责人账号不存在");
        }
        if (newOwner.getStatus() == null || newOwner.getStatus() != Constants.USER_STATUS_ENABLED) {
            throw new BusinessException("负责人账号已停用，不能指派");
        }
        if (!hasOwnerRole(newOwner.getId())) {
            throw new BusinessException("该账号不具备活动负责人角色，不能指派");
        }
        if (Objects.equals(activity.getCreatorId(), newOwner.getId())) {
            throw new BusinessException("该账号已是当前活动负责人");
        }

        organizations.validateTransfer(activityId, newOwner.getId());
        Long oldOwnerId = activity.getCreatorId();
        SysUser oldOwner = oldOwnerId == null ? null : sysUserMapper.selectById(oldOwnerId);
        int priorChanges = activityMapper.countOwnerChangeLogs(activityId);
        // 变更日志沿用现有分类；通知语义额外区分首次指派和真实转交。
        String changeType = priorChanges == 0 ? CHANGE_OWNER_ASSIGN : CHANGE_OWNER_TRANSFER;
        boolean transfer = priorChanges > 0 || hasOwnerRole(oldOwnerId);

        activityMapper.updateCreatorId(activityId, newOwner.getId());

        ActivityChangeLog log = new ActivityChangeLog();
        log.setActivityId(activityId);
        log.setBatchNo("OWNER" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        log.setChangeType(changeType);
        log.setFieldName(FIELD_OWNER);
        log.setOldValue(oldOwnerId == null ? null : String.valueOf(oldOwnerId));
        log.setNewValue(String.valueOf(newOwner.getId()));
        log.setReason(reason);
        log.setOperatorId(SecurityUtils.getUserId());
        activityMapper.insertChangeLog(log);

        LocalDateTime changeTime = LocalDateTime.now();
        String changeTimeText = changeTime.format(NOTICE_TIME_FORMAT);
        String operatorName = currentOperatorName();
        String newOwnerName = displayName(newOwner);
        String oldOwnerName = oldOwner == null ? null : displayName(oldOwner);

        int sent = 0;
        int failed = 0;
        String newNoticeType = transfer ? NoticeType.ACTIVITY_OWNER_TRANSFERRED
                : NoticeType.ACTIVITY_OWNER_ASSIGNED;
        String newNoticeTitle = transfer ? "活动负责人转交" : "活动负责人指派";
        StringBuilder newContent = new StringBuilder();
        newContent.append("活动《").append(activity.getActivityName()).append("》已由操作人")
                .append(operatorName).append("于").append(changeTimeText);
        if (transfer && oldOwnerName != null) {
            newContent.append("从").append(oldOwnerName).append("转交给您");
        } else {
            newContent.append("指派给您");
        }
        newContent.append("，您现在已是该活动负责人。");
        if (noticeService.sendNow(newOwner.getId(), newNoticeType, newNoticeTitle,
                newContent.toString(), "ACTIVITY", activityId)) {
            sent++;
        } else {
            failed++;
        }

        if (transfer && oldOwner != null) {
            String oldContent = "活动《" + activity.getActivityName() + "》的负责人已由操作人"
                    + operatorName + "于" + changeTimeText + "转交给" + newOwnerName
                    + "，您已不再负责该活动。";
            if (noticeService.sendNow(oldOwner.getId(), NoticeType.ACTIVITY_OWNER_REMOVED,
                    "活动负责人变更", oldContent, "ACTIVITY", activityId)) {
                sent++;
            } else {
                failed++;
            }
        }

        ActivityOwnerChangeResultVO result = new ActivityOwnerChangeResultVO();
        result.setActivityId(activityId);
        result.setActivityName(activity.getActivityName());
        result.setOldOwnerId(oldOwnerId);
        result.setOldOwnerName(oldOwnerName);
        result.setNewOwnerId(newOwner.getId());
        result.setNewOwnerName(newOwnerName);
        result.setChangeType(changeType);
        result.setTransfer(transfer);
        result.setChangeTime(changeTimeText);
        ActivityOwnerChangeResultVO.NotificationResult notification =
                new ActivityOwnerChangeResultVO.NotificationResult();
        notification.setSentCount(sent);
        notification.setFailedCount(failed);
        notification.setSuccess(failed == 0 && sent > 0);
        if (notification.isSuccess()) {
            notification.setMessage(transfer && oldOwner != null
                    ? "已通知新负责人和原负责人" : "已通知新负责人");
        } else {
            notification.setMessage("负责人变更已完成，但站内通知发送失败");
        }
        result.setNotification(notification);
        return result;
    }

    private boolean hasOwnerRole(Long userId) {
        if (userId == null) {
            return false;
        }
        List<SysRole> roles = sysRoleMapper.selectRolesByUserId(userId);
        return roles != null && roles.stream()
                .anyMatch(role -> Constants.ROLE_ACTIVITY_OWNER.equals(role.getRoleCode()));
    }

    private String currentOperatorName() {
        SysUser operator = sysUserMapper.selectById(SecurityUtils.getUserId());
        return operator == null ? "管理员" : displayName(operator);
    }

    private String displayName(SysUser user) {
        if (user == null) {
            return "未知用户";
        }
        if (user.getRealName() != null && !user.getRealName().trim().isEmpty()) {
            return user.getRealName().trim();
        }
        return user.getUsername() == null ? "未知用户" : user.getUsername();
    }

    @Override
    public List<ActivityOwnerChangeVO> history(Long activityId) {
        Activity activity = activityMapper.selectById(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        boolean admin = organizations.isOrganizationAdmin(activity);
        boolean currentOwner = organizations.isAuthorizedOwner(activity);
        if (!admin && !currentOwner) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权查看该活动的负责人变更历史");
        }
        return activityMapper.selectOwnerChangeLogs(activityId);
    }
}
