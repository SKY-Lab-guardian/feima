package fh.common;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 自定义帧协议：
 * 帧 = 4 字节长度（大端）+ UTF-8 正文。
 *
 * 请求正文：第 1 行为命令字；其后每行一个 key=value（value 做 URL 编码）。
 * 响应正文：第 1 行为 OK/ERR；第 2 行为 错误码 + 消息（\t 分隔，消息 URL 编码）；
 *          其后每行一条记录（字段 \t 分隔、URL 编码）。
 */
public final class Protocol {

    private Protocol() {
    }

    /** 解析后的请求。 */
    public static class Request {
        public String command = "";
        public Map<String, String> params = new LinkedHashMap<String, String>();
    }

    // ---------------- 帧读写 ----------------

    public static void writeFrame(OutputStream out, byte[] body) throws IOException {
        DataOutputStream dos = new DataOutputStream(out);
        dos.writeInt(body.length);
        dos.write(body);
        dos.flush();
    }

    /** 读取一帧；对端正常关闭返回 null。 */
    public static byte[] readFrame(InputStream in) throws IOException {
        DataInputStream dis = new DataInputStream(in);
        int len;
        try {
            len = dis.readInt();
        } catch (EOFException e) {
            return null;
        }
        if (len < 0 || len > 12 * 1024 * 1024) throw new IOException("消息长度超出范围");
        byte[] buf = new byte[len];
        dis.readFully(buf);
        return buf;
    }

    // ---------------- 请求 ----------------

    public static byte[] encodeRequest(String command, Map<String, String> params) {
        StringBuilder sb = new StringBuilder();
        sb.append(command == null ? "" : command);
        if (params != null) {
            for (Map.Entry<String, String> e : params.entrySet()) {
                sb.append('\n').append(e.getKey()).append('=').append(enc(e.getValue()));
            }
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static Request parseRequest(String body) {
        Request req = new Request();
        if (body == null) {
            return req;
        }
        String[] lines = body.split("\n", -1);
        if (lines.length > 0) {
            req.command = lines[0].trim();
        }
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            if (line == null || line.length() == 0) {
                continue;
            }
            int idx = line.indexOf('=');
            if (idx < 0) {
                continue;
            }
            String key = line.substring(0, idx).trim();
            String val = dec(line.substring(idx + 1));
            req.params.put(key, val);
        }
        return req;
    }

    // ---------------- 响应 ----------------

    public static byte[] encodeResponse(Response resp) {
        StringBuilder sb = new StringBuilder();
        sb.append(resp.isOk() ? "OK" : "ERR").append('\n');
        sb.append(resp.getCode()).append('\t')
                .append(enc(resp.getMessage() == null ? "" : resp.getMessage()));
        for (String[] rec : resp.getRecords()) {
            sb.append('\n');
            for (int i = 0; i < rec.length; i++) {
                if (i > 0) {
                    sb.append('\t');
                }
                sb.append(enc(rec[i] == null ? "" : rec[i]));
            }
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static Response parseResponse(String body) {
        Response resp = new Response();
        if (body == null) {
            return resp;
        }
        String[] lines = body.split("\n", -1);
        if (lines.length == 0) {
            return resp;
        }
        resp.setOk("OK".equals(lines[0].trim()));
        if (lines.length > 1) {
            String head = lines[1];
            int idx = head.indexOf('\t');
            if (idx >= 0) {
                try {
                    resp.setCode(Integer.parseInt(head.substring(0, idx).trim()));
                } catch (NumberFormatException ignore) {
                    // 忽略解析失败，保留默认码
                }
                resp.setMessage(dec(head.substring(idx + 1)));
            } else {
                resp.setMessage(dec(head));
            }
        }
        for (int i = 2; i < lines.length; i++) {
            String line = lines[i];
            if (line == null || line.length() == 0) {
                continue;
            }
            String[] parts = line.split("\t", -1);
            for (int j = 0; j < parts.length; j++) {
                parts[j] = dec(parts[j]);
            }
            resp.addRecord(parts);
        }
        return resp;
    }

    // ---------------- URL 编解码 ----------------

    public static String enc(String s) {
        if (s == null) {
            return "";
        }
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return s;
        }
    }

    public static String dec(String s) {
        if (s == null) {
            return "";
        }
        try {
            return URLDecoder.decode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }
}