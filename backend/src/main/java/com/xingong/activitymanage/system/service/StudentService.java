package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.system.dto.StudentCreateDTO;
import com.xingong.activitymanage.system.dto.StudentQuery;
import com.xingong.activitymanage.system.dto.StudentUpdateDTO;
import com.xingong.activitymanage.system.vo.StudentVO;

/**
 * 学生服务
 */
public interface StudentService {

    PageResult<StudentVO> page(StudentQuery query);

    StudentVO getById(Long id);

    Long create(StudentCreateDTO dto);

    void update(Long id, StudentUpdateDTO dto);

    void delete(Long id);
}
