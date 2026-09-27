package com.xingong.activitymanage.student.service;

import com.xingong.activitymanage.student.vo.StudentProfileVO;

/**
 * 学生画像服务（实时聚合，不落库）
 */
public interface StudentProfileService {

    /** 当前登录学生的画像；身份取自 JWT，只能看自己 */
    StudentProfileVO getMyProfile();
}
