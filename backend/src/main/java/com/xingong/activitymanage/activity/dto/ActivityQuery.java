package com.xingong.activitymanage.activity.dto;

import com.xingong.activitymanage.common.dto.PageQuery;

import java.time.LocalDateTime;

/**
 * 活动分页查询条件
 */
public class ActivityQuery extends PageQuery {

    /** 活动名称模糊匹配 */
    private String keyword;

    /** 活动类型 */
    private Long typeId;

    /** 状态 */
    private Integer status;

    /** 创建人过滤（仅管理员可用，负责人/学生会被服务层覆盖或忽略） */
    private Long creatorId;

    /** 活动开始时间下限 */
    private LocalDateTime startTime;

    /** 活动开始时间上限 */
    private LocalDateTime endTime;

    /** 内部使用：可见最小状态（学生仅可见已发布及以上） */
    private Integer minStatus;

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

    public Integer getMinStatus() {
        return minStatus;
    }

    public void setMinStatus(Integer minStatus) {
        this.minStatus = minStatus;
    }
}
