package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.ActivityOwnerChangeDTO;
import com.xingong.activitymanage.activity.vo.ActivityOwnerCandidateVO;
import com.xingong.activitymanage.activity.vo.ActivityOwnerChangeResultVO;
import com.xingong.activitymanage.activity.vo.ActivityOwnerChangeVO;

import java.util.List;

/**
 * 活动负责人管理（管理员指派/更换，负责人查询本活动历史）。
 */
public interface ActivityOwnerService {

    /** 可选负责人：启用且具有 ACTIVITY_OWNER 角色；keyword 匹配姓名或账号 */
    List<ActivityOwnerCandidateVO> listCandidates(String keyword);

    /** 管理员指派或更换负责人，写入变更历史并同步发送站内通知 */
    ActivityOwnerChangeResultVO changeOwner(Long activityId, ActivityOwnerChangeDTO dto);

    /** 查询活动负责人变更历史，按时间倒序；管理员可查全部，负责人仅可查本人活动 */
    List<ActivityOwnerChangeVO> history(Long activityId);
}
