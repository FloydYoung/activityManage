package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.system.dto.ClassDTO;
import com.xingong.activitymanage.system.entity.StudentClass;
import com.xingong.activitymanage.system.mapper.GradeMapper;
import com.xingong.activitymanage.system.mapper.StudentClassMapper;
import com.xingong.activitymanage.system.service.ClassService;
import com.xingong.activitymanage.system.vo.ClassVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 班级服务实现
 */
@Service
public class ClassServiceImpl implements ClassService {

    private final StudentClassMapper studentClassMapper;
    private final GradeMapper gradeMapper;

    public ClassServiceImpl(StudentClassMapper studentClassMapper, GradeMapper gradeMapper) {
        this.studentClassMapper = studentClassMapper;
        this.gradeMapper = gradeMapper;
    }

    @Override
    public List<ClassVO> list(Long gradeId) {
        return studentClassMapper.selectClassList(gradeId);
    }

    @Override
    public ClassVO getById(Long id) {
        ClassVO vo = studentClassMapper.selectClassById(id);
        if (vo == null) {
            throw new BusinessException("班级不存在");
        }
        return vo;
    }

    @Override
    public Long add(ClassDTO dto) {
        if (gradeMapper.selectById(dto.getGradeId()) == null) {
            throw new BusinessException("所属年级不存在");
        }
        StudentClass clazz = new StudentClass();
        clazz.setGradeId(dto.getGradeId());
        clazz.setClassName(dto.getClassName());
        studentClassMapper.insert(clazz);
        return clazz.getId();
    }

    @Override
    public void update(Long id, ClassDTO dto) {
        if (studentClassMapper.selectById(id) == null) {
            throw new BusinessException("班级不存在");
        }
        if (gradeMapper.selectById(dto.getGradeId()) == null) {
            throw new BusinessException("所属年级不存在");
        }
        StudentClass clazz = new StudentClass();
        clazz.setId(id);
        clazz.setGradeId(dto.getGradeId());
        clazz.setClassName(dto.getClassName());
        studentClassMapper.update(clazz);
    }

    @Override
    public void delete(Long id) {
        if (studentClassMapper.selectById(id) == null) {
            throw new BusinessException("班级不存在");
        }
        List<String> refs = studentClassMapper.checkRefs(id);
        if (refs != null && !refs.isEmpty()) {
            throw new BusinessException("该班级下存在学生或报名条件数据，无法删除");
        }
        studentClassMapper.deleteById(id);
    }
}
