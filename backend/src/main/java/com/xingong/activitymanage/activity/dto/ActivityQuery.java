package com.xingong.activitymanage.activity.dto;

import com.xingong.activitymanage.common.dto.PageQuery;

import java.time.LocalDateTime;

/**
 * 活动分页查询条件
 */
public class ActivityQuery extends PageQuery {

    private Long hostOrganizationId;
    public Long getHostOrganizationId() { return hostOrganizationId; }
    public void setHostOrganizationId(Long hostOrganizationId) { this.hostOrganizationId = hostOrganizationId; }

    private Long undertakingOrganizationId;
    public Long getUndertakingOrganizationId() { return undertakingOrganizationId; }
    public void setUndertakingOrganizationId(Long undertakingOrganizationId) { this.undertakingOrganizationId = undertakingOrganizationId; }

    private String organizationName;
    public String getOrganizationName() { return organizationName; }
    public void setOrganizationName(String organizationName) { this.organizationName = organizationName; }

    // 无 JavaBean setter，外部请求不能注入管理范围；空集合表示无权查看任何组织。
    private java.util.Set<Long> visibleOrganizationIds;
    public java.util.Set<Long> getVisibleOrganizationIds() { return visibleOrganizationIds; }
    public void restrictOrganizations(java.util.Set<Long> ids) { visibleOrganizationIds = ids; }

    /** 活动名称模糊匹配 */
    private String keyword;

    /** 活动类型 */
    private Long typeId;

    /** 状态 */
    private Integer status;

    /** 创建人过滤（仅管理员可用，负责人/学生会被服务层覆盖或忽略） */
    private Long creatorId;
    private Long ownerOrganization;
    public Long getOwnerOrganization() { return ownerOrganization; }
    public void restrictOwnerOrganization(Long id) { ownerOrganization = id; }

    /** 活动开始时间下限 */
    private LocalDateTime startTime;

    /** 活动开始时间上限 */
    private LocalDateTime endTime;

    /**
     * 派生筛选：最近一次审核结果为驳回且活动当前处于草稿。
     * 不新增活动状态码，仅用于列表/导出筛选「审核未通过」。
     */
    private Boolean auditRejected;
    private Boolean awaitingPublication;
    public Boolean getAwaitingPublication() { return awaitingPublication; }
    public void setAwaitingPublication(Boolean value) { awaitingPublication = value; }

    /** 内部使用：可见最小状态（学生仅可见已发布及以上） */
    private Integer minStatus;

    /**
     * 列表排序：latest（默认，按活动 id 倒序）/ hot（按真实有效报名数倒序）。
     * 非法值按 latest 处理，不拼接任何前端传入的 SQL。
     */
    private String sort;

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public Long getTypeId() {
        return typeId;
    }

    public void setTypeId(Long typeId) {
        this.typeId = typeId;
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

    public Boolean getAuditRejected() {
        return auditRejected;
    }

    public void setAuditRejected(Boolean auditRejected) {
        this.auditRejected = auditRejected;
    }

    public Integer getMinStatus() {
        return minStatus;
    }

    public void setMinStatus(Integer minStatus) {
        this.minStatus = minStatus;
    }

    public String getSort() {
        return sort;
    }

    public void setSort(String sort) {
        this.sort = sort;
    }
}
