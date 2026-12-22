package fh.server;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;

/** 教室演示入口。复用实际的 TCP 服务和两个独立客户端，随机端口只监听本机。 */
public final class LocalDemo {
    private static final String HOST = "127.0.0.1";

    public static void main(String[] args) throws Exception {
        ServerConfig config = new ServerConfig(new String[]{"--mode=memory", "--threads=0"});
        try (ServerSocket listener = new ServerSocket(0, 16, InetAddress.getByName(HOST))) {
            String port = Integer.toString(listener.getLocalPort());
            System.out.println("患者 2023000001 / 1234，医院 admin / "
                    + (System.getenv("FEIMA_ADMIN_PASS") == null ? "demo1234" : "请使用已配置的管理密码"));
            System.out.println("保留默认地址和端口。关闭两个客户端后，本次演示会自动结束。");
            Process patient = launch("fh.client.ClientMain", port);
            try {
                Process hospital = launch("fh.client.HospitalClientMain", port);
                try {
                    Thread waiter = new Thread(() -> waitForClients(patient, hospital, listener), "demo-wait");
                    waiter.setDaemon(true);
                    waiter.start();
                    ServerMain.serve(config, listener);
                } finally {
                    hospital.destroy();
                }
            } finally {
                patient.destroy();
            }
        }
    }

    private static Process launch(String entry, String port) throws IOException {
        String java = new File(System.getProperty("java.home"), "bin/java").getPath();
        Process process = new ProcessBuilder(java, "-Dfile.encoding=UTF-8", "-Duser.timezone=Asia/Shanghai",
                "-cp", System.getProperty("java.class.path"), entry, HOST, port).inheritIO().start();
        Runtime.getRuntime().addShutdownHook(new Thread(process::destroy));
        return process;
    }

    private static void waitForClients(Process patient, Process hospital, ServerSocket listener) {
        try {
            patient.waitFor();
            hospital.waitFor();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            try { listener.close(); } catch (IOException e) { System.err.println(e.getMessage()); }
        }
    }
}
