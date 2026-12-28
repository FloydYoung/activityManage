package com.xingong.activitymanage.system.dto;

public record RoleAssignmentQuery(
        Long directoryId, Long baseId, Long userId, Long organizationId, Long assignmentId,
        String scope, String source, String status, Integer accountStatus, Boolean hasCustom, Boolean eligible,
        String keyword, String username, String realName, Integer page, Integer size,
        String operation, String operator, String fromDate, String toDate, Long historyId) {

    public int limit() { return Math.max(1, Math.min(100, size == null ? 10 : size)); }
    public long offset() { return Math.max(0L, (page == null ? 1L : page.longValue()) - 1) * limit(); }

    public RoleAssignmentQuery onlyUser(long id) {
        return new RoleAssignmentQuery(directoryId,baseId,id,organizationId,assignmentId,scope,source,status,
                null,null,null,null,null,null,page,size,null,null,null,null,null);
    }
}
