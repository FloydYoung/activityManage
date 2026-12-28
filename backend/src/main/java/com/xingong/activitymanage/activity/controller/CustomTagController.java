package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.dto.CustomTagClassifyDTO;
import com.xingong.activitymanage.activity.dto.CustomTagSaveDTO;
import com.xingong.activitymanage.activity.service.CustomTagService;
import com.xingong.activitymanage.activity.vo.CustomTagClassifyVO;
import com.xingong.activitymanage.activity.vo.CustomTagSaveVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生自定义兴趣/技能标签接口。
 *
 * <p>学生身份取自 JWT，请求体不接收 studentId；新建标签进入待审核状态，
 * 审核通过前不会出现在公共标签字典中。</p>
 */
@RestController
@RequestMapping("/api/student/tag")
public class CustomTagController {

    private final CustomTagService customTagService;

    public CustomTagController(CustomTagService customTagService) {
        this.customTagService = customTagService;
    }

    /** AI 分类：判断兴趣/技能并推荐一级分类；AI 不可用时返回本地兜底分类。 */
    @PostMapping("/custom/classify")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<CustomTagClassifyVO> classify(@Valid @RequestBody CustomTagClassifyDTO dto) {
        return Result.success(customTagService.classify(dto));
    }

    /** 保存自定义标签并关联当前学生；完全同名复用，相似标签需二次确认。 */
    @PostMapping("/custom")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<CustomTagSaveVO> save(@Valid @RequestBody CustomTagSaveDTO dto) {
        return Result.success(customTagService.save(dto));
    }
}
