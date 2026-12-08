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
import fh.server.dao.PatientDao;
import fh.server.dao.QueryDao;
import fh.server.dao.mem.MemPatientDao;
import fh.server.dao.mem.MemQueryDao;
import fh.server.dao.mem.MemStore;
import fh.server.service.PatientService;
import fh.server.service.QueryService;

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
        check("R3 身份证非18位", !Validator.checkIdCard("11010120030115"));
        check("R4 手机号合法", Validator.checkPhone("13800138001"));
        check("R4 手机号非法", !Validator.checkPhone("12800138001"));
        check("R5 性别合法", Validator.checkGender("M") && Validator.checkGender("女"));
        check("R5 性别非法", !Validator.checkGender("X"));
        check("R6 密码合法", Validator.checkPassword("1234"));
        check("R6 密码过短", !Validator.checkPassword("123"));
        check("R7 姓名合法", Validator.checkName("张三"));
        check("R7 姓名超长", !Validator.checkName("这是一个超过二十个字符长度的姓名测试用例字符串"));
        check("R8 年满10岁", Validator.checkAge("110101200301150016"));
        check("R8 未满10岁", !Validator.checkAge("110101201801010013"));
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
                        "110101201901010010", "13700137005", "M");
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
                && "abcd".equals(updated.getPwd()));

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