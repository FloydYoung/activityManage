package com.xingong.activitymanage.system.vo;

/**
 * 学生账号/学籍一致性检查结果（只读）。
 *
 * <p>只返回管理员处理异常所需的账号、学号、姓名和状态，
 * 不返回手机号、邮箱、密码等敏感信息。</p>
 */
public class StudentConsistencyIssueVO {

    /** 异常编码：STUDENT_ROLE_WITHOUT_STUDENT / STUDENT_WITHOUT_USER / ... */
    private String issueType;
    /** 异常中文名，由 Service 根据 issueType 填充 */
    private String issueName;

    private Long userId;
    private String username;
    private String realName;
    private Integer userStatus;

    private Long studentId;
    private String studentNo;

    /** 可读的异常说明 */
    private String detail;

    public String getIssueType() {
        return issueType;
    }

    public void setIssueType(String issueType) {
        this.issueType = issueType;
    }

    public String getIssueName() {
        return issueName;
    }

    public void setIssueName(String issueName) {
        this.issueName = issueName;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public Integer getUserStatus() {
        return userStatus;
    }

    public void setUserStatus(Integer userStatus) {
        this.userStatus = userStatus;
    }

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public String getStudentNo() {
        return studentNo;
    }

    public void setStudentNo(String studentNo) {
        this.studentNo = studentNo;
    }

    public String getDetail() {
        return detail;
    }

    public void setDetail(String detail) {
        this.detail = detail;
    }
}
