package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.system.vo.RoleVO;

import java.util.List;

/**
 * 角色服务
 */
public interface RoleService {

    List<RoleVO> listAll();
    List<java.util.Map<String,Object>> catalog(boolean organization);
    List<java.util.Map<String,Object>> history(Long userId);
}
