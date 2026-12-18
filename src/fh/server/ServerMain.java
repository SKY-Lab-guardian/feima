package fh.server;

import fh.server.dao.HospitalDao;
import fh.server.dao.jdbc.JdbcHospitalDao;
import fh.server.dao.mem.MemHospitalDao;
import fh.server.hospital.HospitalService;
import fh.server.dao.PatientDao;
import fh.server.dao.QueryDao;
import fh.server.dao.ReportDao;
import fh.server.dao.jdbc.ConnectionPool;
import fh.server.dao.jdbc.JdbcPatientDao;
import fh.server.dao.jdbc.JdbcQueryDao;
import fh.server.dao.jdbc.JdbcReportDao;
import fh.server.dao.mem.MemPatientDao;
import fh.server.dao.mem.MemQueryDao;
import fh.server.dao.mem.MemReportDao;
import fh.server.dao.mem.MemStore;
import fh.server.report.ReportService;
import fh.server.service.PatientService;
import fh.server.service.QueryService;

import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** 服务端入口：多线程 Socket 服务。 */
public class ServerMain {

    private static final AtomicLong clientSeq = new AtomicLong(0);

    public static void main(String[] args) throws Exception {
        ServerConfig cfg = new ServerConfig(args);
        System.out.println("飞马星球医院预约挂号微系统 - 服务端");
        System.out.println("模式: " + cfg.mode + "  端口: " + cfg.port
                + "  线程: " + (cfg.threads <= 0 ? "缓存线程池" : cfg.threads + " 固定线程池"));

        HospitalDao hospitalDao;
        String adminPassword = System.getenv("FEIMA_ADMIN_PASS");
        PatientDao patientDao;
        QueryDao queryDao;
        ReportDao reportDao;
        ConnectionPool pool = null;
        if ("memory".equalsIgnoreCase(cfg.mode)) {
            MemStore store = MemStore.seed();
            hospitalDao = new MemHospitalDao(store);
            if (adminPassword == null) adminPassword = "demo1234";
            patientDao = new MemPatientDao(store);
            queryDao = new MemQueryDao(store);
            reportDao = new MemReportDao(store);
            System.out.println("使用内存演示数据（无需数据库）");
        } else {
            try {
                java.sql.DriverManager.getDriver(cfg.jdbcUrl);
            } catch (java.sql.SQLException e) {
                throw new IllegalStateException("请检查 JDBC 地址及 lib/mysql-connector-j-8.4.0.jar，"
                        + "或用 --mode=memory 运行内存演示");
            }
            pool = new ConnectionPool(cfg.jdbcUrl, cfg.jdbcUser, cfg.jdbcPassword, cfg.poolSize);
            hospitalDao = new JdbcHospitalDao(pool);
            patientDao = new JdbcPatientDao(pool);
            queryDao = new JdbcQueryDao(pool);
            reportDao = new JdbcReportDao(pool);
        }

        final PatientService patientService = new PatientService(patientDao);
        final QueryService queryService = new QueryService(queryDao);
        final ReportService reportService = new ReportService(reportDao);

        HospitalService hospital = new HospitalService(hospitalDao, queryService, reportService);
        if (adminPassword == null || adminPassword.isEmpty()) {
            System.out.println("医院管理登录未启用，请设置 FEIMA_ADMIN_PASS 并重启");
        }
        final ConnectionPool finalPool = pool;
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                if (finalPool != null) {
                    finalPool.close();
                }
            }
        }));

        ExecutorService executor = cfg.threads <= 0
                ? Executors.newCachedThreadPool()
                : Executors.newFixedThreadPool(cfg.threads);

        ServerSocket server = new ServerSocket(cfg.port);
        System.out.println("服务端启动完成，监听 " + cfg.port + "，等待客户端连接...");

        try {
            while (true) {
                Socket socket = server.accept();
                long no = clientSeq.incrementAndGet();
                System.out.println("[连接 #" + no + "] " + socket.getInetAddress().getHostAddress());
                executor.execute(new ClientHandler(socket, patientService, queryService, hospital, adminPassword));
            }
        } finally {
            executor.shutdown();
            server.close();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}