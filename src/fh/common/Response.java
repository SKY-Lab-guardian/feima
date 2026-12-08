package fh.common;

import java.util.ArrayList;
import java.util.List;

/**
 * 响应对象：OK/ERR 状态、错误码、消息，以及若干条记录。
 * 每条记录为字段数组（与协议中的“\t 分隔”对应）。
 */
public class Response {
    private boolean ok;
    private int code;
    private String message;
    private List<String[]> records = new ArrayList<String[]>();

    public Response() {
    }

    public static Response ok() {
        return ok("OK");
    }

    public static Response ok(String message) {
        Response r = new Response();
        r.ok = true;
        r.code = BusinessException.OK;
        r.message = message == null ? "OK" : message;
        return r;
    }

    public static Response error(int code, String message) {
        Response r = new Response();
        r.ok = false;
        r.code = code;
        r.message = message;
        return r;
    }

    public boolean isOk() {
        return ok;
    }

    public void setOk(boolean ok) {
        this.ok = ok;
    }

    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public List<String[]> getRecords() {
        return records;
    }

    public void setRecords(List<String[]> records) {
        this.records = records;
    }

    public void addRecord(String... fields) {
        records.add(fields);
    }
}