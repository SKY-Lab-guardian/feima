package fh.server.dao;

import java.time.LocalDate;
import java.util.List;

/**
 * 统计报表的只读查询。日期区间一律左闭右开，按 schedule.sched_date 归属，
 * 科室取 schedule.dept_id；有效预约指状态不是“已取消”的记录。
 */
public interface ReportDao {

    /** 预约明细，包含全部状态；最多返回 limit 条。 */
    List<AppointmentRow> appointments(LocalDate start, LocalDate end, int limit) throws Exception;

    /** 区间内的科室与医生汇总；全部科室和医生（含停用）都会列出。 */
    Summary summary(LocalDate start, LocalDate end) throws Exception;

    final class AppointmentRow {
        public final long id;
        public final String schedDate, period, deptName, doctorId, doctorName, patientId, patientName, status, createTime;

        public AppointmentRow(long id, String schedDate, String period, String deptName, String doctorId,
                              String doctorName, String patientId, String patientName, String status, String createTime) {
            this.id = id;
            this.schedDate = schedDate;
            this.period = period;
            this.deptName = deptName;
            this.doctorId = doctorId;
            this.doctorName = doctorName;
            this.patientId = patientId;
            this.patientName = patientName == null ? "" : patientName;
            this.status = status;
            this.createTime = createTime == null ? "" : createTime;
        }

        public String appointmentNumber() {
            return String.format(java.util.Locale.ROOT, "%012d", id);
        }
    }

    final class DeptStat {
        public final int deptId;
        public final String deptName;
        public final int valid;

        public DeptStat(int deptId, String deptName, int valid) {
            this.deptId = deptId;
            this.deptName = deptName;
            this.valid = valid;
        }
    }

    final class DoctorStat {
        public final String doctorId, name, title, deptName;
        public final boolean active;
        public final int slots, valid, done;

        public DoctorStat(String doctorId, String name, String title, String deptName, boolean active,
                          int slots, int valid, int done) {
            this.doctorId = doctorId;
            this.name = name;
            this.title = title == null ? "" : title;
            this.deptName = deptName;
            this.active = active;
            this.slots = slots;
            this.valid = valid;
            this.done = done;
        }
    }

    final class Summary {
        public final List<DeptStat> departments;
        public final List<DoctorStat> doctors;
        public final int cancelled;

        public Summary(List<DeptStat> departments, List<DoctorStat> doctors, int cancelled) {
            this.departments = departments;
            this.doctors = doctors;
            this.cancelled = cancelled;
        }

        public int valid() {
            int total = 0;
            for (DeptStat d : departments) total += d.valid;
            return total;
        }

        public int done() {
            int total = 0;
            for (DoctorStat d : doctors) total += d.done;
            return total;
        }

        public DeptStat department(int id) {
            for (DeptStat d : departments) if (d.deptId == id) return d;
            return null;
        }

        public DoctorStat doctor(String id) {
            for (DoctorStat d : doctors) if (d.doctorId.equals(id)) return d;
            return null;
        }
    }
}
