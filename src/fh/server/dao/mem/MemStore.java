package fh.server.dao.mem;

import fh.common.entity.Appointment;
import fh.common.entity.Department;
import fh.common.entity.Doctor;
import fh.common.entity.Patient;
import fh.common.entity.Schedule;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 内存共享数据容器：jdbc 之外的演示/测试模式使用。
 * 种子数据与 sql/hospital.sql 保持一致（6 科室、6 医生、84 排班、2 患者）。
 */
public class MemStore {

    public final Map<String, Patient> patients = new ConcurrentHashMap<String, Patient>();
    public final Map<Integer, Department> departments = new LinkedHashMap<Integer, Department>();
    public final Map<String, Doctor> doctors = new LinkedHashMap<String, Doctor>();
    final Map<String, String> doctorPasswords = new java.util.HashMap<>();
    final java.util.Set<String> disabledDoctors = new java.util.HashSet<>();
    long nextScheduleId = 1;
    public final List<Schedule> schedules = new ArrayList<Schedule>();
    public final List<Appointment> appointments = new CopyOnWriteArrayList<Appointment>();

    /** 生成一份带种子数据的内存存储。 */
    public static MemStore seed() {
        MemStore s = new MemStore();

        s.departments.put(1, new Department(1, "心血管内科", "冠心病、高血压、心律失常等"));
        s.departments.put(2, new Department(2, "神经内科", "头痛、眩晕、脑血管疾病等"));
        s.departments.put(3, new Department(3, "消化内科", "胃炎、肠炎、肝胆疾病等"));
        s.departments.put(4, new Department(4, "呼吸内科", "哮喘、肺炎、慢阻肺等"));
        s.departments.put(5, new Department(5, "骨科", "骨折、关节、脊柱疾病等"));
        s.departments.put(6, new Department(6, "儿科", "儿童常见病与保健"));

        addDoctor(s, "10000001", 1, "王明", "主任医师", "冠心病介入治疗、高血压管理",
                "pbkdf2-sha256$120000$FOcA1aY4uoWHZKNRPVTXNg==$FHra9gHAose7lozA4bjJXqQt9VUUVEIOcR+NhEbQUlM=");
        addDoctor(s, "10000002", 2, "李静", "副主任医师", "脑血管疾病、癫痫",
                "pbkdf2-sha256$120000$UYJcdCHU1tpSivzmCZC1oQ==$IGIXj0KIvxJ5bq9yscvHnnzsanfBNtGT3EfKLGGohBU=");
        addDoctor(s, "10000003", 3, "张伟", "主治医师", "消化性溃疡、慢性胃炎",
                "pbkdf2-sha256$120000$ER1B6ZmwDeGuHxK8eksGRQ==$yhZbrn8aDEEQeOI1konAWm7FC/CD66ZsyCd5dQTTL7Q=");
        addDoctor(s, "10000004", 4, "陈芳", "副主任医师", "支气管哮喘、慢阻肺",
                "pbkdf2-sha256$120000$zUgx3PkeRESV0gr2iAJHFg==$y7+ElVynuKCnCzghllDN1yDzdB9geFup8kYjIA9pVmE=");
        addDoctor(s, "10000005", 5, "刘强", "主任医师", "关节置换、脊柱微创",
                "pbkdf2-sha256$120000$52UDNANYN2Ks3yZEN6XLtw==$tp5wHKM8gakv2nTlaU2bmDuC1i5EIiW5y7gSahaHZBE=");
        addDoctor(s, "10000006", 6, "赵敏", "主治医师", "小儿呼吸道感染、儿童保健",
                "pbkdf2-sha256$120000$AkfJ8Rdkx0dDQsK6Ylw6lQ==$dWESGum9LnWL+sARKxlgOvro/PzROIrvOC+d4PXyxJQ=");

        // 84 条排班：6 医生 × 14 天
        LocalDate firstDay = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).plusDays(1);
        DateTimeFormatter fmt = DateTimeFormatter.ISO_LOCAL_DATE;
        long sid = 1;
        for (Doctor d : s.doctors.values()) {
            for (int day = 0; day < 14; day++) {
                String period = (day % 2 == 0) ? "08:00-08:30" : "14:00-14:30";
                s.schedules.add(new Schedule(sid++, d.getId(), d.getDeptId(),
                        firstDay.plusDays(day).format(fmt), period, 20, 20));
            }
        }

        s.patients.put("2023000001",
                new Patient("2023000001", "张三", "$fm1$6kcQaT5OQcGmtLUOSpSeDrhEDJjoTZeHmQx5dXoVsKg", "110101200301150015", "13800138001", "M"));
        s.patients.put("2023000002",
                new Patient("2023000002", "李四", "$fm1$UsY9LHP+Qto+VHjxuNBCrP9p5WHEFO0+G0N8JYNWEfE", "310101200208200038", "13900139002", "F"));

        // 2 条演示预约（关联前两条排班）
        s.appointments.add(appt(1, "2023000001", 1, s));
        s.appointments.add(appt(2, "2023000002", 2, s));

        s.nextScheduleId = sid;
        return s;
    }

    private static void addDoctor(MemStore s, String id, int deptId, String name,
                                  String title, String specialty, String passwordHash) {
        s.doctorPasswords.put(id, passwordHash);
        String deptName = s.departments.get(deptId).getName();
        s.doctors.put(id, new Doctor(id, name, title, specialty, deptId, deptName));
    }

    private static Appointment appt(long id, String patientId, long scheduleId, MemStore s) {
        Appointment a = new Appointment();
        a.setId(id);
        a.setPatientId(patientId);
        a.setScheduleId(scheduleId);
        a.setStatus(Appointment.STATUS_BOOKED);
        a.setCreateTime(java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"))
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        Schedule sc = null;
        for (Schedule x : s.schedules) {
            if (x.getId() == scheduleId) {
                sc = x;
                break;
            }
        }
        if (sc != null) {
            sc.setRemain(sc.getRemain() - 1);
            a.setDoctorId(sc.getDoctorId());
            a.setSchedDate(sc.getSchedDate());
            a.setPeriod(sc.getPeriod());
            Doctor doc = s.doctors.get(sc.getDoctorId());
            if (doc != null) {
                a.setDoctorName(doc.getName());
                a.setDeptName(doc.getDeptName());
            }
        }
        return a;
    }
}