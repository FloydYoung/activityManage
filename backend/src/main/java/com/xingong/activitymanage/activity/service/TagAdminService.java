package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.TagAdminQuery;
import com.xingong.activitymanage.activity.dto.TagSaveDTO;
import com.xingong.activitymanage.activity.vo.TagAdminVO;
import com.xingong.activitymanage.common.result.PageResult;

/**
 * 标签管理服务（仅 ADMIN）
 */
public interface TagAdminService {

    PageResult<TagAdminVO> page(TagAdminQuery query);

    TagAdminVO getById(Long id);

    Long add(TagSaveDTO dto);

    void update(Long id, TagSaveDTO dto);

    void delete(Long id);

    /** 审核学生自定义标签：1=通过并启用，2=驳回并停用 */
    void review(Long id, Integer reviewStatus);
}
