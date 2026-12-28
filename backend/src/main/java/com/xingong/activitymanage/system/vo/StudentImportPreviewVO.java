package com.xingong.activitymanage.system.vo;

import java.util.List;

/**
 * 学生名单导入预览结果。
 */
public class StudentImportPreviewVO {

    private String sessionId;
    private String expiresAt;
    private int total;
    private int importable;
    private int skipped;
    private int conflict;
    private int invalid;
    private List<StudentImportRowVO> rows;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(String expiresAt) {
        this.expiresAt = expiresAt;
    }

    public int getTotal() {
        return total;
    }

    public void setTotal(int total) {
        this.total = total;
    }

    public int getImportable() {
        return importable;
    }

    public void setImportable(int importable) {
        this.importable = importable;
    }

    public int getSkipped() {
        return skipped;
    }

    public void setSkipped(int skipped) {
        this.skipped = skipped;
    }

    public int getConflict() {
        return conflict;
    }

    public void setConflict(int conflict) {
        this.conflict = conflict;
    }

    public int getInvalid() {
        return invalid;
    }

    public void setInvalid(int invalid) {
        this.invalid = invalid;
    }

    public List<StudentImportRowVO> getRows() {
        return rows;
    }

    public void setRows(List<StudentImportRowVO> rows) {
        this.rows = rows;
    }
}
