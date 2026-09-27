package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.entity.SysRole;
import com.xingong.activitymanage.system.vo.UserRoleVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 系统角色 Mapper
 */
@Mapper
public interface SysRoleMapper {

    /**
     * 根据用户ID查询角色列表
     */
    List<SysRole> selectRolesByUserId(Long userId);

    /**
     * 查询全部角色
     */
    List<SysRole> selectAll();

    /**
     * 批量查询多个用户的角色（用于装配用户列表）
     */
    List<UserRoleVO> selectRoleRefsByUserIds(@Param("userIds") List<Long> userIds);

    /**
     * 新增用户角色关联
     */
    int insertUserRole(@Param("userId") Long userId, @Param("roleId") Long roleId);

    /**
     * 删除某用户的全部角色关联
     */
    int deleteUserRoleByUserId(Long userId);
}
