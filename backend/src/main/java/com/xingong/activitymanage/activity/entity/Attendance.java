package com.xingong.activitymanage.activity.entity;

import java.time.LocalDateTime;

/**
 * 活动签到实体（attendance）
 *
 * <p>一次报名（registration）仅能签到一次，由 attendance.registration_id 唯一约束保证。</p>
 */
public class Attendance {

    private Long id;
    public LocalDateTime checkoutTime;
    private Long registrationId;
    /** 签到时间 */
    private LocalDateTime checkTime;
    /** 签到操作人（sys_user.id；学生自助签到时为本人 user_id） */
    private Long operatorId;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getRegistrationId() {
        return registrationId;
    }

    public void setRegistrationId(Long registrationId) {
        this.registrationId = registrationId;
    }

    public LocalDateTime getCheckTime() {
        return checkTime;
    }

    public void setCheckTime(LocalDateTime checkTime) {
        this.checkTime = checkTime;
    }

    public Long getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
    }
}
