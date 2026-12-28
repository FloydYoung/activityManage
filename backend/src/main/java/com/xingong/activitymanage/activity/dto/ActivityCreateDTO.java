package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 活动新增请求
 */
public class ActivityCreateDTO {
    // 仅由已审批的立项快照赋值，禁止普通创建请求绑定。
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean forceParticipation;
    @jakarta.validation.constraints.Pattern(regexp="CHECK_IN_ONLY|CHECK_IN_OUT")
    private String attendanceMode = "CHECK_IN_ONLY";
    public String getAttendanceMode() { return attendanceMode; }
    public void setAttendanceMode(String mode) { attendanceMode = mode == null ? "CHECK_IN_ONLY" : mode; }

    public boolean isForceParticipation() { return forceParticipation; }
    public void setForceParticipation(boolean forceParticipation) { this.forceParticipation = forceParticipation; }


    @NotNull(message = "请选择主办组织")
    private Long hostOrganizationId;
    public Long getHostOrganizationId() { return hostOrganizationId; }
    public void setHostOrganizationId(Long hostOrganizationId) { this.hostOrganizationId = hostOrganizationId; }

    private List<Long> undertakingOrganizationIds;
    public List<Long> getUndertakingOrganizationIds() { return undertakingOrganizationIds; }
    public void setUndertakingOrganizationIds(List<Long> undertakingOrganizationIds) { this.undertakingOrganizationIds = undertakingOrganizationIds; }

    private Long ownerId;
    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }

    @NotBlank(message = "活动名称不能为空")
    private String activityName;

    @NotNull(message = "活动类型不能为空")
    private Long typeId;

    private String description;

    private String location;

    @NotNull(message = "开始时间不能为空")
    private LocalDateTime startTime;

    @NotNull(message = "结束时间不能为空")
    private LocalDateTime endTime;

    private LocalDateTime signupStartTime;

    @NotNull(message = "报名截止时间不能为空")
    private LocalDateTime signupEndTime;

    @NotNull(message = "最大参与人数不能为空")
    private Integer maxParticipants;

    /**
     * 活动海报文件ID（可选）。
     * 由 POST /api/activity/poster/upload 预先上传取得；为空表示不设置海报。
     */
    private Long posterFileId;

    /**
     * 活动兴趣标签ID（可选）。
     * 仅允许 tag_type=1、审核通过且启用的公共兴趣标签；
     * 与活动技能条件 activity_skill_condition 完全独立。
     */
    @Size(max = 20, message = "活动兴趣标签不能超过20个")
    private List<Long> interestTagIds;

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

    public Long getPosterFileId() {
        return posterFileId;
    }

    public void setPosterFileId(Long posterFileId) {
        this.posterFileId = posterFileId;
    }

    public List<Long> getInterestTagIds() {
        return interestTagIds;
    }

    public void setInterestTagIds(List<Long> interestTagIds) {
        this.interestTagIds = interestTagIds;
    }
}
