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

    /**
     * 管理员按学生 ID 查询历史活动记录（只读）。
     * studentId 由调用方从受权限保护的路径参数传入，查询条件中的 studentId 会被覆盖。
     */
    PageResult<StudentActivityVO> pageForStudent(Long studentId, StudentActivityQuery query);
}
