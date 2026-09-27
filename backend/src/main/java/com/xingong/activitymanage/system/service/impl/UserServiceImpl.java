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
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;

    public UserServiceImpl(SysUserMapper sysUserMapper,
                           SysRoleMapper sysRoleMapper,
                           PasswordEncoder passwordEncoder,
                           AuthService authService) {
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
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

        if (dto.getRoleIds() != null && !dto.getRoleIds().isEmpty()) {
            bindRoles(user.getId(), dto.getRoleIds());
        }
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
        checkUserExists(id);
        if (id.equals(SecurityUtils.getUserId())) {
            throw new BusinessException("不能停用当前登录账号");
        }
        if (Constants.USER_STATUS_DISABLED == dto.getStatus()) {
            List<String> refs = sysUserMapper.checkRefs(id);
            if (refs != null && !refs.isEmpty()) {
                throw new BusinessException("该用户存在业务关联数据，无法停用");
            }
        }
        sysUserMapper.updateStatus(id, dto.getStatus());
        if (Constants.USER_STATUS_DISABLED == dto.getStatus()) {
            authService.invalidateTokens(id);
        }
    }

    @Override
    @Transactional
    public void resetPassword(Long id, ResetPasswordDTO dto) {
        checkUserExists(id);
        String newPassword = (dto.getPassword() == null || dto.getPassword().isBlank())
                ? Constants.DEFAULT_PASSWORD : dto.getPassword();
        sysUserMapper.updatePassword(id, passwordEncoder.encode(newPassword));
        authService.invalidateTokens(id);
    }

    @Override
    public List<RoleVO> getRoles(Long id) {
        checkUserExists(id);
        return toRoleVOs(sysRoleMapper.selectRolesByUserId(id));
    }

    @Override
    @Transactional
    public void assignRoles(Long id, AssignRoleDTO dto) {
        checkUserExists(id);
        if (id.equals(SecurityUtils.getUserId())) {
            throw new BusinessException("不能修改当前登录账号的角色");
        }
        sysRoleMapper.deleteUserRoleByUserId(id);
        bindRoles(id, dto.getRoleIds());
        authService.invalidateTokens(id);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        checkUserExists(id);
        if (id.equals(SecurityUtils.getUserId())) {
            throw new BusinessException("不能删除当前登录账号");
        }
        List<String> refs = sysUserMapper.checkRefs(id);
        if (refs != null && !refs.isEmpty()) {
            throw new BusinessException("该用户存在业务关联数据，无法删除");
        }
        sysRoleMapper.deleteUserRoleByUserId(id);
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

    private void bindRoles(Long userId, List<Long> roleIds) {
        Set<Long> validIds = sysRoleMapper.selectAll().stream()
                .map(SysRole::getId)
                .collect(Collectors.toSet());
        for (Long roleId : roleIds) {
            if (roleId == null || !validIds.contains(roleId)) {
                throw new BusinessException("存在无效角色");
            }
            sysRoleMapper.insertUserRole(userId, roleId);
        }
    }
}
