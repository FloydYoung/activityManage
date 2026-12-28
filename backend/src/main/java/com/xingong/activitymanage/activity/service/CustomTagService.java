package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.CustomTagClassifyDTO;
import com.xingong.activitymanage.activity.dto.CustomTagSaveDTO;
import com.xingong.activitymanage.activity.vo.CustomTagClassifyVO;
import com.xingong.activitymanage.activity.vo.CustomTagSaveVO;

/**
 * 学生自定义兴趣/技能标签：AI 语义分类 + 查重 + 待审核入库 + 关联本人。
 *
 * <p>学生身份一律取自 JWT，前端不能指定 studentId；新建标签默认待审核、不可被其他学生选择。</p>
 */
public interface CustomTagService {

    /** 调用 AI 判断类型并推荐现有一级分类；AI 不可用时返回本地兜底分类。 */
    CustomTagClassifyVO classify(CustomTagClassifyDTO dto);

    /** 保存自定义标签：同类型完全同名复用，相似标签只提示不自动合并。 */
    CustomTagSaveVO save(CustomTagSaveDTO dto);
}
