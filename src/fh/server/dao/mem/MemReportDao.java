package fh.server.dao.mem;

import fh.common.entity.Appointment;
import fh.common.entity.Department;
import fh.common.entity.Doctor;
import fh.common.entity.Patient;
import fh.common.entity.Schedule;
import fh.server.dao.ReportDao;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 统计报表 DAO 的内存实现，与 MemHospitalDao 共用 store 同步锁。 */
public final class MemReportDao implements ReportDao {
    private final MemStore store;

    public MemReportDao(MemStore store) {
        this.store = store;
    }

    @Override
    public List<AppointmentRow> appointments(LocalDate start, LocalDate end, int limit) {
        synchronized (store) {
            Map<Long, Schedule> slots = inRangeSchedules(start, end);
            List<AppointmentRow> rows = new ArrayList<AppointmentRow>();
            for (Appointment a : store.appointments) {
                Schedule s = slots.get(a.getScheduleId());
                if (s == null) continue;
                Department dep = store.departments.get(s.getDeptId());
                Doctor doc = store.doctors.get(s.getDoctorId());
                Patient pat = store.patients.get(a.getPatientId());
                String deptName = dep != null ? dep.getName() : (a.getDeptName() == null ? "" : a.getDeptName());
                String docName = doc != null ? doc.getName() : (a.getDoctorName() == null ? "" : a.getDoctorName());
                String patName = pat != null ? pat.getName() : "";
                rows.add(new AppointmentRow(a.getId(), s.getSchedDate(), s.getPeriod(), deptName,
                        s.getDoctorId(), docName, a.getPatientId(), patName, a.getStatus(), a.getCreateTime()));
            }
            Collections.sort(rows, new Comparator<AppointmentRow>() {
                @Override
                public int compare(AppointmentRow a, AppointmentRow b) {
                    int c = a.schedDate.compareTo(b.schedDate);
                    if (c != 0) return c;
                    c = a.period.compareTo(b.period);
                    if (c != 0) return c;
                    return Long.compare(a.id, b.id);
                }
            });
            if (rows.size() > limit) {
                return new ArrayList<AppointmentRow>(rows.subList(0, limit));
            }
            return rows;
        }
    }

    @Override
    public Summary summary(LocalDate start, LocalDate end) {
        synchronized (store) {
            Map<Long, Schedule> slots = inRangeSchedules(start, end);
            Map<Integer, Integer> deptValid = new HashMap<Integer, Integer>();
            Map<String, Integer> docSlots = new HashMap<String, Integer>();
            Map<String, Integer> docValid = new HashMap<String, Integer>();
            Map<String, Integer> docDone = new HashMap<String, Integer>();
            for (Schedule s : slots.values()) {
                docSlots.put(s.getDoctorId(), count(docSlots, s.getDoctorId()) + 1);
            }
            int cancelled = 0;
            for (Appointment a : store.appointments) {
                Schedule s = slots.get(a.getScheduleId());
                if (s == null) continue;
                if (Appointment.STATUS_CANCELLED.equals(a.getStatus())) {
                    cancelled++;
                } else {
                    deptValid.put(s.getDeptId(), count(deptValid, s.getDeptId()) + 1);
                    docValid.put(s.getDoctorId(), count(docValid, s.getDoctorId()) + 1);
                    if (Appointment.STATUS_DONE.equals(a.getStatus())) {
                        docDone.put(s.getDoctorId(), count(docDone, s.getDoctorId()) + 1);
                    }
                }
            }
            List<Department> deptList = new ArrayList<Department>(store.departments.values());
            Collections.sort(deptList, Comparator.comparingInt(Department::getId));
            List<DeptStat> depts = new ArrayList<DeptStat>(deptList.size());
            for (Department dep : deptList) {
                depts.add(new DeptStat(dep.getId(), dep.getName(), count(deptValid, dep.getId())));
            }
            List<Doctor> docList = new ArrayList<Doctor>(store.doctors.values());
            Collections.sort(docList, Comparator.comparing(Doctor::getId));
            List<DoctorStat> doctors = new ArrayList<DoctorStat>(docList.size());
            for (Doctor d : docList) {
                Department dep = store.departments.get(d.getDeptId());
                String deptName = dep != null ? dep.getName() : (d.getDeptName() == null ? "" : d.getDeptName());
                boolean active = !store.disabledDoctors.contains(d.getId());
                doctors.add(new DoctorStat(d.getId(), d.getName(), d.getTitle(), deptName, active,
                        count(docSlots, d.getId()), count(docValid, d.getId()), count(docDone, d.getId())));
            }
            return new Summary(depts, doctors, cancelled);
        }
    }

    private Map<Long, Schedule> inRangeSchedules(LocalDate start, LocalDate end) {
        Map<Long, Schedule> map = new HashMap<Long, Schedule>();
        for (Schedule s : store.schedules) {
            LocalDate d = LocalDate.parse(s.getSchedDate());
            if (!d.isBefore(start) && d.isBefore(end)) {
                map.put(s.getId(), s);
            }
        }
        return map;
    }

    private static <K> int count(Map<K, Integer> map, K key) {
        Integer v = map.get(key);
        return v == null ? 0 : v.intValue();
    }
}
