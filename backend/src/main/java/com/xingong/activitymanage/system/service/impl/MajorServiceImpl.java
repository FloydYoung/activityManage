package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.system.dto.MajorDTO;
import com.xingong.activitymanage.system.entity.Major;
import com.xingong.activitymanage.system.mapper.MajorMapper;
import com.xingong.activitymanage.system.service.MajorService;
import com.xingong.activitymanage.system.vo.MajorVO;
import com.xingong.activitymanage.system.dto.MajorQuery;
import org.springframework.stereotype.Service;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import com.xingong.activitymanage.system.entity.Organization;
import com.xingong.activitymanage.system.mapper.OrganizationMapper;

import java.util.List;

/**
 * 专业服务实现
 */
@Service
public class MajorServiceImpl implements MajorService {

    private final MajorMapper majorMapper;

    private final OrganizationMapper organizations;

    public MajorServiceImpl(MajorMapper majorMapper, OrganizationMapper organizations) {
        this.majorMapper = majorMapper;
        this.organizations = organizations;
    }

    @Override
    public List<MajorVO> list(MajorQuery query) {
        return majorMapper.search(query);
    }

    @Override
    public MajorVO getById(Long id) {
        MajorVO vo = majorMapper.detail(id);
        if (vo == null) throw new BusinessException("专业不存在");
        return vo;
    }

    @Override
    @Transactional
    public Long add(MajorDTO dto) {
        Major major = new Major();
        save(major, dto);
        return major.getId();
    }

    @Override
    @Transactional
    public void update(Long id, MajorDTO dto) {
        Major major = majorMapper.lockById(id);
        if (major == null) throw new BusinessException("专业不存在");
        save(major, dto);
    }

    private void save(Major major, MajorDTO dto) {
        Long orgId = dto.getOrganizationId();
        if (orgId == null) {
            if (major.getId() == null || major.getOrganizationId() != null)
                throw new BusinessException("请选择专业所属学院或系");
        } else {
            Organization org = organizations.lockForMajor(orgId);
            if (org == null || org.getStatus() != 1)
                throw new BusinessException("所属组织不存在或已停用");
            if ("DEPARTMENT".equals(org.getOrgType())) {
                Organization college = org.getParentId() == null ? null : organizations.lockForMajor(org.getParentId());
                if (college == null || !"COLLEGE".equals(college.getOrgType()) || college.getStatus() != 1)
                    throw new BusinessException("系必须隶属于有效且启用的学院");
            } else if (!"COLLEGE".equals(org.getOrgType())) {
                throw new BusinessException("专业只能归属学院或系");
            }
        }
        major.setOrganizationId(orgId);
        major.setMajorCode(dto.getMajorCode().trim());
        major.setMajorName(dto.getMajorName().trim());
        // 以数据库排序规则和唯一索引为准，同时处理并发新增。
        try {
            if (major.getId() == null) majorMapper.insert(major);
            else majorMapper.update(major);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("同一归属范围内已存在相同的专业编码或名称");
        }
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
