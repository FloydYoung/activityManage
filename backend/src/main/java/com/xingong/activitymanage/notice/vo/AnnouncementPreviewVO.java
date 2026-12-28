package com.xingong.activitymanage.notice.vo;

import java.util.List;

/**
 * 公告接收范围预览结果。
 */
public class AnnouncementPreviewVO {

    private int recipientCount;
    private String targetDesc;
    private List<AnnouncementRecipientVO> samples;
    private List<Long> invalidTargetIds;

    public int getRecipientCount() {
        return recipientCount;
    }

    public void setRecipientCount(int recipientCount) {
        this.recipientCount = recipientCount;
    }

    public String getTargetDesc() {
        return targetDesc;
    }

    public void setTargetDesc(String targetDesc) {
        this.targetDesc = targetDesc;
    }

    public List<AnnouncementRecipientVO> getSamples() {
        return samples;
    }

    public void setSamples(List<AnnouncementRecipientVO> samples) {
        this.samples = samples;
    }

    public List<Long> getInvalidTargetIds() {
        return invalidTargetIds;
    }

    public void setInvalidTargetIds(List<Long> invalidTargetIds) {
        this.invalidTargetIds = invalidTargetIds;
    }
}
