package com.xingong.activitymanage.student.service;

import com.xingong.activitymanage.student.vo.GrowthProfileVO;
import com.xingong.activitymanage.system.vo.StudentVO;

/**
 * 校园综合发展画像服务。
 */
public interface GrowthProfileService {

    /**
     * 查询当前登录学生指定自然年度的成长画像。
     *
     * @param year 统计年度；为空时使用当前自然年
     */
    GrowthProfileVO getProfile(Integer year);

    /**
     * 按指定学生计算成长画像，供管理员学生档案复用同一套统计口径。
     * 只做计算，不做角色判断；调用方必须已通过 ADMIN 权限校验。
     */
    GrowthProfileVO getProfileForStudent(StudentVO student, Integer year);
}
