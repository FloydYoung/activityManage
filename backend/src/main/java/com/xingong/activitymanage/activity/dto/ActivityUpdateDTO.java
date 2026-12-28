package com.xingong.activitymanage.activity.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 活动修改请求（字段均可为空，由 Service 依据状态决定可修改范围）
 */
public class ActivityUpdateDTO {

    private Long hostOrganizationId;
    public Long getHostOrganizationId() { return hostOrganizationId; }
    public void setHostOrganizationId(Long hostOrganizationId) { this.hostOrganizationId = hostOrganizationId; }

    private List<Long> undertakingOrganizationIds;
    public List<Long> getUndertakingOrganizationIds() { return undertakingOrganizationIds; }
    public void setUndertakingOrganizationIds(List<Long> undertakingOrganizationIds) { this.undertakingOrganizationIds = undertakingOrganizationIds; }

    private String activityName;
    private Long typeId;
    private String description;
    private String location;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime signupStartTime;
    private LocalDateTime signupEndTime;
    private Integer maxParticipants;

    /**
     * 活动兴趣标签ID；null 表示本次不修改，空数组表示清空。
     * 仅草稿状态可修改，且只接受公共有效兴趣标签。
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

    public List<Long> getInterestTagIds() {
        return interestTagIds;
    }

    public void setInterestTagIds(List<Long> interestTagIds) {
        this.interestTagIds = interestTagIds;
    }
}
