package com.xingong.activitymanage.student.service;

import com.xingong.activitymanage.activity.vo.TagVO;
import com.xingong.activitymanage.student.dto.StudentTagUpdateDTO;
import com.xingong.activitymanage.student.vo.StudentTagVO;

import java.util.List;

/**
 * 学生标签服务（学生自助维护本人的兴趣/技能标签）
 */
public interface StudentTagService {

    /** 当前登录学生的标签（兴趣 + 技能）；身份取自 JWT */
    StudentTagVO getMyTags();

    /** 覆盖式更新当前登录学生的标签；身份取自 JWT */
    void updateMyTags(StudentTagUpdateDTO dto);

    /**
     * 查询指定学生的标签，供画像/推荐等已从 JWT 解析出 studentId 的内部调用方复用。
     * 不作为对外接口暴露，前端无法指定 studentId。
     *
     * @param tagType 为 null 时查全部（兴趣 + 技能）
     */
    List<TagVO> listTagsOf(Long studentId, Integer tagType);
}
