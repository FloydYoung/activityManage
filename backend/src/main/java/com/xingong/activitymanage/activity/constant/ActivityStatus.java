package com.xingong.activitymanage.activity.constant;

/**
 * 活动状态与审核结果常量（状态机集中定义，业务校验统一在 Service 层使用）
 */
public final class ActivityStatus {

    /** 状态：草稿 */
    public static final int DRAFT = 0;
    /** 状态：待审核 */
    public static final int PENDING = 1;
    /** 状态：已发布 */
    public static final int PUBLISHED = 2;
    /** 状态：进行中 */
    public static final int IN_PROGRESS = 3;
    /** 状态：已结束 */
    public static final int ENDED = 4;
    /** 状态：已取消 */
    public static final int CANCELLED = 5;
    /** 状态：已归档（已结束后的数据整理完成态，禁止再修改业务数据） */
    public static final int ARCHIVED = 6;

    /** 审核结果：通过 */
    public static final int AUDIT_APPROVED = 1;
    /** 审核结果：驳回 */
    public static final int AUDIT_REJECTED = 2;

    /** 最大参与人数：0 表示不限制 */
    public static final int MAX_PARTICIPANTS_UNLIMITED = 0;

    private ActivityStatus() {
    }

    /** 状态是否合法 */
    public static boolean isValid(int status) {
        return status >= DRAFT && status <= ARCHIVED;
    }

    /** 状态中文名 */
    public static String statusName(Integer status) {
        if (status == null) {
            return null;
        }
        switch (status) {
            case DRAFT:
                return "草稿";
            case PENDING:
                return "待审核";
            case PUBLISHED:
                return "已发布";
            case IN_PROGRESS:
                return "进行中";
            case ENDED:
                return "已结束";
            case CANCELLED:
                return "已取消";
            case ARCHIVED:
                return "已归档";
            default:
                return "未知";
        }
    }
}
