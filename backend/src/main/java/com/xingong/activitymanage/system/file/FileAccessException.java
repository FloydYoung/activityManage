package com.xingong.activitymanage.system.file;

/**
 * 受控文件访问失败：携带 HTTP 状态给 Controller，不包含物理路径或内部信息。
 */
public class FileAccessException extends RuntimeException {

    private final int status;

    public FileAccessException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int getStatus() {
        return status;
    }
}
