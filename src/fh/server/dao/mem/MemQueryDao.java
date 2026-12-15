package fh.server.dao.mem;

import fh.common.entity.Appointment;
import fh.common.entity.Department;
import fh.common.entity.Doctor;
import fh.common.entity.Schedule;
import fh.server.dao.QueryDao;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** 查询 DAO 的内存实现。 */
public class MemQueryDao implements QueryDao {

    private final MemStore store;

    public MemQueryDao(MemStore store) {
        this.store = store;
    }

    @Override
    public List<Department> listDepartments() throws Exception {
        List<Department> list = new ArrayList<Department>(store.departments.values());
        Collections.sort(list, new Comparator<Department>() {
            @Override
            public int compare(Department a, Department b) {
                return Integer.compare(a.getId(), b.getId());
            }
        });
        return list;
    }

    @Override
    public Doctor findDoctor(String id) throws Exception {
        synchronized (store) {
            Doctor d = store.doctors.get(id);
            return d == null || store.disabledDoctors.contains(id) ? null : copy(d);
        }
    }

    @Override
    public List<Doctor> listDoctors(int deptId, String keyword) throws Exception {
        synchronized (store) {
            return listDoctorsSnapshot(deptId, keyword);
        }
    }

    private List<Doctor> listDoctorsSnapshot(int deptId, String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        List<Doctor> list = new ArrayList<Doctor>();
        for (Doctor d : store.doctors.values()) {
            if (store.disabledDoctors.contains(d.getId())) continue;
            if (deptId != 0 && d.getDeptId() != deptId) {
                continue;
            }
            if (kw.length() > 0) {
                boolean hit = d.getId().contains(kw) || d.getName().contains(kw)
                        || (d.getSpecialty() != null && d.getSpecialty().contains(kw));
                if (!hit) {
                    continue;
                }
            }
            list.add(copy(d));
        }
        Collections.sort(list, new Comparator<Doctor>() {
            @Override
            public int compare(Doctor a, Doctor b) {
                return a.getId().compareTo(b.getId());
            }
        });
        return list;
    }

    @Override
    public List<Schedule> listSchedules(String doctorId) throws Exception {
        synchronized (store) {
            return listSchedulesSnapshot(doctorId);
        }
    }

    private List<Schedule> listSchedulesSnapshot(String doctorId) {
        LocalDate today = LocalDate.now();
        List<Schedule> list = new ArrayList<Schedule>();
        if (store.disabledDoctors.contains(doctorId)) return list;
        for (Schedule sc : store.schedules) {
            if (!doctorId.equals(sc.getDoctorId())) {
                continue;
            }
            if (LocalDate.parse(sc.getSchedDate()).isBefore(today)) {
                continue;
            }
            list.add(copy(sc));
        }
        Collections.sort(list, new Comparator<Schedule>() {
            @Override
            public int compare(Schedule a, Schedule b) {
                int c = a.getSchedDate().compareTo(b.getSchedDate());
                if (c != 0) {
                    return c;
                }
                return a.getPeriod().compareTo(b.getPeriod());
            }
        });
        return list;
    }

    @Override
    public List<Appointment> listAppointments(String patientId) throws Exception {
        synchronized (store) {
            return listAppointmentsSnapshot(patientId);
        }
    }

    private List<Appointment> listAppointmentsSnapshot(String patientId) {
        List<Appointment> list = new ArrayList<Appointment>();
        for (Appointment a : store.appointments) {
            if (patientId.equals(a.getPatientId())) {
                Appointment record = copy(a);
                Doctor doctor = store.doctors.get(a.getDoctorId());
                if (doctor != null) record.setDoctorName(doctor.getName());
                list.add(record);
            }
        }
        list.sort(Comparator.comparing(Appointment::getSchedDate)
                .thenComparing(Appointment::getPeriod).thenComparingLong(Appointment::getId));
        return list;
    }

    private static Doctor copy(Doctor d) {
        return new Doctor(d.getId(), d.getName(), d.getTitle(), d.getSpecialty(),
                d.getDeptId(), d.getDeptName());
    }

    private static Schedule copy(Schedule sc) {
        return new Schedule(sc.getId(), sc.getDoctorId(), sc.getDeptId(), sc.getSchedDate(),
                sc.getPeriod(), sc.getCapacity(), sc.getRemain());
    }

    private static Appointment copy(Appointment a) {
        Appointment b = new Appointment();
        b.setId(a.getId());
        b.setPatientId(a.getPatientId());
        b.setScheduleId(a.getScheduleId());
        b.setDoctorId(a.getDoctorId());
        b.setDoctorName(a.getDoctorName());
        b.setDeptName(a.getDeptName());
        b.setSchedDate(a.getSchedDate());
        b.setPeriod(a.getPeriod());
        b.setStatus(a.getStatus());
        b.setCreateTime(a.getCreateTime());
        return b;
    }
}