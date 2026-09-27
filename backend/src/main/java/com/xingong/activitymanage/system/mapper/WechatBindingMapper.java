package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.entity.WechatBinding;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 微信身份绑定 Mapper
 */
@Mapper
public interface WechatBindingMapper {

    /**
     * 根据 openid 查询绑定关系
     */
    WechatBinding selectByOpenid(String openid);

    /**
     * 根据系统用户ID查询绑定关系（一个账号至多绑定一个微信）
     */
    WechatBinding selectByUserId(Long userId);

    /**
     * 新增绑定关系
     */
    int insert(WechatBinding binding);

    /**
     * 更新最近一次微信登录时间
     */
    int updateLastLoginTime(@Param("userId") Long userId);
}
