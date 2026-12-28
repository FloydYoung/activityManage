package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.dto.UserQuery;
import com.xingong.activitymanage.system.entity.SysUser;
import com.xingong.activitymanage.system.vo.UserVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 系统用户 Mapper
 */
@Mapper
public interface SysUserMapper {

    /**
     * 根据用户名查询用户
     */
    SysUser selectByUsername(String username);

    /**
     * 根据ID查询用户
     */
    SysUser selectById(Long id);

    /**
     * 分页查询用户列表（含学生信息）
     */
    List<UserVO> selectUserList(UserQuery query);

    /**
     * 统计用户数量
     */
    long countUser(UserQuery query);

    /**
     * 根据ID查询用户详情（含学生信息，不含角色）
     */
    UserVO selectUserById(Long id);

    int insert(SysUser user);

    int update(SysUser user);

    int updatePassword(@Param("id") Long id, @Param("password") String password);

    /** 查询首次登录强制改密状态（1=需要，0=不需要） */
    Integer selectMustChangePassword(@Param("id") Long id);

    int updateMustChangePassword(@Param("id") Long id, @Param("value") int value);

    int updateStatus(@Param("id") Long id, @Param("status") Integer status);

    Long lockForRoleChange(Long id);

    boolean hasOrganizationMemberships(Long id);

    int deleteById(Long id);

    /**
     * 查询被引用的业务表名（非空表示存在关联，禁止删除/停用）
     */
    List<String> checkRefs(Long id);
}
