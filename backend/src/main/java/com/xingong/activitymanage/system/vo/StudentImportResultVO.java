package com.xingong.activitymanage.system.vo;

import java.util.List;

/**
 * 学生名单导入执行结果。
 */
public class StudentImportResultVO {

    private String sessionId;
    private String status;
    private int total;
    private int success;
    private int skipped;
    private int failed;
    private boolean credentialsAvailable;
    private boolean failuresAvailable;
    private List<StudentImportResultRowVO> rows;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getTotal() {
        return total;
    }

    public void setTotal(int total) {
        this.total = total;
    }

    public int getSuccess() {
        return success;
    }

    public void setSuccess(int success) {
        this.success = success;
    }

    public int getSkipped() {
        return skipped;
    }

    public void setSkipped(int skipped) {
        this.skipped = skipped;
    }

    public int getFailed() {
        return failed;
    }

    public void setFailed(int failed) {
        this.failed = failed;
    }

    public boolean isCredentialsAvailable() {
        return credentialsAvailable;
    }

    public void setCredentialsAvailable(boolean credentialsAvailable) {
        this.credentialsAvailable = credentialsAvailable;
    }

    public boolean isFailuresAvailable() {
        return failuresAvailable;
    }

    public void setFailuresAvailable(boolean failuresAvailable) {
        this.failuresAvailable = failuresAvailable;
    }

    public List<StudentImportResultRowVO> getRows() {
        return rows;
    }

    public void setRows(List<StudentImportResultRowVO> rows) {
        this.rows = rows;
    }
}
