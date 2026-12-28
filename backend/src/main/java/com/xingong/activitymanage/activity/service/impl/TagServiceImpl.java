package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.mapper.TagMapper;
import com.xingong.activitymanage.activity.service.TagService;
import com.xingong.activitymanage.activity.vo.TagVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 标签服务实现（只读）
 */
@Service
public class TagServiceImpl implements TagService {

    private final TagMapper tagMapper;

    public TagServiceImpl(TagMapper tagMapper) {
        this.tagMapper = tagMapper;
    }

    @Override
    public List<TagVO> list(Integer tagType) {
        return tagMapper.selectTagList(tagType, 1);
    }

    @Override
    public List<TagVO> list(Integer tagType, Integer status) {
        return tagMapper.selectTagList(tagType, status);
    }
}
