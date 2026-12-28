package fh.test;

import fh.common.BusinessException;
import fh.common.Protocol;
import fh.common.Response;
import fh.common.Validator;
import fh.common.entity.Appointment;
import fh.common.entity.Department;
import fh.common.entity.Doctor;
import fh.common.entity.Patient;
import fh.common.entity.Schedule;
import fh.server.Session;
import fh.server.ServerConfig;
import fh.server.dao.PatientDao;
import fh.server.dao.QueryDao;
import fh.server.dao.mem.MemPatientDao;
import fh.server.dao.mem.MemQueryDao;
import fh.server.dao.mem.MemStore;
import fh.server.service.PatientService;
import fh.server.service.QueryService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 单元测试：校验规则、协议编解码、患者业务、查询业务。 */
public class TestRunner {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        testValidator();
        testProtocol();
        testPatientService();
        testQueryService();
        testCancellation();
        testConfig();
        passed += HospitalTest.memory();
        passed += ReportTest.memory();
        passed += AppointmentTest.memory();
        for (String arg : args) {
            if ("--jdbc".equals(arg)) {
                passed += JdbcSandbox.run(args);
                break;
            }
        }
        System.out.println();
        System.out.println("========== 测试结果: 通过 " + passed + "，失败 " + failed + " ==========");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ---- R1~R8 ----
    private static void testValidator() {
        check("R1 患者ID合法", Validator.checkPatientId("2023000001"));
        check("R1 患者ID过短", !Validator.checkPatientId("123"));
        check("R1 患者ID含字母", !Validator.checkPatientId("123456789a"));
        check("R2 医生ID合法", Validator.checkDoctorId("10000001"));
        check("R2 医生ID非法", !Validator.checkDoctorId("1000000"));
        check("R3 身份证合法", Validator.checkIdCard("110101200301150015"));
        check("R3 身份证校验位错", !Validator.checkIdCard("110101200301150016"));
        check("R3 校验位为 X 也不符合题目纯数字约束", !Validator.checkIdCard("31010120020820002X"));
        check("R3 身份证非18位", !Validator.checkIdCard("11010120030115"));
        check("R4 手机号合法", Validator.checkPhone("13800138001"));
        check("R4 手机号非法", !Validator.checkPhone("12800138001"));
        check("R5 性别合法", Validator.checkGender("M") && Validator.checkGender("女"));
        check("R5 性别非法", !Validator.checkGender("X"));
        check("R6 密码合法", Validator.checkPassword("1234"));
        check("R6 密码过短", !Validator.checkPassword("123"));
        check("R7 姓名合法", Validator.checkName("张三"));
        check("R7 姓名超长", !Validator.checkName("这是一个超过二十个字符长度的姓名测试用例字符串"));
        check("R6 拒绝全角空格及不换行空格", !Validator.checkPassword("　　ab") && !Validator.checkPassword("abc\u00a0"));
        check("R6 按字符计算密码下限", !Validator.checkPassword("𠮷𠮷") && Validator.checkPassword("𠮷𠮷ab"));
        check("R7 全角空白不是姓名", !Validator.checkName("　 "));
        String full = String.join("", java.util.Collections.nCopies(20, "𠮷"));
        check("R7 扩展汉字按一个字符计算", Validator.checkName(full) && !Validator.checkName(full + "明"));
        check("R7 注册提示指出姓名含数字", "姓名不能包含数字".equals(
                Validator.registrationError("2023000003", "测试1", "abcd", "110101200403150016", "13700137003", "M")));
        check("R3 拒绝零年出生日期", Validator.birthdayOf("110101000001010015") == null);
        check("R3 校验位错误有单独提示", "校验位不正确".equals(Validator.validateIdCard("110101200301150016")));
        check("R8 恰满10岁", Validator.checkAge(cardForAge(10)));
        check("R8 未满10岁", !Validator.checkAge(cardForAge(9)));
    }

    private static String cardForAge(int age) {
        String date = LocalDate.now().minusYears(age).format(DateTimeFormatter.BASIC_ISO_DATE);
        String prefix = "110101" + date + "001";
        if (Validator.idCardCheckDigit(prefix) == 'X') prefix = "110101" + date + "002";
        return prefix + Validator.idCardCheckDigit(prefix);
    }

    // ---- 协议 ----
    private static void testProtocol() throws Exception {
        Map<String, String> params = new LinkedHashMap<String, String>();
        params.put("id", "2023000001");
        params.put("name", "张三\t李四"); // 含制表符与中文，验证 URL 编码
        byte[] req = Protocol.encodeRequest("REGISTER", params);
        Protocol.Request parsed = Protocol.parseRequest(new String(req, "UTF-8"));
        check("协议-命令解析", "REGISTER".equals(parsed.command));
        check("协议-参数解码", "2023000001".equals(parsed.params.get("id"))
                && "张三\t李四".equals(parsed.params.get("name")));

        Response resp = Response.ok("OK");
        resp.addRecord("a\tb", "中文");
        Response back = Protocol.parseResponse(new String(Protocol.encodeResponse(resp), "UTF-8"));
        check("协议-响应状态", back.isOk());
        check("协议-响应记录", back.getRecords().size() == 1
                && "a\tb".equals(back.getRecords().get(0)[0])
                && "中文".equals(back.getRecords().get(0)[1]));
    }

    // ---- 患者业务 ----
    private static void testPatientService() throws Exception {
        MemStore store = MemStore.seed();
        PatientDao dao = new MemPatientDao(store);
        PatientService service = new PatientService(dao);

        // 注册
        Patient p = service.register("2023000003", "王五", "1234",
                "110101200403150016", "13700137003", "M");
        check("注册成功", p != null && "王五".equals(p.getName()));

        // 重复注册（同 ID）
        expectError(service, "重复注册患者ID", new ThrowingRunnable() {
            @Override
            public void run() throws Exception {
                service.register("2023000003", "王五", "1234",
                        "110101200403150016", "13700137003", "M");
            }
        }, BusinessException.ERR_CONFLICT);

        // 身份证已注册（不同 ID、同身份证）
        expectError(service, "身份证号重复注册", new ThrowingRunnable() {
            @Override
            public void run() throws Exception {
                service.register("2023000006", "钱七", "1234",
                        "110101200301150015", "13700137006", "M");
            }
        }, BusinessException.ERR_CONFLICT);

        // 非法身份证（校验位错）
        expectError(service, "非法身份证", new ThrowingRunnable() {
            @Override
            public void run() throws Exception {
                service.register("2023000004", "赵六", "1234",
                        "110101200403150019", "13700137004", "M");
            }
        }, BusinessException.ERR_BAD_REQUEST);

        // 未满10岁
        expectError(service, "未满10岁", new ThrowingRunnable() {
            @Override
            public void run() throws Exception {
                service.register("2023000005", "小七", "1234",
                        cardForAge(9), "13700137005", "M");
            }
        }, BusinessException.ERR_BAD_REQUEST);

        // 登录成功
        Patient logged = service.login("2023000003", "1234");
        check("登录成功", logged != null && "2023000003".equals(logged.getId()));

        // 密码错误
        expectError(service, "密码错误", new ThrowingRunnable() {
            @Override
            public void run() throws Exception {
                service.login("2023000003", "9999");
            }
        }, BusinessException.ERR_UNAUTHORIZED);

        // 患者不存在
        expectError(service, "登录患者不存在", new ThrowingRunnable() {
            @Override
            public void run() throws Exception {
                service.login("2023999999", "1234");
            }
        }, BusinessException.ERR_NOT_FOUND);

        // 修改信息
        Session session = new Session("2023000003");
        Patient updated = service.updateProfile(session, "王五改", "abcd", "13700137003", "M");
        check("修改姓名/密码", "王五改".equals(updated.getName())
                && !"abcd".equals(updated.getPwd()) && service.login("2023000003", "abcd") != null);

        // 注销第一步：未确认（force != Y）
        expectError(service, "未确认注销", new ThrowingRunnable() {
            @Override
            public void run() throws Exception {
                service.cancel(session, "abcd", "N");
            }
        }, BusinessException.ERR_BAD_REQUEST);
        check("未确认注销不删除", dao.findById("2023000003") != null);

        // 注销第二步：确认
        service.cancel(session, "abcd", "Y");
        check("注销后会话失效", !session.isValid());
        Patient gone = dao.findById("2023000003");
        check("注销后软删除", gone != null
                && Patient.STATUS_CANCELLED.equals(gone.getStatus()));

        // 注销后登录 → 403
        expectError(service, "注销后登录", new ThrowingRunnable() {
            @Override
            public void run() throws Exception {
                service.login("2023000003", "abcd");
            }
        }, BusinessException.ERR_FORBIDDEN);

        // 注销后预约已取消
        List<Appointment> appts = new MemQueryDao(store).listAppointments("2023000001");
        check("张三仍有1条预约", appts.size() == 1);
    }

    // ---- 查询业务 ----
    private static void testQueryService() throws Exception {
        MemStore store = MemStore.seed();
        QueryDao dao = new MemQueryDao(store);
        QueryService service = new QueryService(dao);

        List<Department> depts = service.deptList();
        check("科室数量=6", depts.size() == 6);

        List<Doctor> all = service.doctorList("0", "");
        check("医生数量=6", all.size() == 6);

        List<Doctor> cardio = service.doctorList("1", "");
        check("心血管内科医生", cardio.size() == 1 && "王明".equals(cardio.get(0).getName()));

        List<Doctor> kw = service.doctorList("0", "哮喘");
        check("关键字查专长", kw.size() == 1 && "陈芳".equals(kw.get(0).getName()));

        List<Schedule> sc = service.scheduleList("10000001");
        check("排班数量=14", sc.size() == 14);

        // 医生不存在
        expectError(service, "医生不存在", new ThrowingRunnable() {
            @Override
            public void run() throws Exception {
                service.scheduleList("10009999");
            }
        }, BusinessException.ERR_NOT_FOUND);

        // 医生ID非法
        expectError(service, "医生ID非法", new ThrowingRunnable() {
            @Override
            public void run() throws Exception {
                service.scheduleList("123");
            }
        }, BusinessException.ERR_BAD_REQUEST);

        Session session = new Session("2023000001");
        List<Appointment> appts = service.myAppointments(session);
        check("我的预约=1", appts.size() == 1
                && "已预约".equals(appts.get(0).getStatus()));

        // 未登录
        expectError(service, "未登录查询预约", new ThrowingRunnable() {
            @Override
            public void run() throws Exception {
                service.myAppointments(new Session());
            }
        }, BusinessException.ERR_SESSION);
    }

    private static void testCancellation() throws Exception {
        MemStore store = MemStore.seed();
        MemPatientDao patients = new MemPatientDao(store);
        PatientService service = new PatientService(patients);
        Session user = new Session("2023000001");
        Schedule first = store.schedules.get(0);
        Schedule second = store.schedules.get(1);
        check("预约号补齐12位", "000000000001".equals(store.appointments.get(0).getAppointmentNumber()));
        check("演示预约已扣号", first.getRemain() == 19 && second.getRemain() == 19);
        check("分钟排班", "08:00-08:30".equals(first.getPeriod()));
        expectError(service, "密码错误不注销", () -> service.cancel(user, "4321", "Y"), 401);
        check("未注销时保持号源", first.getRemain() == 19 && user.isValid());
        // 同一患者另有一条损坏的排班，整次注销应失败，不能先回补第一条。
        Appointment other = store.appointments.get(1);
        other.setPatientId(user.getPatientId());
        second.setRemain(20);
        expectError(service, "余量异常拒绝注销", () -> service.cancel(user, "1234", "Y"), 409);
        check("注销失败保留账号、预约和余量", user.isValid() && first.getRemain() == 19
                && Patient.STATUS_NORMAL.equals(patients.findById(user.getPatientId()).getStatus())
                && Appointment.STATUS_BOOKED.equals(store.appointments.get(0).getStatus()));
        other.setPatientId("2023000002");
        second.setRemain(19);
        service.cancel(user, "1234", "Y");
        check("注销只归还本人号源", first.getRemain() == 20 && second.getRemain() == 19);
        check("保留取消记录", Appointment.STATUS_CANCELLED.equals(store.appointments.get(0).getStatus()));
        expectError(service, "重复注销不重复归还", () -> patients.cancel("2023000001"), 403);
        check("余量不超过容量", first.getRemain() == first.getCapacity());
        store.appointments.get(1).setStatus(Appointment.STATUS_DONE);
        patients.cancel("2023000002");
        check("已完成不回补", second.getRemain() == 19
                && Appointment.STATUS_DONE.equals(store.appointments.get(1).getStatus()));
        QueryService queries = new QueryService(new MemQueryDao(store));
        expectError(queries, "非法科室不应查出全部", () -> queries.doctorList("abc", ""), 400);
    }

    private static void testConfig() {
        ServerConfig named = new ServerConfig(new String[]{"--mode=jdbc", "--port=8123",
                "--jdbc-url=jdbc:mysql://localhost/demo", "--db-user=demo", "--db-pass=abc"});
        check("命名参数不被位置参数覆盖", named.port == 8123 && "demo".equals(named.jdbcUser)
                && "abc".equals(named.jdbcPassword) && "jdbc:mysql://localhost/demo".equals(named.jdbcUrl));
        ServerConfig legacy = new ServerConfig(new String[]{"8124", "jdbc:test", "demo", "abc"});
        check("兼容旧位置参数", legacy.port == 8124 && "jdbc:test".equals(legacy.jdbcUrl)
                && "demo".equals(legacy.jdbcUser) && "abc".equals(legacy.jdbcPassword));
    }

    // ---- 辅助 ----

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static void expectError(Object svc, String name, ThrowingRunnable r, int code) {
        try {
            r.run();
            fail(name, "期望抛出错误码 " + code + " 但未抛出");
        } catch (BusinessException e) {
            if (e.getCode() == code) {
                pass(name);
            } else {
                fail(name, "错误码不匹配: 期望 " + code + " 实际 " + e.getCode());
            }
        } catch (Exception e) {
            fail(name, "非业务异常: " + e);
        }
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            pass(name);
        } else {
            fail(name, "断言失败");
        }
    }

    private static void pass(String name) {
        passed++;
        System.out.println("[PASS] " + name);
    }

    private static void fail(String name, String reason) {
        failed++;
        System.out.println("[FAIL] " + name + " -> " + reason);
    }
}