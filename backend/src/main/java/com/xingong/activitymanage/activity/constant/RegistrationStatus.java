package com.xingong.activitymanage.activity.constant;

/**
 * 报名状态（registration.status）
 *
 * <p>0/1 为历史既有语义，2 为活动延期后新增的「待确认」。</p>
 *
 * <p>人数上限统计只计入 {@link #REGISTERED}；待确认与已取消均不占名额。</p>
 */
public final class RegistrationStatus {

    /** 已取消 */
    public static final int CANCELLED = 0;
    /** 已报名（有效） */
    public static final int REGISTERED = 1;
    /** 待确认（活动延期后等待学生确认是否继续参加） */
    public static final int PENDING_CONFIRM = 2;

    private RegistrationStatus() {
    }

    public static String statusName(Integer status) {
        if (status == null) {
            return "未报名";
        }
        switch (status) {
            case CANCELLED:
                return "已取消";
            case REGISTERED:
                return "已报名";
            case PENDING_CONFIRM:
                return "待确认";
            default:
                return "未知";
        }
    }
}
