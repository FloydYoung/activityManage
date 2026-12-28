package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.dto.AssignRoleDTO;
import com.xingong.activitymanage.system.dto.ResetPasswordDTO;
import com.xingong.activitymanage.system.dto.UserCreateDTO;
import com.xingong.activitymanage.system.dto.UserQuery;
import com.xingong.activitymanage.system.dto.UserStatusDTO;
import com.xingong.activitymanage.system.dto.UserUpdateDTO;
import com.xingong.activitymanage.system.entity.SysRole;
import com.xingong.activitymanage.system.entity.SysUser;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.mapper.SysRoleMapper;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import com.xingong.activitymanage.system.service.AuthService;
import com.xingong.activitymanage.system.service.UserService;
import com.xingong.activitymanage.system.vo.RoleVO;
import com.xingong.activitymanage.system.vo.UserRoleVO;
import com.xingong.activitymanage.system.vo.UserVO;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 系统用户服务实现
 */
@Service
public class UserServiceImpl implements UserService {

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final StudentMapper studentMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;

    public UserServiceImpl(SysUserMapper sysUserMapper,
                           SysRoleMapper sysRoleMapper,
                           StudentMapper studentMapper,
                           PasswordEncoder passwordEncoder,
                           AuthService authService) {
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.studentMapper = studentMapper;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
    }

    @Override
    public PageResult<UserVO> page(UserQuery query) {
        List<UserVO> list = sysUserMapper.selectUserList(query);
        long total = sysUserMapper.countUser(query);
        fillRoles(list);
        return PageResult.of(list, total);
    }

    @Override
    public UserVO getById(Long id) {
        UserVO vo = sysUserMapper.selectUserById(id);
        if (vo == null) {
            throw new BusinessException("用户不存在");
        }
        vo.setRoles(toRoleVOs(sysRoleMapper.selectRolesByUserId(id)));
        return vo;
    }

    @Override
    @Transactional
    public Long create(UserCreateDTO dto) {
        if (dto.getRoleIds()!=null && !dto.getRoleIds().isEmpty())
            throw new BusinessException("请先创建账号，再通过用户角色分配进行授权");
        if (sysUserMapper.selectByUsername(dto.getUsername()) != null) {
            throw new BusinessException("登录账号已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRealName(dto.getRealName());
        user.setPhone(dto.getPhone());
        user.setEmail(dto.getEmail());
        user.setStatus(Constants.USER_STATUS_ENABLED);
        sysUserMapper.insert(user);

        return user.getId();
    }

    @Override
    @Transactional
    public void update(Long id, UserUpdateDTO dto) {
        checkUserExists(id);
        SysUser user = new SysUser();
        user.setId(id);
        user.setRealName(dto.getRealName());
        user.setPhone(dto.getPhone());
        user.setEmail(dto.getEmail());
        sysUserMapper.update(user);
        authService.invalidateTokens(id);
    }

    @Override
    @Transactional
    public void updateStatus(Long id, UserStatusDTO dto) {
        if (dto.getStatus()==0) sysRoleMapper.protectAdministrator(id);
        SysUser target = checkUserExists(id);
        if (id.equals(SecurityUtils.getUserId())) {
            throw new BusinessException("不能停用当前登录账号");
        }
        // 重复设置同一状态保持幂等，不因历史数据/重复点击报错
        if (target.getStatus() != null && target.getStatus().equals(dto.getStatus())) {
            return;
        }
        if (Constants.USER_STATUS_DISABLED == dto.getStatus()) {
            // 学生账号（有 student 档案或 STUDENT 角色）停用只禁止登录，
            // 不删除/修改学生档案、报名、签到、课表、标签、评价等历史数据。
            // 非学生账号继续沿用原有业务关联检查，不扩大停用范围。
            boolean studentAccount = studentMapper.countByUserId(id) > 0
                    || hasStudentRole(id);
            if (!studentAccount) {
                List<String> refs = sysUserMapper.checkRefs(id);
                if (refs != null && !refs.isEmpty()) {
                    throw new BusinessException("该用户存在业务关联数据，无法停用");
                }
            }
        }
        sysUserMapper.updateStatus(id, dto.getStatus());
        if (Constants.USER_STATUS_DISABLED == dto.getStatus()) {
            authService.invalidateTokens(id);
        }
    }

    private boolean hasStudentRole(Long userId) {
        return sysRoleMapper.selectRolesByUserId(userId).stream()
                .anyMatch(role -> Constants.ROLE_STUDENT.equals(role.getRoleCode()));
    }

    @Override
    @Transactional
    public void resetPassword(Long id, ResetPasswordDTO dto) {
        checkUserExists(id);
        String newPassword = (dto.getPassword() == null || dto.getPassword().isBlank())
                ? Constants.DEFAULT_PASSWORD : dto.getPassword();
        sysUserMapper.updatePassword(id, passwordEncoder.encode(newPassword));
        // 管理员重置后，下次登录必须先修改密码
        authService.markPasswordChangeRequired(id);
        authService.invalidateTokens(id);
    }

    @Override
    public List<RoleVO> getRoles(Long id) {
        checkUserExists(id);
        return toRoleVOs(sysRoleMapper.selectRolesByUserId(id));
    }

    @Override
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void assignRoles(Long id, AssignRoleDTO dto) {
        var requested=dto.getRoleIds();
        var definitions=sysRoleMapper.selectAll();
        var desired=definitions.stream().filter(r->requested.contains(r.getId())).map(SysRole::getRoleCode).collect(Collectors.toSet());
        if (desired.size()!=requested.size() || !Set.of("ADMIN","ACTIVITY_OWNER","STUDENT").containsAll(desired))
            throw new BusinessException("只能分配不重复的内置全局角色");
        if (!desired.contains("ADMIN")) sysRoleMapper.protectAdministrator(id);
        // 与归属写入锁定同一用户，防止转为学生后遗留无法维护的手工归属。
        if (sysUserMapper.lockForRoleChange(id) == null) throw new BusinessException("用户不存在");
        if (id.equals(SecurityUtils.getUserId())) {
            throw new BusinessException("不能修改当前登录账号的角色");
        }
        var existing=sysRoleMapper.selectRolesByUserId(id);
        var previous=existing.stream().map(SysRole::getId).collect(Collectors.toSet());
        if(dto.getPreviousRoleIds()!=null && !previous.equals(new java.util.HashSet<>(dto.getPreviousRoleIds())))
            throw new BusinessException("角色已变化，请刷新后再操作");
        if(previous.equals(new java.util.HashSet<>(requested))) return;
        if (desired.contains("STUDENT") && (desired.size()!=1 || sysUserMapper.hasOrganizationMemberships(id)))
            throw new BusinessException("学生角色不能与管理角色或手工组织归属混用");
        if ((studentMapper.countByUserId(id)>0)!=desired.contains("STUDENT"))
            throw new BusinessException("学生角色必须与学籍一致，请通过学生账号管理维护学籍");
        for(var role:existing) {
            if (requested.contains(role.getId())) continue;
            if ("ACTIVITY_OWNER".equals(role.getRoleCode()) && sysRoleMapper.hasOwnerWork(id))
                throw new BusinessException("仍有未归档活动或未完成立项，请先办理或转交");
            sysRoleMapper.removeLogged(id,role.getId());
        }
        for(Long role:requested) if(!previous.contains(role)) sysRoleMapper.addLogged(id,role,dto.getRemark());
        // 批量分配时等整个事务提交再使旧登录态失效。回滚不能把已处理的用户踢下线。
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override public void afterCommit() { authService.invalidateTokens(id); }
                });
        } else {
            authService.invalidateTokens(id);
        }
    }

    @Override
    @Transactional
    public void delete(Long id) {
        sysRoleMapper.protectAdministrator(id);
        sysUserMapper.lockForRoleChange(id);
        checkUserExists(id);
        if (id.equals(SecurityUtils.getUserId())) {
            throw new BusinessException("不能删除当前登录账号");
        }
        List<String> refs = sysUserMapper.checkRefs(id);
        if (refs != null && !refs.isEmpty()) {
            throw new BusinessException("该用户存在业务关联数据，无法删除");
        }
        if (sysUserMapper.hasOrganizationMemberships(id))
            throw new BusinessException("请先解除用户的组织归属");
        if (sysRoleMapper.hasAssignmentHistory(id))
            throw new BusinessException("该账号关联自定义角色授权或操作历史，不能删除，请使用账号停用");
        sysRoleMapper.removeAllLogged(id);
        sysUserMapper.deleteById(id);
        authService.invalidateTokens(id);
    }

    private SysUser checkUserExists(Long id) {
        SysUser user = sysUserMapper.selectById(id);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        return user;
    }

    private void fillRoles(List<UserVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        List<Long> userIds = list.stream().map(UserVO::getId).collect(Collectors.toList());
        List<UserRoleVO> refs = sysRoleMapper.selectRoleRefsByUserIds(userIds);
        Map<Long, List<RoleVO>> roleMap = new HashMap<>();
        for (UserRoleVO ref : refs) {
            RoleVO roleVO = new RoleVO();
            roleVO.setId(ref.getRoleId());
            roleVO.setRoleCode(ref.getRoleCode());
            roleVO.setRoleName(ref.getRoleName());
            roleMap.computeIfAbsent(ref.getUserId(), k -> new ArrayList<>()).add(roleVO);
        }
        for (UserVO vo : list) {
            vo.setRoles(roleMap.getOrDefault(vo.getId(), Collections.emptyList()));
        }
    }

    private List<RoleVO> toRoleVOs(List<SysRole> roles) {
        return roles.stream().map(role -> {
            RoleVO vo = new RoleVO();
            vo.setId(role.getId());
            vo.setRoleCode(role.getRoleCode());
            vo.setRoleName(role.getRoleName());
            vo.setDescription(role.getDescription());
            return vo;
        }).collect(Collectors.toList());
    }
}
