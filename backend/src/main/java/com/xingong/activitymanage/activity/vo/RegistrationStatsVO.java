package com.xingong.activitymanage.activity.vo;

/**
 * 活动报名名单统计：有效 / 待确认 / 已取消。
 */
public class RegistrationStatsVO {
    public long forcedCount, selfCount;

    /** 全部报名记录数（含已取消，用于保留历史统计） */
    private long total;
    /** 有效报名（status=1） */
    private long registered;
    /** 延期后待确认（status=2） */
    private long pending;
    /** 已取消（status=0） */
    private long cancelled;

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public long getRegistered() {
        return registered;
    }

    public void setRegistered(long registered) {
        this.registered = registered;
    }

    public long getPending() {
        return pending;
    }

    public void setPending(long pending) {
        this.pending = pending;
    }

    public long getCancelled() {
        return cancelled;
    }

    public void setCancelled(long cancelled) {
        this.cancelled = cancelled;
    }
}
