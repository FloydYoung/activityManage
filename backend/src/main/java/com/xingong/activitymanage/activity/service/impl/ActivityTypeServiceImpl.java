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
import java.util.Set;

/**
 * 活动类型服务实现
 */
@Service
public class ActivityTypeServiceImpl implements ActivityTypeService {

    /** 成长画像按类型编码统计，以下编码不允许修改/删除（可停用，历史数据仍可统计） */
    private static final Set<String> PROTECTED_TYPE_CODES =
            Set.of("COMPETITION", "LECTURE", "SPORTS", "VOLUNTEER");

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
        int status = normalizeStatus(dto.getStatus());
        ActivityType type = new ActivityType();
        type.setTypeCode(dto.getTypeCode());
        type.setTypeName(dto.getTypeName());
        type.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        type.setStatus(status);
        activityTypeMapper.insert(type);
        return type.getId();
    }

    @Override
    public void update(Long id, ActivityTypeDTO dto) {
        ActivityType existing = activityTypeMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException("活动类型不存在");
        }
        if (dto.getTypeCode() != null && !dto.getTypeCode().equals(existing.getTypeCode())) {
            if (PROTECTED_TYPE_CODES.contains(existing.getTypeCode())) {
                throw new BusinessException("该类型为成长画像关键类型，不能修改类型编码");
            }
            if (activityTypeMapper.countActivityRefs(id) > 0) {
                throw new BusinessException("该类型已被活动引用，不能修改类型编码");
            }
        }
        ActivityType type = new ActivityType();
        type.setId(id);
        type.setTypeCode(dto.getTypeCode());
        type.setTypeName(dto.getTypeName());
        type.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        type.setStatus(dto.getStatus() == null ? existing.getStatus() : normalizeStatus(dto.getStatus()));
        activityTypeMapper.update(type);
    }

    @Override
    public void delete(Long id) {
        ActivityType existing = activityTypeMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException("活动类型不存在");
        }
        if (PROTECTED_TYPE_CODES.contains(existing.getTypeCode())) {
            throw new BusinessException("该类型为成长画像关键类型，不能删除，请停用");
        }
        List<String> refs = activityTypeMapper.checkRefs(id);
        if (refs != null && !refs.isEmpty()) {
            throw new BusinessException("该类型已被活动引用，请停用而非删除");
        }
        activityTypeMapper.deleteById(id);
    }

    private int normalizeStatus(Integer status) {
        if (status == null) {
            return 1;
        }
        if (status != 0 && status != 1) {
            throw new BusinessException("活动类型状态不合法");
        }
        return status;
    }

    private ActivityTypeVO toVO(ActivityType type) {
        ActivityTypeVO vo = new ActivityTypeVO();
        vo.setId(type.getId());
        vo.setTypeCode(type.getTypeCode());
        vo.setTypeName(type.getTypeName());
        vo.setSortOrder(type.getSortOrder());
        vo.setStatus(type.getStatus());
        vo.setActivityCount(activityTypeMapper.countActivityRefs(type.getId()));
        return vo;
    }
}
