package com.xingong.activitymanage.activity.vo;

import java.time.LocalDateTime;

/**
 * 活动负责人变更历史（由 activity_change_log 中 OWNER_ASSIGN/OWNER_TRANSFER 记录解析）。
 */
public class ActivityOwnerChangeVO {

    private Long id;
    private Long activityId;
    private String activityName;
    private Long oldOwnerId;
    private String oldOwnerUsername;
    private String oldOwnerName;
    private Long newOwnerId;
    private String newOwnerUsername;
    private String newOwnerName;
    private Long operatorId;
    private String operatorName;
    private String changeType;
    private String reason;
    private LocalDateTime createTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public String getActivityName() {
        return activityName;
    }

    public void setActivityName(String activityName) {
        this.activityName = activityName;
    }

    public Long getOldOwnerId() {
        return oldOwnerId;
    }

    public void setOldOwnerId(Long oldOwnerId) {
        this.oldOwnerId = oldOwnerId;
    }

    public String getOldOwnerUsername() {
        return oldOwnerUsername;
    }

    public void setOldOwnerUsername(String oldOwnerUsername) {
        this.oldOwnerUsername = oldOwnerUsername;
    }

    public String getOldOwnerName() {
        return oldOwnerName;
    }

    public void setOldOwnerName(String oldOwnerName) {
        this.oldOwnerName = oldOwnerName;
    }

    public Long getNewOwnerId() {
        return newOwnerId;
    }

    public void setNewOwnerId(Long newOwnerId) {
        this.newOwnerId = newOwnerId;
    }

    public String getNewOwnerUsername() {
        return newOwnerUsername;
    }

    public void setNewOwnerUsername(String newOwnerUsername) {
        this.newOwnerUsername = newOwnerUsername;
    }

    public String getNewOwnerName() {
        return newOwnerName;
    }

    public void setNewOwnerName(String newOwnerName) {
        this.newOwnerName = newOwnerName;
    }

    public Long getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
    }

    public String getOperatorName() {
        return operatorName;
    }

    public void setOperatorName(String operatorName) {
        this.operatorName = operatorName;
    }

    public String getChangeType() {
        return changeType;
    }

    public void setChangeType(String changeType) {
        this.changeType = changeType;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    /** 历史记录展示用操作类型名称 */
    public String getChangeTypeName() {
        return "OWNER_ASSIGN".equals(changeType) ? "首次指派" : "负责人转交";
    }
}
