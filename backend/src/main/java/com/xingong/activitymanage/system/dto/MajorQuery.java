package com.xingong.activitymanage.system.dto;

public record MajorQuery(Long collegeId, Long departmentId, String majorCode,
                         String majorName, Boolean unassigned) {}
