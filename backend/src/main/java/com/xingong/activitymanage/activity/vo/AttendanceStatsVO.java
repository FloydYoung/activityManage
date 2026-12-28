package com.xingong.activitymanage.activity.vo;

import java.math.BigDecimal;

/**
 * 签到统计响应对象
 */
public class AttendanceStatsVO {

    /** 有效报名人数（registration.status = 1） */
    private long registered;
    public String attendanceMode;
    public long checkedOut, missingCheckout, waitingCheckout, completed, manual, scanned;
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public BigDecimal checkoutRate;
    public BigDecimal completionRate;
    /** 已签到人数（仅有效报名对应的签到，按报名记录去重） */
    private long signed;
    /** 未签到人数 = registered - signed */
    private long unsigned;
    /** 签到率（百分比，保留 1 位小数；有效报名为 0 时为 0.0） */
    private BigDecimal rate;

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

    public BigDecimal getRate() {
        return rate;
    }

    public void setRate(BigDecimal rate) {
        this.rate = rate;
    }
}
