package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.system.mapper.SystemMapper;
import com.xingong.activitymanage.system.model.vo.DbCheckVO;
import com.xingong.activitymanage.system.service.SystemService;
import org.springframework.stereotype.Service;

@Service
public class SystemServiceImpl implements SystemService {

    private final SystemMapper systemMapper;

    public SystemServiceImpl(SystemMapper systemMapper) {
        this.systemMapper = systemMapper;
    }

    @Override
    public DbCheckVO dbCheck() {
        DbCheckVO vo = new DbCheckVO();
        vo.setMysqlVersion(systemMapper.selectMysqlVersion());
        vo.setTableCount(systemMapper.countTables());
        vo.setServerTime(System.currentTimeMillis());
        return vo;
    }
}
