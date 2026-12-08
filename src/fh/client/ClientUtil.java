package fh.client;

import fh.common.BusinessException;

/** 客户端业务异常提示的便捷封装。 */
public final class ClientUtil {

    private ClientUtil() {
    }

    /** 从错误码提取通用提示文案（服务端已返回具体 message，此处仅兜底）。 */
    public static String errText(int code) {
        switch (code) {
            case BusinessException.ERR_BAD_REQUEST:
                return "请求参数不正确";
            case BusinessException.ERR_UNAUTHORIZED:
                return "账号或密码不正确";
            case BusinessException.ERR_FORBIDDEN:
                return "账号已注销";
            case BusinessException.ERR_NOT_FOUND:
                return "记录不存在";
            case BusinessException.ERR_CONFLICT:
                return "记录已存在或存在冲突";
            case BusinessException.ERR_SESSION:
                return "请先登录";
            case BusinessException.ERR_SERVER:
                return "服务端异常";
            default:
                return "操作失败";
        }
    }
}