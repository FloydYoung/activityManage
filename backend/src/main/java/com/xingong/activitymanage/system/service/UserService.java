package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.system.dto.AssignRoleDTO;
import com.xingong.activitymanage.system.dto.ResetPasswordDTO;
import com.xingong.activitymanage.system.dto.UserCreateDTO;
import com.xingong.activitymanage.system.dto.UserQuery;
import com.xingong.activitymanage.system.dto.UserStatusDTO;
import com.xingong.activitymanage.system.dto.UserUpdateDTO;
import com.xingong.activitymanage.system.vo.RoleVO;
import com.xingong.activitymanage.system.vo.UserVO;

import java.util.List;

/**
 * 系统用户服务
 */
public interface UserService {

    PageResult<UserVO> page(UserQuery query);

    UserVO getById(Long id);

    Long create(UserCreateDTO dto);

    void update(Long id, UserUpdateDTO dto);

    void updateStatus(Long id, UserStatusDTO dto);

    void resetPassword(Long id, ResetPasswordDTO dto);

    List<RoleVO> getRoles(Long id);

    void assignRoles(Long id, AssignRoleDTO dto);

    void delete(Long id);
}
