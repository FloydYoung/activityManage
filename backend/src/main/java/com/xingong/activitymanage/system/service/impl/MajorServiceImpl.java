package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.system.dto.MajorDTO;
import com.xingong.activitymanage.system.entity.Major;
import com.xingong.activitymanage.system.mapper.MajorMapper;
import com.xingong.activitymanage.system.service.MajorService;
import com.xingong.activitymanage.system.vo.MajorVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 专业服务实现
 */
@Service
public class MajorServiceImpl implements MajorService {

    private final MajorMapper majorMapper;

    public MajorServiceImpl(MajorMapper majorMapper) {
        this.majorMapper = majorMapper;
    }

    @Override
    public List<MajorVO> list() {
        return majorMapper.selectMajorList();
    }

    @Override
    public MajorVO getById(Long id) {
        Major major = majorMapper.selectById(id);
        if (major == null) {
            throw new BusinessException("专业不存在");
        }
        MajorVO vo = new MajorVO();
        vo.setId(major.getId());
        vo.setMajorCode(major.getMajorCode());
        vo.setMajorName(major.getMajorName());
        return vo;
    }

    @Override
    public Long add(MajorDTO dto) {
        Major major = new Major();
        major.setMajorCode(dto.getMajorCode());
        major.setMajorName(dto.getMajorName());
        majorMapper.insert(major);
        return major.getId();
    }

    @Override
    public void update(Long id, MajorDTO dto) {
        if (majorMapper.selectById(id) == null) {
            throw new BusinessException("专业不存在");
        }
        Major major = new Major();
        major.setId(id);
        major.setMajorCode(dto.getMajorCode());
        major.setMajorName(dto.getMajorName());
        majorMapper.update(major);
    }

    @Override
    public void delete(Long id) {
        if (majorMapper.selectById(id) == null) {
            throw new BusinessException("专业不存在");
        }
        List<String> refs = majorMapper.checkRefs(id);
        if (refs != null && !refs.isEmpty()) {
            throw new BusinessException("该专业下存在年级或报名条件数据，无法删除");
        }
        majorMapper.deleteById(id);
    }
}
