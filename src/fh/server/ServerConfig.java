package fh.server;

import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Properties;

/**
 * 服务端配置。
 * 优先级：启动参数 &gt; 环境变量 &gt; -D 系统属性 &gt; server.properties &gt; 内置默认值。
 * 同时支持位置参数：port [jdbcUrl] [user] [password]。
 */
public final class ServerConfig {
    public final int port;
    public final String mode;      // jdbc / memory
    public final int threads;      // 0 = CachedThreadPool；>0 = 固定大小
    public final String jdbcUrl;
    public final String jdbcUser;
    public final String jdbcPassword;
    public final int poolSize;

    private static final String DEFAULT_URL =
            "jdbc:mysql://127.0.0.1:3306/feima_hospital?useSSL=false&serverTimezone=Asia/Shanghai";

    public ServerConfig(String[] args) {
        Properties file = new Properties();
        try (InputStream in = new FileInputStream("server.properties")) {
            file.load(in);
        } catch (Exception ignored) {
            // 无配置文件时使用默认值
        }

        int p = getInt(args, "port", "FEIMA_PORT", "server.port", file, 9527);
        String m = getStr(args, "mode", "FEIMA_MODE", "server.mode", file, "jdbc");
        int th = getInt(args, "threads", "FEIMA_THREADS", "server.threads", file, 0);
        String url = getStr(args, "jdbc-url", "FEIMA_DB_URL", "jdbc.url", file, DEFAULT_URL);
        String user = getStr(args, "db-user", "FEIMA_DB_USER", "jdbc.user", file, "root");
        String pass = getStr(args, "db-pass", "FEIMA_DB_PASS", "jdbc.password", file, "");
        int ps = getInt(args, "pool-size", "FEIMA_POOL_SIZE", "jdbc.pool.size", file, 8);

        // 位置参数（最高优先级）：port jdbcUrl user password
        if (args.length >= 1 && isDigits(args[0])) {
            p = Integer.parseInt(args[0]);
        }
        if (args.length >= 2) {
            url = args[1];
        }
        if (args.length >= 3) {
            user = args[2];
        }
        if (args.length >= 4) {
            pass = args[3];
        }

        port = p;
        mode = m;
        threads = th;
        jdbcUrl = url;
        jdbcUser = user;
        jdbcPassword = pass;
        poolSize = ps;
    }

    private static String getStr(String[] args, String name, String envName, String sysName,
                                 Properties file, String def) {
        String v = named(args, name);
        if (v == null) {
            v = System.getenv(envName);
        }
        if (v == null) {
            v = System.getProperty(sysName);
        }
        if (v == null) {
            v = file.getProperty(sysName);
        }
        return v == null ? def : v.trim();
    }

    private static int getInt(String[] args, String name, String envName, String sysName,
                              Properties file, int def) {
        String v = getStr(args, name, envName, sysName, file, null);
        if (v == null) {
            return def;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static String named(String[] args, String key) {
        String prefix = "--" + key + "=";
        for (String a : args) {
            if (a != null && a.startsWith(prefix)) {
                return a.substring(prefix.length());
            }
        }
        return null;
    }

    private static boolean isDigits(String s) {
        return s != null && s.matches("\\d+");
    }
}