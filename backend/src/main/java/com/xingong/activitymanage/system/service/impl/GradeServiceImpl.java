package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.system.dto.GradeDTO;
import com.xingong.activitymanage.system.entity.Grade;
import com.xingong.activitymanage.system.mapper.GradeMapper;
import com.xingong.activitymanage.system.mapper.MajorMapper;
import com.xingong.activitymanage.system.service.GradeService;
import com.xingong.activitymanage.system.vo.GradeVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 年级服务实现
 */
@Service
public class GradeServiceImpl implements GradeService {

    private final GradeMapper gradeMapper;
    private final MajorMapper majorMapper;

    public GradeServiceImpl(GradeMapper gradeMapper, MajorMapper majorMapper) {
        this.gradeMapper = gradeMapper;
        this.majorMapper = majorMapper;
    }

    @Override
    public List<GradeVO> list(Long majorId) {
        return gradeMapper.selectGradeList(majorId);
    }

    @Override
    public GradeVO getById(Long id) {
        GradeVO vo = gradeMapper.selectGradeById(id);
        if (vo == null) {
            throw new BusinessException("年级不存在");
        }
        return vo;
    }

    @Override
    public Long add(GradeDTO dto) {
        if (majorMapper.selectById(dto.getMajorId()) == null) {
            throw new BusinessException("所属专业不存在");
        }
        Grade grade = new Grade();
        grade.setMajorId(dto.getMajorId());
        grade.setGradeName(dto.getGradeName());
        gradeMapper.insert(grade);
        return grade.getId();
    }

    @Override
    public void update(Long id, GradeDTO dto) {
        if (gradeMapper.selectById(id) == null) {
            throw new BusinessException("年级不存在");
        }
        if (majorMapper.selectById(dto.getMajorId()) == null) {
            throw new BusinessException("所属专业不存在");
        }
        Grade grade = new Grade();
        grade.setId(id);
        grade.setMajorId(dto.getMajorId());
        grade.setGradeName(dto.getGradeName());
        gradeMapper.update(grade);
    }

    @Override
    public void delete(Long id) {
        if (gradeMapper.selectById(id) == null) {
            throw new BusinessException("年级不存在");
        }
        List<String> refs = gradeMapper.checkRefs(id);
        if (refs != null && !refs.isEmpty()) {
            throw new BusinessException("该年级下存在班级或报名条件数据，无法删除");
        }
        gradeMapper.deleteById(id);
    }
}
