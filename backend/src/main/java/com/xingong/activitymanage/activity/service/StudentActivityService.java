package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.StudentActivityQuery;
import com.xingong.activitymanage.activity.vo.StudentActivityVO;
import com.xingong.activitymanage.common.result.PageResult;

/**
 * 学生历史活动记录服务
 */
public interface StudentActivityService {

    /** 查询当前学生的历史活动记录 */
    PageResult<StudentActivityVO> page(StudentActivityQuery query);
}
