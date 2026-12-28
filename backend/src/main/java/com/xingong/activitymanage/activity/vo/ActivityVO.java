package com.xingong.activitymanage.activity.vo;

import com.xingong.activitymanage.activity.constant.ActivityStatus;

import java.time.LocalDateTime;

/**
 * 活动响应对象（含类型名、创建人姓名）
 */
public class ActivityVO {

    public record Undertaking(Long id, String orgName) {}

    private Long hostOrganizationId;
    public Long getHostOrganizationId() { return hostOrganizationId; }
    public void setHostOrganizationId(Long hostOrganizationId) { this.hostOrganizationId = hostOrganizationId; }

    private String hostOrganizationName;
    public String getHostOrganizationName() { return hostOrganizationName; }
    public void setHostOrganizationName(String hostOrganizationName) { this.hostOrganizationName = hostOrganizationName; }
    private java.util.List<Undertaking> undertakingOrganizations = java.util.List.of();
    public java.util.List<Undertaking> getUndertakingOrganizations() { return undertakingOrganizations; }
    public void setUndertakingOrganizations(java.util.List<Undertaking> value) { undertakingOrganizations = value; }

    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private Boolean managementAllowed;
    public Boolean getManagementAllowed() { return managementAllowed; }
    public void setManagementAllowed(Boolean managementAllowed) { this.managementAllowed = managementAllowed; }

    private Long id;
    private boolean forceParticipation;
    @jakarta.validation.constraints.Pattern(regexp="CHECK_IN_ONLY|CHECK_IN_OUT")
    private String attendanceMode = "CHECK_IN_ONLY";
    public String getAttendanceMode() { return attendanceMode; }
    public void setAttendanceMode(String mode) { attendanceMode = mode == null ? "CHECK_IN_ONLY" : mode; }
    public java.util.List<com.xingong.activitymanage.activity.mapper.ActivityMapper.TargetLabel> participationScopes = java.util.List.of();
    public boolean automaticallyRegistered;
    public com.xingong.activitymanage.activity.mapper.ActivityMapper.Participation participation;

    public boolean isForceParticipation() { return forceParticipation; }
    public void setForceParticipation(boolean forceParticipation) { this.forceParticipation = forceParticipation; }

    private String activityName;
    private Long typeId;
    private String typeName;
    private String description;
    private String location;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime signupStartTime;
    private LocalDateTime signupEndTime;
    private Integer maxParticipants;
    private Integer status;
    private String ownerStage;
    public String getOwnerStage() { return ownerStage; }
    public void setOwnerStage(String value) { ownerStage = value; }

    private boolean awaitingPublication;
    public boolean isAwaitingPublication(){ return awaitingPublication; }
    public void setAwaitingPublication(boolean value){ awaitingPublication=value; }
    private Long creatorId;
    private String creatorName;
    private String cancelReason;
    private LocalDateTime archiveTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    /** 活动海报文件ID（sys_file.id），空表示未设置海报 */
    private Long posterFileId;
    /** 活动海报访问地址（受控短期签名 URL /api/files/...），空表示未设置海报 */
    private String posterUrl;
    /** 当前有效报名数（registration.status=1），列表/导出使用 */
    private Long currentRegistrationCount;
    /** 最近一次审核结果：1=通过，2=驳回；无审核记录时为 null */
    private Integer latestAuditResult;
    /** 最近一次驳回原因，仅用于展示派生状态 */
    private String latestRejectReason;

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

    public String getTypeName() {
        return typeName;
    }

    public void setTypeName(String typeName) {
        this.typeName = typeName;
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
        this.startTime = startTime;
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalDateTime endTime) {
        this.endTime = endTime;
    }

    public LocalDateTime getSignupStartTime() {
        return signupStartTime;
    }

    public void setSignupStartTime(LocalDateTime signupStartTime) {
        this.signupStartTime = signupStartTime;
    }

    public LocalDateTime getSignupEndTime() {
        return signupEndTime;
    }

    public void setSignupEndTime(LocalDateTime signupEndTime) {
        this.signupEndTime = signupEndTime;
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

    public String getCreatorName() {
        return creatorName;
    }

    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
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

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }

    public Long getPosterFileId() {
        return posterFileId;
    }

    public void setPosterFileId(Long posterFileId) {
        this.posterFileId = posterFileId;
    }

    public String getPosterUrl() {
        return posterUrl;
    }

    public void setPosterUrl(String posterUrl) {
        this.posterUrl = posterUrl;
    }

    public Long getCurrentRegistrationCount() {
        return currentRegistrationCount;
    }

    public void setCurrentRegistrationCount(Long currentRegistrationCount) {
        this.currentRegistrationCount = currentRegistrationCount;
    }

    public Integer getLatestAuditResult() {
        return latestAuditResult;
    }

    public void setLatestAuditResult(Integer latestAuditResult) {
        this.latestAuditResult = latestAuditResult;
    }

    public String getLatestRejectReason() {
        return latestRejectReason;
    }

    public void setLatestRejectReason(String latestRejectReason) {
        this.latestRejectReason = latestRejectReason;
    }

    /** 状态中文名（计算属性，仅用于输出） */
    public String getStatusName() {
        return awaitingPublication ? "待发布" : ActivityStatus.statusName(status);
    }
}
