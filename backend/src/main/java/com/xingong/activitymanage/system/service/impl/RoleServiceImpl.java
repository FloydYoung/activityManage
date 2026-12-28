package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.system.mapper.SysRoleMapper;
import com.xingong.activitymanage.system.service.RoleService;
import com.xingong.activitymanage.system.vo.RoleVO;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 角色服务实现
 */
@Service
public class RoleServiceImpl implements RoleService {

    private final SysRoleMapper sysRoleMapper;

    public RoleServiceImpl(SysRoleMapper sysRoleMapper) {
        this.sysRoleMapper = sysRoleMapper;
    }

    @Override
    public List<java.util.Map<String,Object>> catalog(boolean organization) {
        return organization ? sysRoleMapper.organizationCatalog() : sysRoleMapper.systemCatalog();
    }

    @Override
    public List<java.util.Map<String,Object>> history(Long userId) {
        return sysRoleMapper.history(userId);
    }

    @Override
    public List<RoleVO> listAll() {
        return sysRoleMapper.selectAll().stream().map(role -> {
            RoleVO vo = new RoleVO();
            vo.setId(role.getId());
            vo.setRoleCode(role.getRoleCode());
            vo.setRoleName(role.getRoleName());
            vo.setDescription(role.getDescription());
            return vo;
        }).collect(Collectors.toList());
    }
}
