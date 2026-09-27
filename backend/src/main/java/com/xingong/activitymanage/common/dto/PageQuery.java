package com.xingong.activitymanage.common.dto;

/**
 * 统一分页查询基类
 */
public class PageQuery {

    /** 页码（从 1 开始） */
    private Integer pageNum = 1;

    /** 每页条数（1-100，默认 10） */
    private Integer pageSize = 10;

    public Integer getPageNum() {
        return pageNum;
    }

    public void setPageNum(Integer pageNum) {
        this.pageNum = (pageNum == null || pageNum < 1) ? 1 : pageNum;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = (pageSize == null || pageSize < 1) ? 10 : (pageSize > 100 ? 100 : pageSize);
    }

    /**
     * 计算偏移量（供 SQL LIMIT 使用）
     */
    public int getOffset() {
        return (pageNum - 1) * pageSize;
    }
}
