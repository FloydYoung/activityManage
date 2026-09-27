package com.xingong.activitymanage.activity.vo;

/**
 * 签到统计响应对象
 */
public class AttendanceStatsVO {

    /** 报名人数（registration.status = 1） */
    private long registered;
    /** 已签到人数 */
    private long signed;
    /** 未签到人数 */
    private long unsigned;

    public long getRegistered() {
        return registered;
    }

    public void setRegistered(long registered) {
        this.registered = registered;
    }

    public long getSigned() {
        return signed;
    }

    public void setSigned(long signed) {
        this.signed = signed;
    }

    public long getUnsigned() {
        return unsigned;
    }

    public void setUnsigned(long unsigned) {
        this.unsigned = unsigned;
    }
}
