package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.system.dto.StudentCreateDTO;
import com.xingong.activitymanage.system.dto.StudentQuery;
import com.xingong.activitymanage.system.dto.StudentUpdateDTO;
import com.xingong.activitymanage.system.vo.StudentConsistencyIssueVO;
import com.xingong.activitymanage.system.vo.StudentVO;

import java.util.List;

/**
 * 学生服务
 */
public interface StudentService {

    PageResult<StudentVO> page(StudentQuery query);

    StudentVO getById(Long id);

    Long create(StudentCreateDTO dto);

    /** 导入专用：创建账号/档案/角色，并标记首次登录必须修改密码 */
    Long createImported(StudentCreateDTO dto);

    void update(Long id, StudentUpdateDTO dto);

    void delete(Long id);

    /** 学生账号/学籍一致性检查（只读，不修改数据） */
    List<StudentConsistencyIssueVO> checkConsistency();
}
