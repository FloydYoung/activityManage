import request from '@/utils/request'
const root = '/system/role-assignments'
// page, size (max 100), keyword (姓名或账号), organizationId, directoryId, accountStatus, hasCustom, eligible (排除本人、学生和停用账号), username, realName, userId
// {total,rows:[{userId,username,realName,accountStatus,organizations,primaryName,builtinNames,customNames,effectiveCount,lastGranted}]} 名称字段均为字符串
export const assignmentUsers = params => request.get(root + '/users', { params })
// page, size, scope GLOBAL/ORGANIZATION, source CUSTOM/BUILT_IN, keyword, organizationId, directoryId, baseId, userId, status, assignmentId
// {total,rows:[{id (内置组织为grantId),directoryId,baseId,scope,source,roleName,roleCode,userId,username,realName,accountStatus,primaryName,organizations,organizationId,orgName,orgType,isPrimary,dataScope,startsAt,endsAt,status,enabled,roleEnabled,actor,createdAt,updatedAt,remark,version,maxDataScope}]}
// status PENDING ACTIVE EXPIRING EXPIRED DISABLED REVOKED，筛选 ACTIVE 含 EXPIRING。内置组织 ACTIVITY_OWNER 无目录ID。
export const assignments = params => request.get(root, { params })
// 与assignments一样，自动限定本人
export const myAssignments = params => request.get(root + '/mine', { params })
// page,size,assignmentId,directoryId,baseId,userId,organizationId,scope,source
// {total,rows:[{id,operation,actor,username,roleName,roleCode,scope,orgName,beforeData,afterData,remark,createdAt}]} beforeData afterData 为JSON字符串
export const assignmentHistory = params => request.get(root + '/history', { params })
// {scope,userIds:[],directoryIds:[],organizationId?,dataScope?,startsAt?,endsAt?,remark?} 时间YYYY-MM-DDTHH:mm:ss
// 内置支持批量新增，内置全局仅永久，内置组织仅结束时间，不支持自定义范围，内置不与自定义混批。
export const grantRoles = data => request.post(root, data)
// 仅自定义：{version,operation:'EDIT'|'DISABLE'|'RESTORE'|'REVOKE',dataScope?,startsAt?,endsAt?,remark?}
export const changeGrant = (id, data) => request.put(root + '/' + id, data)
// {users,organizations,grantsCount,linkedUsers,linkedOrganizations,pendingCount,blockingCount}
export const roleImpact = directoryId => request.get(root + '/impact/' + directoryId)
