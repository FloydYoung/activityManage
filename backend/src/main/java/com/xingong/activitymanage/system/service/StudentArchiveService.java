package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.activity.dto.StudentActivityQuery;
import com.xingong.activitymanage.activity.vo.EvaluationVO;
import com.xingong.activitymanage.activity.vo.StudentActivityVO;
import com.xingong.activitymanage.common.dto.PageQuery;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.system.vo.StudentArchiveVO;

/**
 * 学生综合档案（管理员只读）。
 */
public interface StudentArchiveService {

    /**
     * 查询学生综合档案：基本信息、账号信息、标签、课表、成长画像，
     * 并附带活动记录/评价记录的第一页。
     *
     * @param studentId 学生档案 ID
     * @param year      成长画像统计年度；为空时使用当前自然年
     */
    StudentArchiveVO getProfile(Long studentId, Integer year);

    /** 学生活动参与记录分页（管理员） */
    PageResult<StudentActivityVO> pageActivities(Long studentId, StudentActivityQuery query);

    /** 学生评价记录分页（管理员） */
    PageResult<EvaluationVO> pageEvaluations(Long studentId, PageQuery query);
}
