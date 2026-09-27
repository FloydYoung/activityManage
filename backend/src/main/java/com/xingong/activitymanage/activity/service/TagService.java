package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.vo.TagVO;

import java.util.List;

/**
 * 标签服务（只读）
 */
public interface TagService {

    /** tagType 为空时查全部 */
    List<TagVO> list(Integer tagType);
}
