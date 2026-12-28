package com.xingong.activitymanage.system.vo;

import java.util.List;

/**
 * 学生综合档案：账号与学籍关联信息。
 *
 * <p>只读展示，不自动修复任何异常关联。</p>
 */
public class StudentAccountVO {

    private Long userId;
    private String username;
    /** 账号持有的全部角色编码（如 STUDENT / ACTIVITY_OWNER） */
    private List<String> roleCodes;
    /** 账号持有的全部角色名称 */
    private List<String> roleNames;
    /** 是否持有 STUDENT 角色 */
    private boolean studentRole;
    /** 账号启用状态：1=启用，0=停用 */
    private Integer userStatus;
    /** 是否处于首次登录强制改密状态 */
    private boolean mustChangePassword;
    /** 登录账号与学号是否完全一致（区分大小写） */
    private boolean usernameMatchesStudentNo;
    /** 关联异常说明；为空表示未发现异常 */
    private List<String> anomalies;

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

    public List<String> getRoleCodes() {
        return roleCodes;
    }

    public void setRoleCodes(List<String> roleCodes) {
        this.roleCodes = roleCodes;
    }

    public List<String> getRoleNames() {
        return roleNames;
    }

    public void setRoleNames(List<String> roleNames) {
        this.roleNames = roleNames;
    }

    public boolean isStudentRole() {
        return studentRole;
    }

    public void setStudentRole(boolean studentRole) {
        this.studentRole = studentRole;
    }

    public Integer getUserStatus() {
        return userStatus;
    }

    public void setUserStatus(Integer userStatus) {
        this.userStatus = userStatus;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public void setMustChangePassword(boolean mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }

    public boolean isUsernameMatchesStudentNo() {
        return usernameMatchesStudentNo;
    }

    public void setUsernameMatchesStudentNo(boolean usernameMatchesStudentNo) {
        this.usernameMatchesStudentNo = usernameMatchesStudentNo;
    }

    public List<String> getAnomalies() {
        return anomalies;
    }

    public void setAnomalies(List<String> anomalies) {
        this.anomalies = anomalies;
    }
}
