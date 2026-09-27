package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.system.model.vo.DbCheckVO;

public interface SystemService {

    /**
     * 数据库连接检查
     */
    DbCheckVO dbCheck();
}
