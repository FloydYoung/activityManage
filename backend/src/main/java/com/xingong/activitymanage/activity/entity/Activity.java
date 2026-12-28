package com.xingong.activitymanage.activity.entity;

import java.time.LocalDateTime;

/**
 * 活动实体（activity）
 */
public class Activity {

    private Long id;
    private boolean forceParticipation;
    @jakarta.validation.constraints.Pattern(regexp="CHECK_IN_ONLY|CHECK_IN_OUT")
    private String attendanceMode = "CHECK_IN_ONLY";
    public String getAttendanceMode() { return attendanceMode; }
    public void setAttendanceMode(String mode) { attendanceMode = mode == null ? "CHECK_IN_ONLY" : mode; }

    public boolean isForceParticipation() { return forceParticipation; }
    public void setForceParticipation(boolean forceParticipation) { this.forceParticipation = forceParticipation; }

    private String activityName;
    private Long typeId;
    private String description;
    private String location;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime signupStartTime;
    private LocalDateTime signupEndTime;
    private Integer maxParticipants;
    private Integer status;
    private Long creatorId;
    private String cancelReason;
    private LocalDateTime archiveTime;
    /** 活动海报文件ID（sys_file.id），空表示未设置海报 */
    private Long posterFileId;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getActivityName() {
        return activityName;
    }

    public void setActivityName(String activityName) {
        this.activityName = activityName;
    }

    public Long getTypeId() {
        return typeId;
    }

    public void setTypeId(Long typeId) {
        this.typeId = typeId;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalDateTime startTime) {
        this.startTime = startTime == null ? null : startTime.withSecond(0).withNano(0);
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalDateTime endTime) {
        this.endTime = endTime == null ? null : endTime.withSecond(0).withNano(0);
    }

    public LocalDateTime getSignupStartTime() {
        return signupStartTime;
    }

    public void setSignupStartTime(LocalDateTime signupStartTime) {
        this.signupStartTime = signupStartTime == null ? null : signupStartTime.withSecond(0).withNano(0);
    }

    public LocalDateTime getSignupEndTime() {
        return signupEndTime;
    }

    public void setSignupEndTime(LocalDateTime signupEndTime) {
        this.signupEndTime = signupEndTime == null ? null : signupEndTime.withSecond(0).withNano(0);
    }

    public Integer getMaxParticipants() {
        return maxParticipants;
    }

    public void setMaxParticipants(Integer maxParticipants) {
        this.maxParticipants = maxParticipants;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(Long creatorId) {
        this.creatorId = creatorId;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }

    public LocalDateTime getArchiveTime() {
        return archiveTime;
    }

    public void setArchiveTime(LocalDateTime archiveTime) {
        this.archiveTime = archiveTime;
    }

    public Long getPosterFileId() {
        return posterFileId;
    }

    public void setPosterFileId(Long posterFileId) {
        this.posterFileId = posterFileId;
    }
}
