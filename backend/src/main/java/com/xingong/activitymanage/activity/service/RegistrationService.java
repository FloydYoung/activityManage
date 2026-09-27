package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.vo.ConflictCheckVO;
import com.xingong.activitymanage.activity.vo.MyRegistrationVO;
import com.xingong.activitymanage.activity.vo.RegistrationVO;
import com.xingong.activitymanage.common.result.PageResult;

/**
 * 活动报名服务
 */
public interface RegistrationService {

    /** 学生报名 */
    void register(Long activityId);

    /** 取消报名 */
    void cancel(Long activityId);

    /** 查询当前学生的报名状态 */
    MyRegistrationVO getMy(Long activityId);

    /** 报名前时间冲突预检（当前学生，返回全部冲突项，不抛异常） */
    ConflictCheckVO checkConflict(Long activityId);

    /** 报名名单分页查询（管理员/活动负责人） */
    PageResult<RegistrationVO> page(RegistrationQuery query);
}
