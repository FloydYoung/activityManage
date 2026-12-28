package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.entity.SysFile;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统文件 Mapper（仅课表导入所需的最小文件信息记录）
 */
@Mapper
public interface SysFileMapper {

    int insert(SysFile sysFile);

    SysFile selectById(Long id);

    /** 锁定文件行（FOR UPDATE），用于海报绑定/删除时的并发保护 */
    SysFile selectByIdForUpdate(Long id);

    /** 删除文件记录（Phase 10 成果照片删除使用） */
    int deleteById(Long id);
}
