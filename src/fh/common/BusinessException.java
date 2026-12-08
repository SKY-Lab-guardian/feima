package fh.common;

/**
 * 业务异常，携带错误码。
 * 错误码采用 HTTP 风格，与测试契约保持一致：
 *   400 参数/格式错误、401 认证失败、403 账号已注销、
 *   404 不存在、409 冲突、440 未登录/会话失效。
 */
public class BusinessException extends Exception {
    private static final long serialVersionUID = 1L;

    /** 成功 */
    public static final int OK = 0;
    /** 参数/格式错误 */
    public static final int ERR_BAD_REQUEST = 400;
    /** 认证失败（ID 或密码不正确） */
    public static final int ERR_UNAUTHORIZED = 401;
    /** 账号已注销 */
    public static final int ERR_FORBIDDEN = 403;
    /** 不存在 */
    public static final int ERR_NOT_FOUND = 404;
    /** 冲突（重复注册 / 有未完成预约等） */
    public static final int ERR_CONFLICT = 409;
    /** 未登录 / 会话失效 */
    public static final int ERR_SESSION = 440;
    /** 服务端内部 / 数据库异常 */
    public static final int ERR_SERVER = 500;

    private final int code;

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static BusinessException of(int code, String message) {
        return new BusinessException(code, message);
    }
}