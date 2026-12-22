package fh.client.net;

import fh.common.Protocol;
import fh.common.Response;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.Map;

/** 客户端网络封装：连接服务端并收发帧。 */
public class ServerClient {

    private String host;
    private int port;
    private Socket socket;
    private InputStream in;
    private OutputStream out;
    private volatile boolean closed = true;

    public ServerClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public void connect() throws IOException {
        socket = new Socket();
        socket.connect(new java.net.InetSocketAddress(host, port), 8000);
        socket.setSoTimeout(60000);
        socket.setTcpNoDelay(true);
        in = socket.getInputStream();
        out = socket.getOutputStream();
        closed = false;
    }

    /** 发送请求并等待响应（不重连）。 */
    public synchronized Response request(String command, Map<String, String> params) throws IOException {
        if (closed) {
            throw new IOException("尚未连接服务端");
        }
        try {
            Protocol.writeFrame(out, Protocol.encodeRequest(command, params));
            byte[] frame = Protocol.readFrame(in);
            if (frame == null) throw new IOException("服务端已断开连接");
            return Protocol.parseResponse(new String(frame, "UTF-8"));
        } catch (IOException e) {
            // 超时后不能复用此连接，避免下一条命令收到上一条的迟到响应。
            close();
            throw e;
        }
    }

    public Response request(String command) throws IOException {
        return request(command, new LinkedHashMap<String, String>());
    }

    public boolean isClosed() {
        return closed;
    }

    public void close() {
        closed = true;
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }
}