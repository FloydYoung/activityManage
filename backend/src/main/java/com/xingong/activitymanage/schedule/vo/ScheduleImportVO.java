package com.xingong.activitymanage.schedule.vo;

/**
 * 课表导入结果响应对象
 */
public class ScheduleImportVO {

    private Long importId;
    private Integer importStatus;
    private Integer totalCount;
    private Integer successCount;
    private Integer failCount;
    private String errorMessage;

    public Long getImportId() {
        return importId;
    }

    public void setImportId(Long importId) {
        this.importId = importId;
    }

    public Integer getImportStatus() {
        return importStatus;
    }

    public void setImportStatus(Integer importStatus) {
        this.importStatus = importStatus;
    }

    public Integer getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(Integer totalCount) {
        this.totalCount = totalCount;
    }

    public Integer getSuccessCount() {
        return successCount;
    }

    public void setSuccessCount(Integer successCount) {
        this.successCount = successCount;
    }

    public Integer getFailCount() {
        return failCount;
    }

    public void setFailCount(Integer failCount) {
        this.failCount = failCount;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    /** 导入状态文案 */
    public String getStatusName() {
        if (importStatus == null) {
            return null;
        }
        switch (importStatus) {
            case 0: return "待处理";
            case 1: return "处理中";
            case 2: return "成功";
            case 3: return "部分成功";
            case 4: return "失败";
            default: return "未知";
        }
    }
}
