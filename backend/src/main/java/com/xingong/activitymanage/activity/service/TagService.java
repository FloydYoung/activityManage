package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.vo.TagVO;

import java.util.List;

/**
 * 标签服务（只读）
 */
public interface TagService {

    /** 仅返回启用标签；tagType 为空时查全部 */
    List<TagVO> list(Integer tagType);

    /** 按状态查询；status 为空时不过滤 */
    List<TagVO> list(Integer tagType, Integer status);
}
