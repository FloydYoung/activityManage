package com.xingong.activitymanage.system.model.vo;

/**
 * 数据库连接检查结果
 */
public class DbCheckVO {

    private String mysqlVersion;
    private Integer tableCount;
    private Long serverTime;

    public String getMysqlVersion() {
        return mysqlVersion;
    }

    public void setMysqlVersion(String mysqlVersion) {
        this.mysqlVersion = mysqlVersion;
    }

    public Integer getTableCount() {
        return tableCount;
    }

    public void setTableCount(Integer tableCount) {
        this.tableCount = tableCount;
    }

    public Long getServerTime() {
        return serverTime;
    }

    public void setServerTime(Long serverTime) {
        this.serverTime = serverTime;
    }
}
