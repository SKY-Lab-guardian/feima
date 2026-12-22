package fh.test;

import fh.client.net.ServerClient;
import fh.common.BusinessException;
import fh.common.Response;
import fh.common.entity.Appointment;
import fh.common.entity.Schedule;
import fh.server.ClientHandler;
import fh.server.ServerConfig;
import fh.server.Session;
import fh.server.dao.*;
import fh.server.dao.jdbc.*;
import fh.server.dao.mem.*;
import fh.server.hospital.HospitalService;
import fh.server.report.ReportService;
import fh.server.service.AppointmentService;
import fh.server.service.PatientService;
import fh.server.service.QueryService;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

/** 双模式使用同一组真实回环 TCP 客户端，显式同步两个竞争请求的起跑点。 */
final class AppointmentTest {
    private static final String FIRST = "2023000001", SECOND = "2023000002", DOCTOR = "10000003";
    private static final String DATE = LocalDate.now().plusDays(24).toString();
    private final HospitalDao dao;
    private final PatientService patients;
    private final QueryService queries;
    private final HospitalService hospital;
    private final ReportDao reports;
    private final AppointmentService bookings;
    private final ExecutorService workers = Executors.newCachedThreadPool();
    private final List<ServerClient> clients = new ArrayList<>();
    private int passed;

    private AppointmentTest(HospitalDao dao, PatientDao p, QueryDao q, ReportDao reports) {
        this.dao = dao;
        this.reports = reports;
        patients = new PatientService(p);
        queries = new QueryService(q);
        hospital = new HospitalService(dao, queries, new ReportService(reports));
        bookings = new AppointmentService(dao);
    }

    static int memory() throws Exception {
        MemStore store = MemStore.seed();
        AppointmentTest test = new AppointmentTest(new MemHospitalDao(store), new MemPatientDao(store),
                new MemQueryDao(store), new MemReportDao(store));
        return test.run("内存");
    }

    static int jdbc(String url, ServerConfig cfg) throws Exception {
        ConnectionPool pool = new ConnectionPool(url, cfg.jdbcUser, cfg.jdbcPassword, 4);
        try {
            HospitalDao dao = new JdbcHospitalDao(pool);
            AppointmentTest test = new AppointmentTest(dao, new JdbcPatientDao(pool),
                    new JdbcQueryDao(pool), new JdbcReportDao(pool));
            int count = new HospitalTest(dao, test.queries).run();
            return count + test.run("MySQL");
        } finally {
            pool.close();
        }
    }

    private ServerClient connect(ServerSocket listener) throws Exception {
        ServerClient client = new ServerClient("127.0.0.1", listener.getLocalPort());
        client.connect();
        clients.add(client);
        Socket peer = listener.accept();
        peer.setTcpNoDelay(true);
        workers.submit(new ClientHandler(peer, patients, queries, hospital, bookings, "hospital-test"));
        return client;
    }

    private int run(String mode) throws Exception {
        System.out.println("---- " + mode + " / 多客户端预约联调 ----");
        try (ServerSocket listener = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))) {
            ServerClient a = connect(listener), b = connect(listener), other = connect(listener), admin = connect(listener);
            check("未登录不能挂号", book(a, "1").getCode() == 440);
            login(a, FIRST);
            login(other, FIRST);
            login(b, SECOND);
            ok(admin.request("ADMIN_LOGIN", fields("id", "admin", "pwd", "hospital-test")));
            check("管理员不能代患者挂号", book(admin, "1").getCode() == 440);
            check("患者不能查看医院就诊名单", a.request("VISIT_LIST", fields("date", DATE)).getCode() == 403);
            check("不能伪造修改身份字段", a.request("UPDATE_PROFILE", fields("id", SECOND)).getCode() == 400
                    && a.request("UPDATE_PROFILE", fields("idCard", "110101200301150015")).getCode() == 400);
            check("R5 服务端拒绝 M/F 之外的值，原资料不变",
                    a.request("UPDATE_PROFILE", fields("name", "张三", "phone", "13800138001", "gender", "女")).getCode() == 400
                    && "M".equals(record(a.request("PROFILE"))[4]));
            check("空值、非数字、溢出和不存在的排班均拒绝，连接可重试",
                    book(a, "").getCode() == 400 && book(a, "2x").getCode() == 400
                    && book(a, "9999999999999999999").getCode() == 400 && book(a, "99990000").getCode() == 404
                    && a.request("PING").isOk());
            check("取消必须使用12位预约号", cancel(a, "1").getCode() == 400
                    && cancel(a, "000000000000").getCode() == 400);
            String last = add(admin, DOCTOR, "09:00", 1);
            check("改期后的旧页面不能误挂", a.request("BOOK", fields("scheduleId", last, "period", "08:30-09:00")).getCode() == 409);
            Response[] race = race(() -> book(a, last), () -> book(b, last));
            check("R11 两名患者抢最后一号仅一人成功", oneWinner(race) && remain(last) == 0);
            int winner = race[0].isOk() ? 0 : 1;
            ServerClient owner = winner == 0 ? a : b, outsider = winner == 0 ? b : a;
            String number = record(race[winner])[0];
            check("R9 预约号与返回状态、余量一致", number.matches("[0-9]{12}") &&
                    Arrays.equals(record(race[winner]), new String[]{number, "已预约", "0"}));
            check("非本人不可退号", cancel(outsider, number).getCode() == 404 && remain(last) == 0);
            check("患者不可确认就诊", complete(owner, number).getCode() == 403);
            check("尚未开始不可确认就诊", complete(admin, number).getCode() == 409);
            check("医院端能查询新增预约", admin.request("VISIT_LIST", fields("date", DATE)).getRecords()
                    .stream().anyMatch(row -> number.equals(row[0]) && "已预约".equals(row[6])));
            check("R14 已预约的排班不能删除", admin.request("SCHEDULE_DELETE", fields("id", last)).getCode() == 409);
            ok(cancel(owner, number));
            check("单次退号保留历史，不注销、不重复回补", cancel(owner, number).getCode() == 409
                    && remain(last) == 1 && owner.request("MY_APPOINTMENTS").getRecords().stream()
                    .anyMatch(row -> number.equals(row[0]) && "已取消".equals(row[6])));
            String again = record(book(a, last))[0];
            check("取消后可重新挂号且编号不复用", !number.equals(again) && remain(last) == 0);
            Response[] refunds = race(() -> cancel(a, again), () -> cancel(other, again));
            check("并发退号只归还一次", oneWinner(refunds) && remain(last) == 1);

            String sameTime = add(admin, "10000004", "09:00", 2);
            Response[] duplicate = race(() -> book(a, last), () -> book(other, sameTime));
            check("R10 同一患者跨医生同时挂号只能成功一次", oneWinner(duplicate));
            String next = add(admin, DOCTOR, "09:30", 2);
            check("相邻时段可预约", book(a, next).isOk());
            Response[] resize = race(() -> book(b, next), () -> admin.request("SCHEDULE_UPDATE",
                    slotFields(DOCTOR, "09:30", 1, next)));
            Schedule after = slot(next);
            check("缩容和抢号并发，容量与实际占用一致", oneWinner(resize) && after.getRemain() == 0
                    && after.getCapacity() == (resize[0].isOk() ? 2 : 1));
            check("历史关联不允许改期", admin.request("SCHEDULE_UPDATE", slotFields(DOCTOR, "13:00", 2, last)).getCode() == 409);
            verifyTime(admin);
            verifyRollback(admin);
            String accountSlot = add(admin, DOCTOR, "12:30", 2);
            Response[] closing = race(() -> book(other, accountSlot), () -> a.request("CANCEL", fields("pwd", "1234", "force", "Y")));
            check("注销与预约串行，退回所有未开始的号源", closing[1].isOk() && (closing[0].isOk() || closing[0].getCode() == 440)
                    && remain(accountSlot) == 2 && remain(last) == 1 && slotFor("10000004", sameTime).getRemain() == 2);
            check("注销后其他会话失效", book(other, last).getCode() == 440 && other.request("PROFILE").getCode() == 440);
            ok(a.request("REGISTER", fields("id","2023000003","name","王五","pwd","abcd","gender","F",
                    "phone","13700137003","idCard","110101200403150016")));
            ok(a.request("LOGIN", fields("id","2023000003","pwd","abcd")));
            ok(a.request("UPDATE_PROFILE", fields("name","王平","phone","13700137004","gender","M","pwd","new-pass")));
            ok(a.request("LOGOUT"));
            check("注册、修改密码、重新登录后身份字段不变",
                    a.request("LOGIN", fields("id","2023000003","pwd","abcd")).getCode() == 401 &&
                    "110101200403150016".equals(record(a.request("LOGIN", fields("id","2023000003","pwd","new-pass")))[2]));
            for (String d : Arrays.asList(DOCTOR, "10000004")) {
                for (Schedule s : queries.scheduleList(d)) {
                    if (!DATE.equals(s.getSchedDate())) continue;
                    long used = reports.appointments(LocalDate.parse(DATE), LocalDate.parse(DATE).plusDays(1), 1000)
                            .stream().filter(row -> row.doctorId.equals(d) && row.period.equals(s.getPeriod())
                                    && !"已取消".equals(row.status)).count();
                    check("对账 " + d + " " + s.getPeriod(), s.getCapacity() - s.getRemain() == used);
                }
            }
            return passed;
        } finally {
            for (ServerClient c : clients) c.close();
            workers.shutdownNow();
            workers.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private void verifyTime(ServerClient admin) throws Exception {
        String slot = add(admin, DOCTOR, "10:00", 2);
        Session p = new Session(SECOND), staff = new Session();
        staff.loginAdmin();
        Map<String,String> f = fields("scheduleId", slot);
        AppointmentService before = at("09:59:59"), atStart = at("10:00:00");
        String no = record(before.book(p, f))[0];
        check("R12 开始前一秒可取消", before.cancel(p, no).isOk() && remain(slot) == 2);
        String live = record(before.book(p, f))[0];
        reject("R12 恰到开始时间禁止退号", () -> atStart.cancel(p, live));
        reject("时段开始禁止预约", () -> atStart.book(new Session(FIRST), f));
        check("就诊登记转已完成，仍占号", atStart.complete(staff, live).isOk() && remain(slot) == 1
                && queries.myAppointments(p).stream().anyMatch(row -> live.equals(row.getAppointmentNumber())
                && Appointment.STATUS_DONE.equals(row.getStatus())));
        reject("重复登记拒绝", () -> atStart.complete(staff, live));
        reject("已完成不允许退号", () -> before.cancel(p, live));
    }

    private void verifyRollback(ServerClient admin) throws Exception {
        String key = add(admin, DOCTOR, "11:00", 1);
        try {
            dao.transaction(db -> {
                db.changeRemaining(Long.parseLong(key), -1);
                throw new BusinessException(409, "模拟写入失败");
            });
        } catch (BusinessException e) {
            check("扣号后写入失败回滚", e.getCode() == 409 && remain(key) == 1);
        }
    }

    private AppointmentService at(String time) {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        return new AppointmentService(dao, Clock.fixed(LocalDateTime.parse(DATE + "T" + time).atZone(zone).toInstant(), zone));
    }

    private void reject(String label, Callable<Response> call) throws Exception {
        try { call.call(); throw new AssertionError(label); }
        catch (BusinessException e) { check(label, e.getCode() == 409); }
    }

    private Response[] race(Callable<Response> left, Callable<Response> right) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        Future<Response> x = workers.submit(() -> { barrier.await(5, TimeUnit.SECONDS); return left.call(); });
        Future<Response> y = workers.submit(() -> { barrier.await(5, TimeUnit.SECONDS); return right.call(); });
        return new Response[]{x.get(15, TimeUnit.SECONDS), y.get(15, TimeUnit.SECONDS)};
    }

    private static boolean oneWinner(Response[] r) {
        return (r[0].isOk() && r[1].getCode() == 409) || (r[1].isOk() && r[0].getCode() == 409);
    }

    private Schedule slotFor(String doctor, String key) throws Exception {
        return queries.scheduleList(doctor).stream().filter(s -> s.getId() == Long.parseLong(key)).findFirst().get();
    }
    private Schedule slot(String key) throws Exception { return slotFor(DOCTOR, key); }
    private int remain(String key) throws Exception { return slot(key).getRemain(); }

    private static Map<String,String> slotFields(String doctor, String start, int cap, String key) {
        Map<String,String> f = fields("doctorId", doctor, "schedDate", DATE, "startTime", start,
                "endTime", LocalTime.parse(start).plusMinutes(30).toString(), "capacity", String.valueOf(cap));
        if (key != null) f.put("id", key);
        return f;
    }

    private static String add(ServerClient c, String d, String time, int cap) throws Exception {
        return record(c.request("SCHEDULE_ADD", slotFields(d, time, cap, null)))[0];
    }
    private static void login(ServerClient c, String id) throws Exception {
        ok(c.request("LOGIN", fields("id", id, "pwd", "1234")));
    }
    private static Response book(ServerClient c, String key) throws Exception {
        return c.request("BOOK", fields("scheduleId", key));
    }
    private static Response cancel(ServerClient c, String no) throws Exception {
        return c.request("CANCEL_APPOINTMENT", fields("appointmentId", no));
    }
    private static Response complete(ServerClient c, String no) throws Exception {
        return c.request("COMPLETE_APPOINTMENT", fields("appointmentId", no));
    }
    private static String[] record(Response r) { ok(r); return r.getRecords().get(0); }
    private static void ok(Response r) {
        if (!r.isOk()) throw new AssertionError(r.getCode() + " " + r.getMessage());
    }
    private static Map<String,String> fields(String... entries) {
        Map<String,String> fields = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) fields.put(entries[i], entries[i + 1]);
        return fields;
    }
    private void check(String label, boolean success) {
        if (!success) throw new AssertionError(label);
        passed++;
        System.out.println("[PASS] " + label);
    }
}
