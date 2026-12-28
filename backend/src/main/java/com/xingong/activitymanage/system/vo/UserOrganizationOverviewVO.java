package com.xingong.activitymanage.system.vo;

import java.util.List;

public record UserOrganizationOverviewVO(boolean student, Academic academic,
                                         List<UserOrganizationVO> memberships,
                                         List<UserOrganizationRoleVO> grants) {
    public record Academic(String studentNo, String majorName, Long collegeId, String collegeName,
                           Long departmentId, String departmentName) {}
}
