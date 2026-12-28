package com.xingong.activitymanage.activity.vo;

/**
 * 负责人指派/转交操作结果，供管理端展示新旧负责人和通知发送结果。
 */
public class ActivityOwnerChangeResultVO {

    private Long activityId;
    private String activityName;
    private Long oldOwnerId;
    private String oldOwnerName;
    private Long newOwnerId;
    private String newOwnerName;
    /** OWNER_ASSIGN / OWNER_TRANSFER（沿用现有变更日志类型） */
    private String changeType;
    /** 是否属于已有负责人的转交；首次指派为 false */
    private boolean transfer;
    private String changeTime;
    private NotificationResult notification;

    public Long getActivityId() { return activityId; }
    public void setActivityId(Long activityId) { this.activityId = activityId; }
    public String getActivityName() { return activityName; }
    public void setActivityName(String activityName) { this.activityName = activityName; }
    public Long getOldOwnerId() { return oldOwnerId; }
    public void setOldOwnerId(Long oldOwnerId) { this.oldOwnerId = oldOwnerId; }
    public String getOldOwnerName() { return oldOwnerName; }
    public void setOldOwnerName(String oldOwnerName) { this.oldOwnerName = oldOwnerName; }
    public Long getNewOwnerId() { return newOwnerId; }
    public void setNewOwnerId(Long newOwnerId) { this.newOwnerId = newOwnerId; }
    public String getNewOwnerName() { return newOwnerName; }
    public void setNewOwnerName(String newOwnerName) { this.newOwnerName = newOwnerName; }
    public String getChangeType() { return changeType; }
    public void setChangeType(String changeType) { this.changeType = changeType; }
    public boolean isTransfer() { return transfer; }
    public void setTransfer(boolean transfer) { this.transfer = transfer; }
    public String getChangeTime() { return changeTime; }
    public void setChangeTime(String changeTime) { this.changeTime = changeTime; }
    public NotificationResult getNotification() { return notification; }
    public void setNotification(NotificationResult notification) { this.notification = notification; }

    public static class NotificationResult {
        private boolean success;
        private int sentCount;
        private int failedCount;
        private String message;

        public boolean isSuccess() { return success; }
        public void setSuccess(boolean success) { this.success = success; }
        public int getSentCount() { return sentCount; }
        public void setSentCount(int sentCount) { this.sentCount = sentCount; }
        public int getFailedCount() { return failedCount; }
        public void setFailedCount(int failedCount) { this.failedCount = failedCount; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
    }
}
