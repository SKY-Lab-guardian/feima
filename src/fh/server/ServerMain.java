package fh.server;

import fh.common.Protocol;
import fh.common.Response;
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
import fh.server.service.AppointmentService;
import fh.server.service.PatientService;
import fh.server.service.QueryService;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** 服务端入口：多线程 Socket 服务。 */
public class ServerMain {

    private static final AtomicLong clientSeq = new AtomicLong(0);

    public static void main(String[] args) throws Exception {
        ServerConfig cfg = new ServerConfig(args);
        try (ServerSocket server = new ServerSocket(cfg.port, 50, InetAddress.getByName(cfg.bind))) {
            serve(cfg, server);
        }
    }

    static void serve(ServerConfig cfg, ServerSocket server) throws Exception {
        System.out.println("飞马星球医院预约挂号微系统 - 服务端");
        System.out.println("模式: " + cfg.mode + "  端口: " + server.getLocalPort()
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

        AppointmentService appointments = new AppointmentService(hospitalDao);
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

        // 每个任务持有一条长连接。没有空闲线程时直接拒绝，不让已超时的写请求排队执行。
        ExecutorService executor = cfg.threads <= 0
                ? Executors.newCachedThreadPool()
                : new ThreadPoolExecutor(cfg.threads, cfg.threads, 0L, TimeUnit.MILLISECONDS, new SynchronousQueue<>());

        System.out.println("服务端启动完成，监听 " + server.getInetAddress().getHostAddress() + ":" + server.getLocalPort() + "，等待客户端连接...");

        try {
            while (true) {
                Socket socket;
                try {
                    socket = server.accept();
                } catch (SocketException e) {
                    if (server.isClosed()) break; // 本地演示的两个窗口都已退出
                    throw e;
                }
                socket.setTcpNoDelay(true);
                long no = clientSeq.incrementAndGet();
                System.out.println("[连接 #" + no + "] " + socket.getInetAddress().getHostAddress());
                try {
                    executor.execute(new ClientHandler(socket, patientService, queryService, hospital, appointments, adminPassword));
                } catch (RejectedExecutionException busy) {
                    try (Socket rejected = socket) {
                        Response response = Response.error(503, "服务端连接已满，请稍后重新连接");
                        Protocol.writeFrame(rejected.getOutputStream(), Protocol.encodeResponse(response));
                    } catch (IOException disconnected) {
                        // 对方已离开，不影响后续连接。
                    }
                }
            }
        } finally {
            executor.shutdown();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}