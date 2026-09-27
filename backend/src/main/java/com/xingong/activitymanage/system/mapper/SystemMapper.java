package com.xingong.activitymanage.system.mapper;

import org.apache.ibatis.annotations.Mapper;

/**
 * 系统信息查询（用于验证数据库连接）
 */
@Mapper
public interface SystemMapper {

    /** 查询 MySQL 版本 */
    String selectMysqlVersion();

    /** 统计 activity_manage 库的表数量 */
    int countTables();
}
