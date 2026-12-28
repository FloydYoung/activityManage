package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.system.entity.UserOrganization;
import com.xingong.activitymanage.system.entity.UserOrganizationRole;
import com.xingong.activitymanage.system.mapper.*;
import com.xingong.activitymanage.system.service.UserOrganizationService;
import com.xingong.activitymanage.system.vo.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.xingong.activitymanage.common.security.SecurityUtils;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@Transactional
public class UserOrganizationServiceImpl implements UserOrganizationService {
    private static final Set<String> ASSIGNABLE = Set.of(Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, "FINANCE_APPROVER", "FINANCE_MANAGER");
    private final UserOrganizationMapper members;
    private final UserOrganizationRoleMapper grants;
    private final SysRoleMapper roles;
    private final SysUserMapper users;
    private final StudentMapper students;

    public UserOrganizationServiceImpl(UserOrganizationMapper members, UserOrganizationRoleMapper grants,
                                       SysRoleMapper roles, SysUserMapper users, StudentMapper students) {
        this.members = members;
        this.grants = grants;
        this.roles = roles;
        this.users = users;
        this.students = students;
    }

    @Override
    @Transactional(readOnly = true)
    public UserOrganizationOverviewVO overview(Long userId) {
        if (users.selectUserById(userId) == null) throw new BusinessException("用户不存在");
        boolean student = members.isStudent(userId);
        StudentVO profile = student ? students.selectByUserId(userId) : null;
        var academic = profile == null ? null : new UserOrganizationOverviewVO.Academic(
                profile.getStudentNo(), profile.getMajorName(), profile.getCollegeId(),
                profile.getCollegeName(), profile.getDepartmentId(), profile.getDepartmentName());
        return new UserOrganizationOverviewVO(student, academic, members.byUser(userId), grants.byUser(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserOrganizationRoleVO> userRoles(Long userId) {
        return grants.byUser(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserOrganizationVO> users(Long orgId) {
        return members.byOrganization(orgId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserOrganizationRoleVO> roles(Long orgId) {
        return grants.byOrganization(orgId);
    }

    // 先锁用户，即使还没有任何归属也能串行处理首次关联、主组织切换和组织授权。
    private List<UserOrganization> lock(Long userId) {
        if (members.lockUser(userId) == null) throw new BusinessException("用户不存在");
        if (members.isStudent(userId)) throw new BusinessException("学生组织由学籍确定，不能手工维护");
        return members.lockMemberships(userId);
    }

    private UserOrganization member(List<UserOrganization> list, Long orgId) {
        return list.stream().filter(m -> m.organizationId().equals(orgId)).findFirst()
                .orElseThrow(() -> new BusinessException("用户不属于该组织"));
    }

    private void enabled(Long orgId) {
        if (!Integer.valueOf(1).equals(members.lockOrgStatus(orgId)))
            throw new BusinessException("组织不存在或已停用");
    }

    private void available(List<UserOrganization> list, Long orgId) {
        enabled(orgId);
        if (list.stream().anyMatch(m -> m.organizationId().equals(orgId)))
            throw new BusinessException("已存在该组织归属，请勿重复添加");
    }

    private void update(UserOrganization m, Long orgId, int primary, int status) {
        if (members.update(new UserOrganization(m.id(), m.userId(), orgId, primary, status,
                m.createTime(), m.updateTime())) != 1) throw new BusinessException("组织归属已变化，请刷新");
    }

    @Override
    public void add(Long userId, Long orgId) {
        var list = lock(userId);
        available(list, orgId);
        int primary = list.stream().noneMatch(m -> m.status() == 1) ? 1 : 0;
        members.insert(new UserOrganization(null, userId, orgId, primary, 1, null, null));
    }

    @Override
    public void move(Long userId, Long orgId, Long targetId) {
        var list = lock(userId);
        var current = member(list, orgId);
        available(list, targetId);
        if (!grants.lockGrants(userId, orgId).isEmpty() || members.hasCustomAssignments(current.id()))
            throw new BusinessException("变更组织前请先撤销该组织下的全部授权");
        update(current, targetId, current.isPrimary(), current.status());
    }

    @Override
    public void setPrimary(Long userId, Long orgId) {
        var current = member(lock(userId), orgId);
        enabled(orgId);
        if (current.status() != 1) throw new BusinessException("请先恢复组织归属");
        if (current.isPrimary() == 1) return;
        members.clearPrimary(userId);
        update(current, orgId, 1, 1);
    }

    private List<UserOrganizationRole> checkDetach(List<UserOrganization> list, UserOrganization current) {
        var existing = grants.lockGrants(current.userId(), current.organizationId());
        if (existing.stream().anyMatch(g -> g.status() == 1))
            throw new BusinessException("请先停用或撤销该组织下的有效授权");
        if (current.isPrimary() == 1 && list.stream().anyMatch(m -> m.status() == 1 && m.isPrimary() == 0))
            throw new BusinessException("请先将其他有效归属设为主要组织");
        return existing;
    }

    @Override
    public void setStatus(Long userId, Long orgId, int status) {
        var list = lock(userId);
        var current = member(list, orgId);
        if (current.status() == status) return;
        if (status == 1) {
            enabled(orgId);
            int primary = list.stream().noneMatch(m -> m.status() == 1) ? 1 : 0;
            update(current, orgId, primary, 1);
        } else if (status == 0) {
            checkDetach(list, current);
            update(current, orgId, 0, 0);
        } else throw new BusinessException("归属状态无效");
    }

    @Override
    public void remove(Long userId, Long orgId) {
        var list = lock(userId);
        var current = member(list, orgId);
        if (members.hasCustomAssignments(current.id()))
            throw new BusinessException("移除组织归属前请先撤销该组织下的自定义角色授权");
        for (var disabled : checkDetach(list, current)) removeGrant(disabled);
        if (members.remove(userId, orgId) != 1) throw new BusinessException("组织归属已变化，请刷新");
    }

    private List<UserOrganizationRole> lockScope(Long userId, Long orgId, boolean requireActive) {
        var current = member(lock(userId), orgId);
        if (requireActive) {
            if (current.status() != 1) throw new BusinessException("请先恢复组织归属");
            enabled(orgId);
        }
        return grants.lockGrants(userId, orgId);
    }

    private UserOrganizationRole findGrant(List<UserOrganizationRole> list, Long grantId) {
        return list.stream().filter(g -> g.id().equals(grantId)).findFirst()
                .orElseThrow(() -> new BusinessException("该用户在此组织下没有此项授权"));
    }

    private void validateRole(List<UserOrganizationRole> list, Long grantId, Long roleId) {
        boolean allowed = roles.selectAll().stream()
                .anyMatch(r -> r.getId().equals(roleId) && ASSIGNABLE.contains(r.getRoleCode()));
        if (!allowed) throw new BusinessException("该角色不能用于组织授权");
        if (list.stream().anyMatch(g -> !g.id().equals(grantId) && g.roleId().equals(roleId)))
            throw new BusinessException("该组织已有此角色授权，请勿重复分配");
    }

    @Override
    public void grant(Long userId, Long orgId, Long roleId) {
        grant(userId,orgId,roleId,null);
    }

    private void validateExpiry(LocalDateTime end) {
        if (end!=null && !end.isAfter(LocalDateTime.now())) throw new BusinessException("授权到期时间必须晚于当前时间");
    }

    @Override
    public void grant(Long userId, Long orgId, Long roleId, LocalDateTime expiresAt) {
        grant(userId,orgId,roleId,expiresAt,null);
    }

    @Override
    public void grant(Long userId,Long orgId,Long roleId,LocalDateTime expiresAt,String remark) {
        validateExpiry(expiresAt);
        var list = lockScope(userId, orgId, true);
        validateRole(list, null, roleId);
        grants.insert(new UserOrganizationRole(null, userId, orgId, roleId, 1, null, null, expiresAt));
        grants.recordChange(orgId,userId,SecurityUtils.getUserId(),null,null,roleId,1,null,expiresAt,remark);
    }

    @Override
    public void changeRole(Long userId, Long orgId, Long grantId, Long roleId) {
        changeRole(userId,orgId,grantId,roleId,null,false);
    }

    @Override
    public void changeRole(Long userId, Long orgId, Long grantId, Long roleId, LocalDateTime expiresAt, boolean updateExpiry) {
        var list = lockScope(userId, orgId, true);
        var current = findGrant(list, grantId);
        validateRole(list, grantId, roleId);
        var end=updateExpiry ? expiresAt : current.expiresAt();
        validateExpiry(end);
        if (!roleId.equals(current.roleId()) || !java.util.Objects.equals(end,current.expiresAt()))
            updateGrant(current, roleId, current.status(),end);
    }

    @Override
    public void setRoleStatus(Long userId, Long orgId, Long grantId, int status) {
        if (status != 0 && status != 1) throw new BusinessException("授权状态无效");
        var list = lockScope(userId, orgId, status == 1);
        var current = findGrant(list, grantId);
        if (status == 1) { validateExpiry(current.expiresAt()); validateRole(list, grantId, current.roleId()); }
        if (current.status() != status) updateGrant(current, current.roleId(), status,current.expiresAt());
    }

    private void updateGrant(UserOrganizationRole g, Long roleId, int status,LocalDateTime end) {
        grants.recordChange(g.organizationId(),g.userId(),SecurityUtils.getUserId(),g.roleId(),g.status(),roleId,status,g.expiresAt(),end,null);
        if (grants.update(new UserOrganizationRole(g.id(), g.userId(), g.organizationId(), roleId, status,
                g.createTime(), g.updateTime(),end)) != 1) throw new BusinessException("组织授权已变化，请刷新");
    }

    @Override
    public void revoke(Long userId, Long orgId, Long grantId) {
        var current = findGrant(lockScope(userId, orgId, false), grantId);
        removeGrant(current);
    }

    private void removeGrant(UserOrganizationRole current) {
        grants.recordChange(current.organizationId(),current.userId(),SecurityUtils.getUserId(),
                current.roleId(),current.status(),null,null,current.expiresAt(),null,null);
        if (grants.revoke(current) != 1) throw new BusinessException("组织授权已变化，请刷新");
    }
}
