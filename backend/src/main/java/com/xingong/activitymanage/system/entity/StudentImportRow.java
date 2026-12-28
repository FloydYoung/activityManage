package com.xingong.activitymanage.system.entity;

import java.time.LocalDateTime;

/**
 * 学生名单导入明细；临时密码只保存 AES-GCM 密文。
 */
public class StudentImportRow {

    private Long id;
    private Long batchId;
    private Integer rowNum;
    private String studentNo;
    private String realName;
    private String phone;
    private String majorName;
    private String gradeName;
    private String className;
    private Long classId;
    private String status;
    private String message;
    private Long studentId;
    private Long userId;
    private String credentialCiphertext;
    private LocalDateTime credentialDownloadedAt;
    private LocalDateTime credentialDeletedAt;
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getBatchId() { return batchId; }
    public void setBatchId(Long batchId) { this.batchId = batchId; }
    public Integer getRowNum() { return rowNum; }
    public void setRowNum(Integer rowNum) { this.rowNum = rowNum; }
    public String getStudentNo() { return studentNo; }
    public void setStudentNo(String studentNo) { this.studentNo = studentNo; }
    public String getRealName() { return realName; }
    public void setRealName(String realName) { this.realName = realName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getMajorName() { return majorName; }
    public void setMajorName(String majorName) { this.majorName = majorName; }
    public String getGradeName() { return gradeName; }
    public void setGradeName(String gradeName) { this.gradeName = gradeName; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
    public Long getClassId() { return classId; }
    public void setClassId(Long classId) { this.classId = classId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getCredentialCiphertext() { return credentialCiphertext; }
    public void setCredentialCiphertext(String credentialCiphertext) { this.credentialCiphertext = credentialCiphertext; }
    public LocalDateTime getCredentialDownloadedAt() { return credentialDownloadedAt; }
    public void setCredentialDownloadedAt(LocalDateTime credentialDownloadedAt) { this.credentialDownloadedAt = credentialDownloadedAt; }
    public LocalDateTime getCredentialDeletedAt() { return credentialDeletedAt; }
    public void setCredentialDeletedAt(LocalDateTime credentialDeletedAt) { this.credentialDeletedAt = credentialDeletedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
