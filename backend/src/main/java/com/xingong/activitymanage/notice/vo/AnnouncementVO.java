package com.xingong.activitymanage.notice.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 公告列表/详情。
 */
public class AnnouncementVO {

    private Long id;
    private String title;
    private String content;
    private Long senderId;
    private String senderName;
    private String targetScope;
    private List<Long> targetIds;
    /** 数据库原始 JSON 文本，仅用于内部解析，不对外输出 */
    private String targetIdsText;
    private String targetDesc;
    private Integer status;
    private Integer recipientCount;
    private Integer storedRecipientCount;
    private Integer readCount;
    private Integer unreadCount;
    private Double readRate;
    private Boolean recipientCountMismatch;
    private LocalDateTime sentAt;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Long getSenderId() {
        return senderId;
    }

    public void setSenderId(Long senderId) {
        this.senderId = senderId;
    }

    public String getSenderName() {
        return senderName;
    }

    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }

    public String getTargetScope() {
        return targetScope;
    }

    public void setTargetScope(String targetScope) {
        this.targetScope = targetScope;
    }

    public List<Long> getTargetIds() {
        return targetIds;
    }

    public void setTargetIds(List<Long> targetIds) {
        this.targetIds = targetIds;
    }

    @JsonIgnore
    public String getTargetIdsText() {
        return targetIdsText;
    }

    public void setTargetIdsText(String targetIdsText) {
        this.targetIdsText = targetIdsText;
    }

    public String getTargetDesc() {
        return targetDesc;
    }

    public void setTargetDesc(String targetDesc) {
        this.targetDesc = targetDesc;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Integer getRecipientCount() {
        return recipientCount;
    }

    public void setRecipientCount(Integer recipientCount) {
        this.recipientCount = recipientCount;
    }

    public Integer getStoredRecipientCount() {
        return storedRecipientCount;
    }

    public void setStoredRecipientCount(Integer storedRecipientCount) {
        this.storedRecipientCount = storedRecipientCount;
    }

    public Integer getReadCount() {
        return readCount;
    }

    public void setReadCount(Integer readCount) {
        this.readCount = readCount;
    }

    public Integer getUnreadCount() {
        return unreadCount;
    }

    public void setUnreadCount(Integer unreadCount) {
        this.unreadCount = unreadCount;
    }

    public Double getReadRate() {
        return readRate;
    }

    public void setReadRate(Double readRate) {
        this.readRate = readRate;
    }

    public Boolean getRecipientCountMismatch() {
        return recipientCountMismatch;
    }

    public void setRecipientCountMismatch(Boolean recipientCountMismatch) {
        this.recipientCountMismatch = recipientCountMismatch;
    }

    public LocalDateTime getSentAt() {
        return sentAt;
    }

    public void setSentAt(LocalDateTime sentAt) {
        this.sentAt = sentAt;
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
}
