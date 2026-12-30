package com.campus.lostfound.common;

/**
 * 业务异常：用于统一抛出可预期的业务规则错误
 */
public class BusinessException extends RuntimeException {

    private final Integer code;

    /**
     * 默认按 400 处理：业务规则校验失败属于「请求本身不合规」，
     * 不是服务端故障，因此不应返回 500。
     */
    public BusinessException(String message) {
        super(message);
        this.code = 400;
    }

    public BusinessException(Integer code, String message) {
        super(message);
        this.code = code;
    }

    public Integer getCode() {
        return code;
    }

    public static BusinessException unauthorized(String message) {
        return new BusinessException(401, message);
    }

    public static BusinessException forbidden(String message) {
        return new BusinessException(403, message);
    }

    public static BusinessException notFound(String message) {
        return new BusinessException(404, message);
    }
}
