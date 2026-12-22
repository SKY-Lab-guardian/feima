package fh.test;

import fh.client.net.ServerClient;
import fh.common.Response;

/** 从客户端或服务器终端验证 TCP 与只读查询，不需要管理员密码，也不改动数据。 */
public final class ServerProbe {
    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 9527;
        ServerClient client = new ServerClient(host, port);
        try {
            client.connect();
            Response ping = client.request("PING");
            if (!ping.isOk() || !"PONG".equals(ping.getMessage())) throw new IllegalStateException("握手失败");
            System.out.println("TCP 正常，收到 PONG。");
            for (String command : new String[]{"DEPT_LIST", "DOCTOR_LIST"}) {
                Response result = client.request(command);
                if (!result.isOk()) throw new IllegalStateException(command + " 查询失败，" + result.getMessage());
                System.out.println(command + " 正常，返回 " + result.getRecords().size() + " 条。");
            }
        } finally {
            client.close();
        }
    }
}
