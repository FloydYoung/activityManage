package com.xingong.activitymanage.notice.constant;

/**
 * 站内通知类型
 */
public final class NoticeType {
    public static final String APPLICATION_SUBMITTED = "APPLICATION_SUBMITTED";
    public static final String APPLICATION_APPROVED = "APPLICATION_APPROVED";
    public static final String APPLICATION_REJECTED = "APPLICATION_REJECTED";
    public static final String APPLICATION_RETURNED = "APPLICATION_RETURNED";
    public static final String APPROVAL_PENDING = "APPROVAL_PENDING";
    public static final String APPROVAL_COMPLETED = "APPROVAL_COMPLETED";

    /** 活动审核通过 */
    public static final String ACTIVITY_APPROVED = "ACTIVITY_APPROVED";
    /** 活动审核驳回 */
    public static final String ACTIVITY_REJECTED = "ACTIVITY_REJECTED";
    /** 活动延期 */
    public static final String ACTIVITY_POSTPONED = "ACTIVITY_POSTPONED";
    /** 延期后报名转为待确认 */
    public static final String REGISTRATION_PENDING_CONFIRM = "REGISTRATION_PENDING_CONFIRM";
    /** 延期后因课程冲突自动取消报名 */
    public static final String REGISTRATION_AUTO_CANCELLED = "REGISTRATION_AUTO_CANCELLED";
    /** 活动取消 */
    public static final String ACTIVITY_CANCELLED = "ACTIVITY_CANCELLED";
    /** 活动关键信息变更 */
    public static final String ACTIVITY_CHANGED = "ACTIVITY_CHANGED";
    /** 活动负责人新指派 */
    public static final String ACTIVITY_OWNER_ASSIGNED = "ACTIVITY_OWNER_ASSIGNED";
    /** 活动负责人转交（新负责人收到） */
    public static final String ACTIVITY_OWNER_TRANSFERRED = "ACTIVITY_OWNER_TRANSFERRED";
    /** 活动负责人转交后原负责人收到 */
    public static final String ACTIVITY_OWNER_REMOVED = "ACTIVITY_OWNER_REMOVED";

    private NoticeType() {
    }
}
