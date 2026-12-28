package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.entity.Major;
import com.xingong.activitymanage.system.vo.MajorVO;
import com.xingong.activitymanage.system.dto.MajorQuery;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 专业 Mapper
 */
@Mapper
public interface MajorMapper {

    List<MajorVO> selectMajorList();

    List<MajorVO> search(MajorQuery query);

    MajorVO detail(Long id);

    Major lockById(Long id);

    Major selectById(Long id);

    int insert(Major major);

    int update(Major major);

    int deleteById(Long id);

    /** 查询被引用的业务表名（非空表示有关联，禁止删除） */
    List<String> checkRefs(Long id);
}
