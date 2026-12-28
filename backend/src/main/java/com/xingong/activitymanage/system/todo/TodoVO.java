package com.xingong.activitymanage.system.todo;

import java.time.LocalDateTime;

public record TodoVO(String todoId,String businessType,long businessId,String businessNo,String title,
                     String activityName,String description,Long organizationId,String organizationName,
                     String applicantName,String currentNodeName,String priority,String todoCategory,
                     LocalDateTime createTime,LocalDateTime deadline,boolean overdue,String detailRoute,Long activityId) {}
