package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.dto.StudentActivityQuery;
import com.xingong.activitymanage.activity.mapper.StudentActivityMapper;
import com.xingong.activitymanage.activity.service.StudentActivityService;
import com.xingong.activitymanage.activity.vo.StudentActivityVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 学生历史活动记录服务实现
 */
@Service
public class StudentActivityServiceImpl implements StudentActivityService {

    private final StudentMapper studentMapper;
    private final StudentActivityMapper studentActivityMapper;

    public StudentActivityServiceImpl(StudentMapper studentMapper,
                                      StudentActivityMapper studentActivityMapper) {
        this.studentMapper = studentMapper;
        this.studentActivityMapper = studentActivityMapper;
    }

    @Override
    public PageResult<StudentActivityVO> page(StudentActivityQuery query) {
        // 学生ID 由 JWT 解析，禁止前端传入
        Long userId = SecurityUtils.getUserId();
        if (userId == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "请先登录");
        }
        StudentVO student = studentMapper.selectByUserId(userId);
        if (student == null) {
            throw new BusinessException("学生信息不存在");
        }
        query.setStudentId(student.getId());

        List<StudentActivityVO> list = studentActivityMapper.selectStudentActivityList(query);
        long total = studentActivityMapper.countStudentActivity(query);
        return PageResult.of(list, total);
    }

    @Override
    public PageResult<StudentActivityVO> pageForStudent(Long studentId, StudentActivityQuery query) {
        if (studentId == null || studentMapper.selectById(studentId) == null) {
            throw new BusinessException("学生不存在");
        }
        if (query == null) {
            query = new StudentActivityQuery();
        }
        // 路径中的学生 ID 是唯一依据，忽略/覆盖外部传入的 studentId
        query.setStudentId(studentId);
        List<StudentActivityVO> list = studentActivityMapper.selectStudentActivityList(query);
        long total = studentActivityMapper.countStudentActivity(query);
        return PageResult.of(list, total);
    }
}
