package fh.server.hospital;

import fh.common.BusinessException;
import fh.common.Response;
import fh.common.Validator;
import fh.common.entity.Department;
import fh.common.entity.Doctor;
import fh.common.entity.Schedule;
import fh.server.dao.HospitalDao;
import fh.server.dao.HospitalDao.Records;
import fh.server.report.ReportService;
import fh.server.service.QueryService;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;

/** 医院写业务。手工操作和批量导入共享字段规则、排班冲突判断及事务入口。 */
public final class HospitalService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private final HospitalDao dao;
    private final QueryService queries;
    private final ReportService reports;
    private final SecureRandom random = new SecureRandom();

    public HospitalService(HospitalDao dao, QueryService queries) {
        this(dao, queries, null);
    }

    public HospitalService(HospitalDao dao, QueryService queries, ReportService reports) {
        this.dao = dao;
        this.queries = queries;
        this.reports = reports;
    }

    public Response execute(String command, Map<String, String> fields) throws Exception {
        switch (command) {
            case "DOCTOR_ADD": case "DOCTOR_UPDATE":
                boolean add = command.equals("DOCTOR_ADD");
                Doctor doctor = doctor(fields, queries.deptList(), add);
                String hash = hash(fields.get("pwd"));
                return dao.transaction(db -> {
                    if (add) {
                        requireNew(db, doctor);
                    } else {
                        Doctor old = active(db, doctor.getId());
                        if (old.getDeptId() != doctor.getDeptId() && db.hasSchedules(old.getId())) {
                            throw new BusinessException(409, "医生已有排班，不能直接更换科室");
                        }
                    }
                    db.saveDoctor(doctor, hash, add);
                    return Response.ok(add ? "已添加医生" : "已更新医生资料");
                });
            case "DOCTOR_DELETE":
                return dao.transaction(db -> removeDoctor(db, fields.get("id")));
            case "SCHEDULE_ADD": case "SCHEDULE_UPDATE":
                long id = command.equals("SCHEDULE_ADD") ? 0 : scheduleId(fields);
                return dao.transaction(db -> {
                    Doctor owner = active(db, fields.get("doctorId"));
                    Schedule slot = schedule(fields, owner, id);
                    if (id != 0) {
                        Schedule old = existing(db, id);
                        if (!old.getDoctorId().equals(owner.getId())) throw new BusinessException(409, "不能更换排班医生");
                        boolean moved = !old.getSchedDate().equals(slot.getSchedDate()) || !old.getPeriod().equals(slot.getPeriod());
                        if (moved && db.hasHistory(id)) throw new BusinessException(409, "排班已有预约记录，不能改期");
                        slot.setRemain(old.remainingAfterResize(slot.getCapacity()));
                    }
                    requireFree(db, slot);
                    Response result = Response.ok(id == 0 ? "已新增排班" : "已更新排班");
                    result.addRecord(String.valueOf(db.saveSchedule(slot)), String.valueOf(slot.getRemain()));
                    return result;
                });
            case "SCHEDULE_DELETE":
                return dao.transaction(db -> {
                    long key = scheduleId(fields);
                    existing(db, key);
                    if (db.hasHistory(key)) throw new BusinessException(409, "排班已有预约记录，不能删除");
                    db.deleteSchedule(key);
                    return Response.ok("已删除排班");
                });
            case "HOSPITAL_PREVIEW": case "HOSPITAL_IMPORT":
                List<HospitalWorkbook.Row> rows = HospitalWorkbook.read(fields.get("content"));
                // 科室查询在借用事务连接前完成，连接池大小为 1 时也能导入。
                List<Department> departments = queries.deptList();
                return dao.transaction(db -> importRows(db, departments, rows, command.equals("HOSPITAL_IMPORT")));
            default:
                if (reports != null && reports.handles(command)) {
                    return reports.execute(command, fields);
                }
                throw new BusinessException(400, "未知管理命令");
        }
    }

    private Response removeDoctor(Records db, String id) throws Exception {
        active(db, id);
        boolean scheduled = db.hasSchedules(id);
        if (db.hasBookings(id, true)) throw new BusinessException(409, "有未完成的预约，不能删除医生");
        boolean history = db.hasBookings(id, false) || db.hasPastSchedule(id);
        if (scheduled && !history) throw new BusinessException(409, "请先删除该医生的排班");
        db.removeDoctor(id, history);
        return Response.ok(history ? "已停用医生，保留历史记录" : "已删除医生");
    }

    private static void requireNew(Records db, Doctor d) throws Exception {
        if (db.doctor(d.getId()) != null) throw new BusinessException(409, "医生ID已存在或已停用");
    }

    private static Doctor active(Records db, String id) throws Exception {
        if (!Validator.checkDoctorId(id)) throw new BusinessException(400, "医生ID必须为8位数字");
        Doctor doctor = db.doctor(id);
        if (doctor == null || db.disabled(id)) throw new BusinessException(404, "医生ID不存在或已停用");
        return doctor;
    }

    private static Doctor doctor(Map<String, String> f, List<Department> departments, boolean add) throws BusinessException {
        String id = f.get("id"), name = f.getOrDefault("name", "").trim(), pwd = f.getOrDefault("pwd", "");
        String title = f.getOrDefault("title", "").trim(), specialty = f.getOrDefault("specialty", "").trim();
        if (!Validator.checkDoctorId(id)) throw new BusinessException(400, "医生ID必须为8位数字");
        if (!Validator.checkName(name)) throw new BusinessException(400, "姓名须为1至20个字符且不含数字");
        if ((add || !pwd.isEmpty()) && !Validator.checkPassword(pwd)) throw new BusinessException(400, "密码须为 4 至 128 位，不能包含空白字符");
        if (title.length() > 20) throw new BusinessException(400, "职称不能超过20个字符");
        if (specialty.length() > 200) throw new BusinessException(400, "专长不能超过200个字符");
        for (Department dept : departments) {
            boolean match = f.containsKey("deptId") ? String.valueOf(dept.getId()).equals(f.get("deptId"))
                    : dept.getName().equals(f.get("department"));
            if (match) return new Doctor(id, name, title, specialty, dept.getId(), dept.getName());
        }
        throw new BusinessException(400, "科室不存在");
    }

    private String hash(String pwd) throws Exception {
        if (pwd == null || pwd.isEmpty()) return null;
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        PBEKeySpec spec = new PBEKeySpec(pwd.toCharArray(), salt, 120000, 256);
        byte[] digest = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        spec.clearPassword();
        Base64.Encoder encoder = Base64.getEncoder();
        return "pbkdf2-sha256$120000$" + encoder.encodeToString(salt) + "$" + encoder.encodeToString(digest);
    }

    private static long scheduleId(Map<String, String> f) throws BusinessException {
        try {
            long id = Long.parseLong(f.get("id"));
            if (id > 0) return id;
        } catch (NumberFormatException ignored) { }
        throw new BusinessException(400, "排班编号须为正整数");
    }

    private static Schedule existing(Records db, long id) throws Exception {
        Schedule old = db.schedule(id);
        if (old == null) throw new BusinessException(404, "排班不存在，请刷新");
        LocalDateTime start = LocalDateTime.parse(old.getSchedDate() + "T" + old.getPeriod().substring(0, 5));
        if (!start.isAfter(LocalDateTime.now(ZONE))) throw new BusinessException(409, "已开始的排班不能修改或删除");
        return old;
    }

    private static Schedule schedule(Map<String, String> f, Doctor d, long id) throws BusinessException {
        LocalDate date;
        try {
            date = LocalDate.parse(f.getOrDefault("schedDate", ""));
        } catch (DateTimeException e) {
            throw new BusinessException(400, "排班日期须为有效的 yyyy-MM-dd");
        }
        if (!Schedule.supportsYear(date.getYear())) {
            throw new BusinessException(400, "排班年份须在 " + Schedule.FIRST_YEAR + " 至 " + Schedule.LAST_YEAR + " 年之间");
        }
        String start = f.getOrDefault("startTime", ""), end = f.getOrDefault("endTime", "");
        if (!start.matches("([01]\\d|2[0-3]):(00|30)") || start.equals("23:30")) {
            throw new BusinessException(400, "开始时间须为整点或半点，且不跨日");
        }
        if (!LocalTime.parse(start).plusMinutes(30).toString().equals(end)) {
            throw new BusinessException(400, "结束时间须比开始时间晚30分钟（HH:mm）");
        }
        if (!date.atTime(LocalTime.parse(start)).isAfter(LocalDateTime.now(ZONE))) {
            throw new BusinessException(400, "排班开始时间必须晚于当前北京时间");
        }
        int count;
        try {
            count = Integer.parseInt(f.get("capacity"));
            if (count <= 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            throw new BusinessException(400, "总号源须为正整数");
        }
        return new Schedule(id, d.getId(), d.getDeptId(), date.toString(), start + "-" + end, count, count);
    }

    private static void requireFree(Records db, Schedule s) throws Exception {
        if (db.overlaps(s)) throw new BusinessException(409, "开始时间与现有排班冲突");
    }

    /** 先收集整批错误，再按医生、排班顺序落库。预览与提交分别读取当前数据。 */
    private Response importRows(Records db, List<Department> departments, List<HospitalWorkbook.Row> rows,
                                boolean commit) throws Exception {
        Map<String, Doctor> doctors = new LinkedHashMap<>();
        Map<String, String> passwords = new HashMap<>();
        Map<String, Schedule> slots = new LinkedHashMap<>();
        Response errors = Response.error(400, "请修正以下数据，整批未写入");
        Response result = Response.ok();
        for (HospitalWorkbook.Row row : rows) {
            Map<String, String> f = row.fields;
            try {
                if (row.isDoctor()) {
                    Doctor d = doctor(f, departments, true);
                    requireNew(db, d);
                    if (doctors.putIfAbsent(d.getId(), d) != null) throw new BusinessException(409, "医生ID在文件内重复");
                    passwords.put(d.getId(), f.get("pwd"));
                    result.addRecord(row.sheet, row.number, d.getId(), d.getName(), d.getDeptName(), d.getTitle(), d.getSpecialty());
                } else {
                    String id = f.get("doctorId");
                    Doctor d = doctors.containsKey(id) ? doctors.get(id) : active(db, id);
                    Schedule s = schedule(f, d, 0);
                    requireFree(db, s);
                    String key = id + s.getSchedDate() + s.getPeriod();
                    if (slots.putIfAbsent(key, s) != null) throw new BusinessException(409, "开始时间与文件内排班重复");
                    result.addRecord(row.sheet, row.number, id, d.getName(), s.getSchedDate(), s.getPeriod(), s.getCapacity() + " 号");
                }
            } catch (BusinessException e) {
                errors.addRecord(row.sheet, row.number, e.getMessage());
            }
        }
        if (!errors.getRecords().isEmpty()) return errors;
        if (commit) {
            for (Doctor d : doctors.values()) db.saveDoctor(d, hash(passwords.get(d.getId())), true);
            for (Schedule slot : slots.values()) db.saveSchedule(slot);
        }
        result.setMessage((commit ? "已导入" : "校验通过，待导入") + "医生 " + doctors.size() + " 位，排班 " + slots.size() + " 条");
        return result;
    }
}
