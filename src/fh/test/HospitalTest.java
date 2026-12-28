package fh.test;

import fh.common.BusinessException;
import fh.common.Response;
import fh.common.entity.Doctor;
import fh.common.entity.Schedule;
import fh.server.dao.HospitalDao;
import fh.server.Session;
import fh.common.entity.Appointment;
import fh.server.dao.mem.*;
import fh.server.hospital.HospitalService;
import fh.server.service.QueryService;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.*;

/** 只在新建的演示数据上运行。通过患者查询接口核对每次写入的结果。 */
public final class HospitalTest {
    private final HospitalDao dao;
    private final HospitalService service;
    private final QueryService queries;
    private int passed;

    public HospitalTest(HospitalDao dao, QueryService queries) {
        this.dao = dao;
        this.queries = queries;
        service = new HospitalService(dao, queries);
    }

    static int memory() throws Exception {
        MemStore store = MemStore.seed();
        HospitalTest test = new HospitalTest(new MemHospitalDao(store), new QueryService(new MemQueryDao(store)));
        test.run();
        for (Appointment a : store.appointments) a.setStatus(Appointment.STATUS_DONE);
        test.service.execute("DOCTOR_DELETE", fields("id", "10000001"));
        test.check("停用医生不再对患者开放", test.queries.doctorList("0", "10000001").isEmpty());
        test.check("停用后历史预约可查", test.queries.myAppointments(new Session("2023000001")).size() == 1);
        test.reject("停用编号不能重用", 409, "DOCTOR_ADD", fields("id", "10000001", "deptId", "1", "pwd", "test1234", "name", "李华"));
        store.schedules.stream().filter(s -> s.getDoctorId().equals("10000002"))
                .forEach(s -> s.setSchedDate(LocalDate.now().minusDays(1).toString()));
        test.service.execute("DOCTOR_DELETE", fields("id", "10000002"));
        test.check("只有往日排班仍可停用", test.queries.doctorList("0", "10000002").isEmpty());
        return test.passed;
    }

    private void check(String label, boolean ok) {
        if (!ok) throw new AssertionError(label);
        System.out.println("[PASS] " + label);
        passed++;
    }

    private void reject(String label, int code, String cmd, Map<String,String> fields) throws Exception {
        try {
            check(label, service.execute(cmd, fields).getCode() == code);
        } catch (BusinessException e) {
            check(label, e.getCode() == code);
        }
    }

    private static Map<String,String> fields(String... values) {
        Map<String,String> map = new HashMap<>();
        for (int i = 0; i < values.length; i += 2) map.put(values[i], values[i + 1]);
        return map;
    }

    private static Map<String,String> file(String name) throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get("examples", name + ".xls"));
        return fields("content", Base64.getEncoder().encodeToString(bytes));
    }

    public int run() throws Exception {
        String id = "00001009";
        Map<String,String> doctor = fields("id", id, "name", "周宁", "pwd", "test1234", "deptId", "5");
        service.execute("DOCTOR_ADD", doctor);
        check("医生编号保留前导零", queries.doctorList("5", id).size() == 1);
        reject("医生编号判重", 409, "DOCTOR_ADD", doctor);
        doctor.put("pwd", "");
        doctor.put("name", "周平");
        service.execute("DOCTOR_UPDATE", doctor);
        check("患者端看到更新后的医生", queries.doctorList("5", "周平").size() == 1);
        String title = String.join("", Collections.nCopies(19, "医")) + "𠮷";
        String specialty = String.join("", Collections.nCopies(199, "病")) + "𠮷";
        doctor.put("title", title);
        doctor.put("specialty", specialty);
        service.execute("DOCTOR_UPDATE", doctor);
        Doctor saved = queries.doctorList("5", id).get(0);
        check("职称20字和专长200字含扩展汉字可保存", title.equals(saved.getTitle()) && specialty.equals(saved.getSpecialty()));
        doctor.put("title", title + "师");
        reject("职称21字被拒", 400, "DOCTOR_UPDATE", doctor);
        doctor.remove("title");
        doctor.put("specialty", specialty + "医");
        reject("专长超长", 400, "DOCTOR_UPDATE", doctor);
        doctor.put("specialty", "ECG 90% A_B");
        service.execute("DOCTOR_UPDATE", doctor);
        check("检索按字面匹配百分号和下划线", queries.doctorList("0", "%").size() == 1
                && queries.doctorList("0", "_").size() == 1 && queries.doctorList("0", "A%B").isEmpty());
        check("英文关键词区分大小写", queries.doctorList("5", "ECG").size() == 1 && queries.doctorList("5", "ecg").isEmpty());
        doctor.remove("specialty");
        Map<String,String> slot = fields("doctorId", id, "schedDate", LocalDate.now().plusDays(1).toString(),
                "startTime", "08:00", "endTime", "08:30", "capacity", "5");
        Map<String,String> edge = new HashMap<>(slot);
        edge.put("schedDate", "2100-01-01");
        reject("拒绝超出报表范围的排班", 400, "SCHEDULE_ADD", edge);
        edge.put("schedDate", "2099-12-31");
        String last = service.execute("SCHEDULE_ADD", edge).getRecords().get(0)[0];
        check("允许报表范围最后一天排班", queries.scheduleList(id).size() == 1);
        service.execute("SCHEDULE_DELETE", fields("id", last));
        edge.put("schedDate", LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).toString());
        edge.put("startTime", "00:00");
        edge.put("endTime", "00:30");
        reject("拒绝当天已经开始的排班", 400, "SCHEDULE_ADD", edge);
        String key = service.execute("SCHEDULE_ADD", slot).getRecords().get(0)[0];
        edge.put("id", key);
        reject("不能改期至已开始的时段", 400, "SCHEDULE_UPDATE", edge);
        check("新增排班自动设置余量", queries.scheduleList(id).get(0).getRemain() == 5);
        reject("重复排班", 409, "SCHEDULE_ADD", slot);
        reject("有排班不能直接删除医生", 409, "DOCTOR_DELETE", doctor);
        doctor.put("deptId", "1");
        reject("有排班禁止转科", 409, "DOCTOR_UPDATE", doctor);
        slot.put("id", key);
        slot.put("endTime", "09:00");
        reject("非法时间跨度", 400, "SCHEDULE_UPDATE", slot);
        slot.put("startTime", "08:30");
        service.execute("SCHEDULE_UPDATE", slot);
        check("无预约可改期", queries.scheduleList(id).get(0).getPeriod().equals("08:30-09:00"));
        service.execute("SCHEDULE_DELETE", slot);
        check("无历史排班可删", queries.scheduleList(id).isEmpty());
        service.execute("DOCTOR_DELETE", doctor);
        check("无历史医生可删", queries.doctorList("0", id).isEmpty());

        // 直接构造已到点的排班，模拟从未来排班进入已开诊的状态。
        String pastId = "00001010";
        service.execute("DOCTOR_ADD", fields("id", pastId, "deptId", "5", "pwd", "test1234", "name", "陈平"));
        String today = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).toString();
        long started = dao.transaction(db -> db.saveSchedule(new Schedule(0, pastId, 5, today, "00:00-00:30", 5, 5)));
        reject("当天已开诊的排班不能删除", 409, "SCHEDULE_DELETE", fields("id", String.valueOf(started)));
        service.execute("DOCTOR_DELETE", fields("id", pastId));
        check("只有当天已开始的排班可停用医生并保留历史", dao.transaction(db -> db.disabled(pastId) && db.schedule(started) != null));

        Schedule first = queries.scheduleList("10000001").get(0);
        Map<String,String> booked = fields("id", String.valueOf(first.getId()), "doctorId", first.getDoctorId(),
                "schedDate", first.getSchedDate(), "startTime", "08:00", "endTime", "08:30", "capacity", "7");
        reject("已有预约拒绝删班", 409, "SCHEDULE_DELETE", booked);
        reject("未完成预约拒绝删除医生", 409, "DOCTOR_DELETE", fields("id", first.getDoctorId()));
        service.execute("SCHEDULE_UPDATE", booked);
        check("调整容量保留已占用数量", queries.scheduleList(first.getDoctorId()).get(0).getRemain() == 6);
        booked.put("schedDate", LocalDate.now().plusDays(20).toString());
        reject("已有预约拒绝改期", 409, "SCHEDULE_UPDATE", booked);
        try {
            new Schedule(1, id, 1, "", "", 10, 2).remainingAfterResize(7);
            throw new AssertionError("不能缩至已占用数量以下");
        } catch (BusinessException e) { check("容量下限", e.getCode() == 409); }

        reject("空模板没有数据", 400, "HOSPITAL_PREVIEW", file("医院导入模板"));
        reject("损坏工作簿", 400, "HOSPITAL_IMPORT", fields("content", "YWJj"));
        Response errors = service.execute("HOSPITAL_IMPORT", file("错误示例"));
        check("错误定位到工作表及行号", errors.getCode() == 400 && errors.getRecords().size() == 5
                && Arrays.equals(errors.getRecords().get(0), new String[]{"医生信息", "3", "医生ID必须为8位数字"}));
        check("错误批次的有效医生也不写入", queries.doctorList("0", "10009999").isEmpty());
        Map<String,String> sample = file("正常导入");
        Response preview = service.execute("HOSPITAL_PREVIEW", sample);
        check("预览两位医生和三条排班", preview.isOk() && preview.getRecords().size() == 5);
        check("预览隐藏密码且不写库", !Arrays.toString(preview.getRecords().get(0)).contains("demo0701")
                && queries.doctorList("0", "00100007").isEmpty());
        Map<String,String> conflict = fields("id", "10000008", "deptId", "1", "pwd", "test1234", "name", "王华");
        service.execute("DOCTOR_ADD", conflict);
        reject("预览后有并发修改，提交重新校验", 400, "HOSPITAL_IMPORT", sample);
        check("冲突时不写入其余医生", queries.doctorList("0", "00100007").isEmpty());
        service.execute("DOCTOR_DELETE", conflict);
        check("提交成功", service.execute("HOSPITAL_IMPORT", sample).isOk());
        check("患者端查到两位新医生的三条排班", queries.scheduleList("00100007").size() == 2
                && queries.scheduleList("10000008").size() == 1);
        reject("重复导入不覆盖", 400, "HOSPITAL_IMPORT", sample);
        // 主动在第一笔写入后制造失败，分别验证内存副本和 JDBC 事务回滚。
        try {
            dao.transaction(db -> {
                db.removeDoctor("00100007", true);
                throw new BusinessException(409, "测试回滚");
            });
        } catch (BusinessException e) {
            check("写入后异常完整回滚", queries.doctorList("0", "00100007").size() == 1);
        }
        return passed;
    }
}
