package fh.test;

import fh.server.ServerConfig;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.UUID;

/** 只在本次 CREATE 成功的随机试验库中运行写测试。没有建库权限时直接失败，不回退到业务库。 */
final class JdbcSandbox {
    static int run(String[] args) throws Exception {
        ServerConfig cfg = new ServerConfig(args);
        String url = cfg.jdbcUrl;
        int slash = url.indexOf('/', "jdbc:mysql://".length());
        if (!url.startsWith("jdbc:mysql://") || slash < 0) throw new IllegalArgumentException("测试需要标准 MySQL JDBC 地址");
        int q = url.indexOf('?', slash);
        String host = url.substring(0, slash + 1);
        String options = q < 0 ? "" : url.substring(q);
        String name = "feima_test_" + UUID.randomUUID().toString().replace("-", "");
        String init = new String(Files.readAllBytes(Paths.get("sql/hospital.sql")), StandardCharsets.UTF_8);
        String marker = "USE feima_hospital;";
        int start = init.indexOf(marker);
        if (start < 0) throw new IllegalStateException("未找到空库脚本的表定义");
        try (Connection admin = DriverManager.getConnection(host + options, cfg.jdbcUser, cfg.jdbcPassword);
             Statement sql = admin.createStatement()) {
            sql.execute("CREATE DATABASE " + name + " CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci");
            try {
                System.out.println("独立测试库 " + name);
                sql.execute("USE " + name);
                sql.execute("SET time_zone = '+08:00'");
                String tables = init.substring(start + marker.length()).replaceAll("(?m)^\\s*--.*$", "");
                for (String statement : tables.split(";")) {
                    if (!statement.trim().isEmpty()) sql.execute(statement.trim());
                }
                String tempUrl = host + name + options;
                int count = ReportTest.jdbc(tempUrl, cfg);
                return count + AppointmentTest.jdbc(tempUrl, cfg);
            } finally {
                sql.execute("DROP DATABASE " + name);
                System.out.println("已清理本次独立测试库 " + name);
            }
        }
    }
}
