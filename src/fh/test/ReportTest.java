package fh.test;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import fh.common.BusinessException;
import fh.common.Protocol;
import fh.common.Response;
import fh.common.entity.Appointment;
import fh.common.entity.Schedule;
import fh.server.ClientHandler;
import fh.server.ServerConfig;
import fh.server.dao.HospitalDao;
import fh.server.dao.ReportDao;
import fh.server.dao.ReportDao.DeptStat;
import fh.server.dao.ReportDao.DoctorStat;
import fh.server.dao.ReportDao.Summary;
import fh.server.dao.jdbc.ConnectionPool;
import fh.server.dao.jdbc.JdbcHospitalDao;
import fh.server.dao.jdbc.JdbcQueryDao;
import fh.server.dao.jdbc.JdbcReportDao;
import fh.server.dao.mem.MemHospitalDao;
import fh.server.dao.mem.MemPatientDao;
import fh.server.dao.mem.MemQueryDao;
import fh.server.dao.mem.MemReportDao;
import fh.server.dao.mem.MemStore;
import fh.server.hospital.HospitalService;
import fh.server.report.ReportPdf;
import fh.server.report.ReportService;
import fh.server.service.PatientService;
import fh.server.service.QueryService;
import jxl.Sheet;
import jxl.Workbook;
import jxl.WorkbookSettings;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.time.LocalDate;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

/** 模块四测试：统计口径、月末与闰年边界、停用医生保留、XLS/PDF 生成、协议体积上限、权限与连接池自愈。 */
public final class ReportTest {
    private static final String TEST_DOCTOR = "00008801";
    private final HospitalService hospital;
    private final ReportService reports;
    private final ReportDao reportDao;
    private final QueryService queries;
    private int passed;

    public ReportTest(HospitalDao hospitalDao, QueryService queries, ReportDao reportDao) {
        this.queries = queries;
        this.reportDao = reportDao;
        this.reports = new ReportService(reportDao);
        this.hospital = new HospitalService(hospitalDao, queries, this.reports);
    }

    public static int memory() throws Exception {
        MemStore store = MemStore.seed();
        MemHospitalDao hospitalDao = new MemHospitalDao(store);
        QueryService queries = new QueryService(new MemQueryDao(store));
        MemReportDao reportDao = new MemReportDao(store);
        ReportTest test = new ReportTest(hospitalDao, queries, reportDao);

        long janSlot1 = test.addSlot("10000001", "2031-01-15", "08:00", "08:30", 10);
        long janEndSlot = test.addSlot("10000001", "2031-01-31", "14:00", "14:30", 10);
        long febStartSlot = test.addSlot("10000001", "2031-02-01", "08:00", "08:30", 10);
        long leapEndSlot = test.addSlot("10000002", "2032-02-29", "09:00", "09:30", 10);
        long marStartSlot = test.addSlot("10000002", "2032-03-01", "09:00", "09:30", 10);

        test.hospital.execute("DOCTOR_ADD", fields("id", TEST_DOCTOR, "name", "林月", "pwd", "test1234",
                "deptId", "5", "title", "主治医师"));
        long stopDocSlot = test.addSlot(TEST_DOCTOR, "2031-01-20", "10:00", "10:30", 5);

        long crossDeptSlot = test.addSlot("10000005", "2031-01-22", "15:00", "15:30", 5);
        for (Schedule s : store.schedules) {
            if (s.getId() == crossDeptSlot) s.setDeptId(3);
        }

        addMemAppt(store, 9001L, "2023000001", janSlot1, Appointment.STATUS_BOOKED, "2031-01-02 09:00:00");
        addMemAppt(store, 9002L, "2023000002", janSlot1, Appointment.STATUS_BOOKED, "2031-01-02 09:05:00");
        addMemAppt(store, 9003L, "2023000001", janSlot1, Appointment.STATUS_DONE, "2031-01-02 09:10:00");
        addMemAppt(store, 9004L, "2023000002", janSlot1, Appointment.STATUS_CANCELLED, "2031-01-02 09:15:00");
        addMemAppt(store, 9005L, "2023000001", janEndSlot, Appointment.STATUS_BOOKED, "2031-01-30 10:00:00");
        addMemAppt(store, 9006L, "2023000002", febStartSlot, Appointment.STATUS_BOOKED, "2031-01-31 18:00:00");
        addMemAppt(store, 9007L, "2023000001", stopDocSlot, Appointment.STATUS_DONE, "2031-01-10 11:00:00");
        addMemAppt(store, 9008L, "2023000001", crossDeptSlot, Appointment.STATUS_BOOKED, "2031-01-12 12:00:00");
        addMemAppt(store, 9009L, "2023000001", leapEndSlot, Appointment.STATUS_BOOKED, "2032-02-20 08:00:00");
        addMemAppt(store, 9010L, "2023000002", marStartSlot, Appointment.STATUS_BOOKED, "2032-02-25 08:00:00");

        test.hospital.execute("DOCTOR_DELETE", fields("id", TEST_DOCTOR));
        test.check("报表测试：停用医生已从患者端过滤", queries.doctorList("0", TEST_DOCTOR).isEmpty());

        test.verifyCoreAssertions(true);
        test.verifyValidationAndLimits();
        test.verifyXlsAndPdf();
        test.verifyAdminPermission(store);
        test.verifyConnectionPoolSelfHeal();
        return test.passed;
    }

    public static int jdbc(String[] args) throws Exception {
        ServerConfig cfg = new ServerConfig(args);
        ConnectionPool pool = new ConnectionPool(cfg.jdbcUrl, cfg.jdbcUser, cfg.jdbcPassword, 1);
        try {
            cleanJdbcFixture(pool);
            JdbcHospitalDao hospitalDao = new JdbcHospitalDao(pool);
            QueryService queries = new QueryService(new JdbcQueryDao(pool));
            JdbcReportDao reportDao = new JdbcReportDao(pool);
            ReportTest test = new ReportTest(hospitalDao, queries, reportDao);

            long janSlot1 = test.addSlot("10000001", "2031-01-15", "08:00", "08:30", 10);
            long janEndSlot = test.addSlot("10000001", "2031-01-31", "14:00", "14:30", 10);
            long febStartSlot = test.addSlot("10000001", "2031-02-01", "08:00", "08:30", 10);
            long leapEndSlot = test.addSlot("10000002", "2032-02-29", "09:00", "09:30", 10);
            long marStartSlot = test.addSlot("10000002", "2032-03-01", "09:00", "09:30", 10);

            test.hospital.execute("DOCTOR_ADD", fields("id", TEST_DOCTOR, "name", "林月", "pwd", "test1234",
                    "deptId", "5", "title", "主治医师"));
            long stopDocSlot = test.addSlot(TEST_DOCTOR, "2031-01-20", "10:00", "10:30", 5);

            insertJdbcAppt(pool, "2023000001", janSlot1, Appointment.STATUS_BOOKED);
            insertJdbcAppt(pool, "2023000002", janSlot1, Appointment.STATUS_BOOKED);
            insertJdbcAppt(pool, "2023000001", janSlot1, Appointment.STATUS_DONE);
            insertJdbcAppt(pool, "2023000002", janSlot1, Appointment.STATUS_CANCELLED);
            insertJdbcAppt(pool, "2023000001", janEndSlot, Appointment.STATUS_BOOKED);
            insertJdbcAppt(pool, "2023000002", febStartSlot, Appointment.STATUS_BOOKED);
            insertJdbcAppt(pool, "2023000001", stopDocSlot, Appointment.STATUS_DONE);
            insertJdbcAppt(pool, "2023000001", leapEndSlot, Appointment.STATUS_BOOKED);
            insertJdbcAppt(pool, "2023000002", marStartSlot, Appointment.STATUS_BOOKED);

            test.hospital.execute("DOCTOR_DELETE", fields("id", TEST_DOCTOR));

            test.verifyCoreAssertions(false);
            test.verifyXlsAndPdf();

            Connection broken = pool.getConnection();
            broken.close();
            pool.release(broken);
            Connection recovered = pool.getConnection();
            try {
                test.check("JDBC 连接池：失效连接自动重连", !recovered.isClosed() && recovered.isValid(2));
            } finally {
                pool.release(recovered);
            }
            return test.passed;
        } finally {
            try {
                cleanJdbcFixture(pool);
            } finally {
                pool.close();
            }
        }
    }

    private void verifyCoreAssertions(boolean hasCrossDeptFixture) throws Exception {
        Summary jan = reportDao.summary(LocalDate.of(2031, 1, 1), LocalDate.of(2031, 2, 1));
        check("统计口径：6 个科室全部列出（含 0 单科室）", jan.departments.size() >= 6);
        DeptStat cardio = jan.department(1);
        check("统计口径：排除已取消并计入月末当天（1月31日）", cardio != null && cardio.valid == 4);
        check("统计口径：已取消预约单独统计不混入有效数", jan.cancelled == 1);
        DeptStat respDept = jan.department(4);
        check("统计口径：0 单科室返回 0", respDept != null && respDept.valid == 0);

        DoctorStat wang = jan.doctor("10000001");
        check("医生工作量：排班时段数、有效数、已完成数准确",
                wang != null && wang.slots == 2 && wang.valid == 4 && wang.done == 1 && wang.active);

        DoctorStat idleDoc = jan.doctor("10000004");
        check("医生工作量：0 排班医生保留且计数为 0",
                idleDoc != null && idleDoc.slots == 0 && idleDoc.valid == 0 && idleDoc.done == 0);

        DoctorStat stopped = jan.doctor(TEST_DOCTOR);
        check("统计口径：保留已停用医生及历史工作量",
                stopped != null && !stopped.active && stopped.slots == 1 && stopped.valid == 1 && stopped.done == 1);

        if (hasCrossDeptFixture) {
            DeptStat digest = jan.department(3);
            DeptStat ortho = jan.department(5);
            check("统计口径：按 schedule.dept_id 而非医生当前科室汇总",
                    digest != null && digest.valid == 1 && ortho != null && ortho.valid == 1);
        }

        Summary feb = reportDao.summary(LocalDate.of(2031, 2, 1), LocalDate.of(2031, 3, 1));
        check("月末边界：次月 1 日归入次月而非上月", feb.valid() == 1 && feb.department(1).valid == 1);

        Summary leapFeb = reportDao.summary(LocalDate.of(2032, 2, 1), LocalDate.of(2032, 3, 1));
        check("闰年边界：2032-02-29 归入 2 月且排除 2032-03-01",
                leapFeb.valid() == 1 && leapFeb.department(2).valid == 1);
    }

    private void verifyValidationAndLimits() throws Exception {
        reject("非法月份：空值", 400, "MONTHLY_REPORT", fields());
        reject("非法月份：13 月", 400, "MONTHLY_REPORT", fields("month", "2031-13"));
        reject("非法月份：非两位月份", 400, "MONTHLY_REPORT", fields("month", "2031-1"));
        reject("非法月份：超出年份下限", 400, "MONTHLY_REPORT", fields("month", "1999-12"));

        reject("非法导出日期：格式错误", 400, "APPOINTMENT_EXPORT", fields("from", "2031/01/01", "to", "2031-01-31"));
        reject("非法导出日期：不存在的日历日", 400, "APPOINTMENT_EXPORT", fields("from", "2031-02-29", "to", "2031-03-01"));
        reject("非法导出日期：起止倒置", 400, "APPOINTMENT_EXPORT", fields("from", "2031-01-20", "to", "2031-01-10"));
        reject("非法导出日期：跨度超过 366 天", 400, "APPOINTMENT_EXPORT", fields("from", "2031-01-01", "to", "2032-01-02"));

        ReportService tinyLimit = new ReportService(reportDao, 256);
        try {
            tinyLimit.execute("APPOINTMENT_EXPORT", fields("from", "2031-01-01", "to", "2031-01-31"));
            check("帧体积上限：超限应拒绝", false);
        } catch (BusinessException e) {
            check("帧体积上限：超出阈值返回 400", e.getCode() == 400);
        }
    }

    private void verifyXlsAndPdf() throws Exception {
        Response xlsResp = hospital.execute("APPOINTMENT_EXPORT", fields("from", "2031-01-01", "to", "2031-01-31"));
        check("XLS 导出：响应成功且返回文件名与内容", xlsResp.isOk() && xlsResp.getRecords().size() == 1);
        String[] xlsRec = xlsResp.getRecords().get(0);
        check("XLS 导出：文件名符合约定", "预约记录_2031-01-01_2031-01-31.xls".equals(xlsRec[0]));
        byte[] xlsBytes = Base64.getDecoder().decode(xlsRec[1]);

        WorkbookSettings ws = new WorkbookSettings();
        ws.setSuppressWarnings(true);
        Workbook wb = Workbook.getWorkbook(new ByteArrayInputStream(xlsBytes), ws);
        try {
            Sheet sheet = wb.getSheet("预约记录");
            check("XLS 导出：包含“预约记录”工作表且列数为 10", sheet != null && sheet.getColumns() == 10);
            StringBuilder headers = new StringBuilder();
            for (int c = 0; c < sheet.getColumns(); c++) {
                headers.append(sheet.getCell(c, 0).getContents()).append(',');
            }
            String headerLine = headers.toString();
            check("XLS 导出：表头不含身份证号和手机号",
                    headerLine.contains("预约号") && headerLine.contains("状态")
                    && !headerLine.contains("身份证") && !headerLine.contains("手机"));

            boolean hasCancelled = false;
            boolean hasStoppedDocZeroPrefix = false;
            boolean twelveDigits = true;
            for (int r = 1; r < sheet.getRows(); r++) {
                String apptNo = sheet.getCell(0, r).getContents();
                String docId = sheet.getCell(4, r).getContents();
                String st = sheet.getCell(8, r).getContents();
                if (!apptNo.matches("\\d{12}")) twelveDigits = false;
                if (Appointment.STATUS_CANCELLED.equals(st)) hasCancelled = true;
                if (TEST_DOCTOR.equals(docId)) hasStoppedDocZeroPrefix = true;
            }
            check("XLS 导出：保留已取消记录与状态列", hasCancelled);
            check("XLS 导出：预约号 12 位左补零且医生 ID 保留前导零", twelveDigits && hasStoppedDocZeroPrefix);
        } finally {
            wb.close();
        }

        if (ReportPdf.hasChineseFont()) {
            Response pdfResp = hospital.execute("MONTHLY_REPORT", fields("month", "2031-01"));
            check("PDF 月报：响应成功且返回文件名",
                    pdfResp.isOk() && "月度统计_2031-01.pdf".equals(pdfResp.getRecords().get(0)[0]));
            byte[] pdfBytes = Base64.getDecoder().decode(pdfResp.getRecords().get(0)[1]);
            String head = new String(pdfBytes, 0, Math.min(5, pdfBytes.length), StandardCharsets.US_ASCII);
            check("PDF 月报：合法 %PDF- 头且子集嵌入体积可控",
                    "%PDF-".equals(head) && pdfBytes.length < 4 * 1024 * 1024);

            PdfReader reader = new PdfReader(pdfBytes);
            try {
                String text = new PdfTextExtractor(reader).getTextFromPage(1);
                check("PDF 月报：可提取中文字段与停用医生记录",
                        text.contains("心血管内科") && text.contains(TEST_DOCTOR) && text.contains("已停用"));
            } finally {
                reader.close();
            }
        } else {
            System.out.println("[SKIP] 本机未检测到中文字体，跳过 PDF 正常生成断言");
        }

        String oldProp = System.getProperty("feima.pdf.font");
        System.setProperty("feima.pdf.font", "/nonexistent/feima_missing_font.ttf");
        try {
            reject("PDF 月报：字体不可用时优雅返回 500", 500, "MONTHLY_REPORT", fields("month", "2031-01"));
        } finally {
            if (oldProp == null) {
                System.clearProperty("feima.pdf.font");
            } else {
                System.setProperty("feima.pdf.font", oldProp);
            }
        }
    }

    private void verifyAdminPermission(MemStore store) throws Exception {
        PatientService patientService = new PatientService(new MemPatientDao(store));
        ByteArrayOutputStream reqStream = new ByteArrayOutputStream();
        Protocol.writeFrame(reqStream, Protocol.encodeRequest("APPOINTMENT_EXPORT",
                fields("from", "2031-01-01", "to", "2031-01-31")));
        Protocol.writeFrame(reqStream, Protocol.encodeRequest("LOGIN",
                fields("id", "2023000001", "pwd", "1234")));
        Protocol.writeFrame(reqStream, Protocol.encodeRequest("MONTHLY_REPORT",
                fields("month", "2031-01")));
        Protocol.writeFrame(reqStream, Protocol.encodeRequest("ADMIN_LOGIN",
                fields("id", "admin", "pwd", "adm1234")));
        Protocol.writeFrame(reqStream, Protocol.encodeRequest("APPOINTMENT_EXPORT",
                fields("from", "2031-01-01", "to", "2031-01-31")));

        final ByteArrayInputStream in = new ByteArrayInputStream(reqStream.toByteArray());
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        Socket pipeSocket = new Socket() {
            @Override
            public InputStream getInputStream() { return in; }
            @Override
            public OutputStream getOutputStream() { return out; }
            @Override
            public synchronized void close() { }
        };
        new ClientHandler(pipeSocket, patientService, queries, hospital, "adm1234").run();

        ByteArrayInputStream respIn = new ByteArrayInputStream(out.toByteArray());
        Response anon = nextResponse(respIn);
        check("权限校验：未登录访问导出返回 403", !anon.isOk() && anon.getCode() == 403);

        Response pLogin = nextResponse(respIn);
        check("权限校验：患者登录成功", pLogin.isOk());
        Response pReport = nextResponse(respIn);
        check("权限校验：患者身份访问月报返回 403", !pReport.isOk() && pReport.getCode() == 403);

        Response aLogin = nextResponse(respIn);
        check("权限校验：管理员登录成功", aLogin.isOk());
        Response aExport = nextResponse(respIn);
        check("权限校验：管理员身份可正常导出", aExport.isOk() && !aExport.getRecords().isEmpty());
    }

    private static Response nextResponse(InputStream in) throws Exception {
        byte[] frame = Protocol.readFrame(in);
        return Protocol.parseResponse(new String(frame, StandardCharsets.UTF_8));
    }

    private void verifyConnectionPoolSelfHeal() throws Exception {
        final AtomicInteger opened = new AtomicInteger(0);
        final AtomicBoolean failOpen = new AtomicBoolean(false);
        Driver mockDriver = new Driver() {
            @Override
            public Connection connect(String url, Properties info) throws SQLException {
                if (!acceptsURL(url)) return null;
                if (failOpen.get()) throw new SQLException("simulated outage");
                opened.incrementAndGet();
                final AtomicBoolean closed = new AtomicBoolean(false);
                return (Connection) Proxy.newProxyInstance(
                        Connection.class.getClassLoader(),
                        new Class<?>[]{Connection.class},
                        new InvocationHandler() {
                            @Override
                            public Object invoke(Object proxy, Method method, Object[] args) {
                                String m = method.getName();
                                if ("close".equals(m)) {
                                    closed.set(true);
                                    return null;
                                }
                                if ("isClosed".equals(m)) return closed.get();
                                if ("isValid".equals(m)) return !closed.get();
                                if ("hashCode".equals(m)) return System.identityHashCode(proxy);
                                if ("equals".equals(m)) return proxy == args[0];
                                if ("toString".equals(m)) return "MockConn";
                                return null;
                            }
                        });
            }

            @Override
            public boolean acceptsURL(String url) { return "jdbc:feimatest:pool".equals(url); }
            @Override
            public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) { return new DriverPropertyInfo[0]; }
            @Override
            public int getMajorVersion() { return 1; }
            @Override
            public int getMinorVersion() { return 0; }
            @Override
            public boolean jdbcCompliant() { return false; }
            @Override
            public Logger getParentLogger() throws SQLFeatureNotSupportedException {
                throw new SQLFeatureNotSupportedException();
            }
        };

        DriverManager.registerDriver(mockDriver);
        try {
            ConnectionPool pool = new ConnectionPool("jdbc:feimatest:pool", "u", "p", 1);
            try {
                Connection c1 = pool.getConnection();
                c1.close();
                pool.release(c1);

                failOpen.set(true);
                boolean threw = false;
                try {
                    pool.getConnection();
                } catch (SQLException expected) {
                    threw = true;
                }
                check("连接池：重连失败时向上报错且不丢失槽位", threw);

                failOpen.set(false);
                Connection c2 = pool.getConnection();
                check("连接池：服务恢复后自动建立新连接", !c2.isClosed() && c2.isValid(2) && opened.get() == 2);
                pool.release(c2);
            } finally {
                pool.close();
            }
        } finally {
            DriverManager.deregisterDriver(mockDriver);
        }
    }

    private long addSlot(String doctorId, String date, String start, String end, int capacity) throws Exception {
        Response r = hospital.execute("SCHEDULE_ADD", fields("doctorId", doctorId, "schedDate", date,
                "startTime", start, "endTime", end, "capacity", String.valueOf(capacity)));
        return Long.parseLong(r.getRecords().get(0)[0]);
    }

    private static void addMemAppt(MemStore store, long id, String patientId, long scheduleId,
                                   String status, String createTime) {
        Appointment a = new Appointment();
        a.setId(id);
        a.setPatientId(patientId);
        a.setScheduleId(scheduleId);
        a.setStatus(status);
        a.setCreateTime(createTime);
        for (Schedule s : store.schedules) {
            if (s.getId() == scheduleId) {
                a.setDoctorId(s.getDoctorId());
                a.setSchedDate(s.getSchedDate());
                a.setPeriod(s.getPeriod());
                if (!Appointment.STATUS_CANCELLED.equals(status)) {
                    s.setRemain(s.getRemain() - 1);
                }
                break;
            }
        }
        store.appointments.add(a);
    }

    private static void insertJdbcAppt(ConnectionPool pool, String patientId, long scheduleId, String status)
            throws Exception {
        Connection c = pool.getConnection();
        try {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO appointment(patient_id, schedule_id, status) VALUES (?, ?, ?)")) {
                ps.setString(1, patientId);
                ps.setLong(2, scheduleId);
                ps.setString(3, status);
                ps.executeUpdate();
            }
            if (!Appointment.STATUS_CANCELLED.equals(status)) {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE schedule SET remain = remain - 1 WHERE id = ?")) {
                    ps.setLong(1, scheduleId);
                    ps.executeUpdate();
                }
            }
        } finally {
            pool.release(c);
        }
    }

    private static void cleanJdbcFixture(ConnectionPool pool) throws Exception {
        Connection c = pool.getConnection();
        try {
            try (PreparedStatement p1 = c.prepareStatement(
                    "DELETE a FROM appointment a JOIN schedule s ON s.id = a.schedule_id "
                    + "WHERE s.sched_date >= '2031-01-01' AND s.sched_date < '2033-01-01'");
                 PreparedStatement p2 = c.prepareStatement(
                    "DELETE FROM schedule WHERE sched_date >= '2031-01-01' AND sched_date < '2033-01-01'");
                 PreparedStatement p3 = c.prepareStatement(
                    "DELETE FROM doctor WHERE id = ?")) {
                p1.executeUpdate();
                p2.executeUpdate();
                p3.setString(1, TEST_DOCTOR);
                p3.executeUpdate();
            }
        } finally {
            pool.release(c);
        }
    }

    private void check(String label, boolean ok) {
        if (!ok) throw new AssertionError(label);
        System.out.println("[PASS] " + label);
        passed++;
    }

    private void reject(String label, int code, String cmd, Map<String, String> fields) throws Exception {
        try {
            Response r = hospital.execute(cmd, fields);
            check(label, !r.isOk() && r.getCode() == code);
        } catch (BusinessException e) {
            check(label, e.getCode() == code);
        }
    }

    private static Map<String, String> fields(String... values) {
        Map<String, String> map = new LinkedHashMap<String, String>();
        for (int i = 0; i < values.length; i += 2) {
            map.put(values[i], values[i + 1]);
        }
        return map;
    }
}
