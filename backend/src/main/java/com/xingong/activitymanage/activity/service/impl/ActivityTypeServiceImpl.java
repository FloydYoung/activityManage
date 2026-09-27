package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.dto.ActivityTypeDTO;
import com.xingong.activitymanage.activity.dto.ActivityTypeQuery;
import com.xingong.activitymanage.activity.entity.ActivityType;
import com.xingong.activitymanage.activity.mapper.ActivityTypeMapper;
import com.xingong.activitymanage.activity.service.ActivityTypeService;
import com.xingong.activitymanage.activity.vo.ActivityTypeVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 活动类型服务实现
 */
@Service
public class ActivityTypeServiceImpl implements ActivityTypeService {

    private final ActivityTypeMapper activityTypeMapper;

    public ActivityTypeServiceImpl(ActivityTypeMapper activityTypeMapper) {
        this.activityTypeMapper = activityTypeMapper;
    }

    @Override
    public PageResult<ActivityTypeVO> page(ActivityTypeQuery query) {
        List<ActivityTypeVO> list = activityTypeMapper.selectTypeList(query);
        long total = activityTypeMapper.countType(query);
        return PageResult.of(list, total);
    }

    @Override
    public ActivityTypeVO getById(Long id) {
        ActivityType type = activityTypeMapper.selectById(id);
        if (type == null) {
            throw new BusinessException("活动类型不存在");
        }
        return toVO(type);
    }

    @Override
    public Long add(ActivityTypeDTO dto) {
        ActivityType type = new ActivityType();
        type.setTypeCode(dto.getTypeCode());
        type.setTypeName(dto.getTypeName());
        type.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        activityTypeMapper.insert(type);
        return type.getId();
    }

    @Override
    public void update(Long id, ActivityTypeDTO dto) {
        if (activityTypeMapper.selectById(id) == null) {
            throw new BusinessException("活动类型不存在");
        }
        ActivityType type = new ActivityType();
        type.setId(id);
        type.setTypeCode(dto.getTypeCode());
        type.setTypeName(dto.getTypeName());
        type.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        activityTypeMapper.update(type);
    }

    @Override
    public void delete(Long id) {
        if (activityTypeMapper.selectById(id) == null) {
            throw new BusinessException("活动类型不存在");
        }
        List<String> refs = activityTypeMapper.checkRefs(id);
        if (refs != null && !refs.isEmpty()) {
            throw new BusinessException("该类型下存在活动，无法删除");
        }
        activityTypeMapper.deleteById(id);
    }

    private ActivityTypeVO toVO(ActivityType type) {
        ActivityTypeVO vo = new ActivityTypeVO();
        vo.setId(type.getId());
        vo.setTypeCode(type.getTypeCode());
        vo.setTypeName(type.getTypeName());
        vo.setSortOrder(type.getSortOrder());
        return vo;
    }
}
