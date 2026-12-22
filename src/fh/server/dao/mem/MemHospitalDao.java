package fh.server.dao.mem;

import fh.common.BusinessException;
import fh.common.entity.Patient;
import fh.common.entity.Appointment;
import fh.common.entity.Doctor;
import fh.common.entity.Schedule;
import fh.server.dao.HospitalDao;

import java.util.*;

public final class MemHospitalDao implements HospitalDao {
    private final MemStore store;

    public MemHospitalDao(MemStore store) {
        this.store = store;
    }

    @Override
    public <T> T transaction(Work<T> work) throws Exception {
        synchronized (store) {
            Batch batch = new Batch(store);
            T result = work.run(batch);
            batch.commit();
            return result;
        }
    }

    /** 管理操作只替换记录，不原地修改共享实体。失败时丢弃本次副本。 */
    private static final class Batch implements Records {
        private final MemStore store;
        private final Map<String, Doctor> doctors;
        private final Map<String, String> passwords;
        private final Set<String> disabled;
        private final Map<Long, Schedule> slots = new LinkedHashMap<>();
        private long nextId;

        Batch(MemStore store) {
            this.store = store;
            doctors = new LinkedHashMap<>(store.doctors);
            passwords = new HashMap<>(store.doctorPasswords);
            disabled = new HashSet<>(store.disabledDoctors);
            nextId = store.nextScheduleId;
            for (Schedule s : store.schedules) slots.put(s.getId(), s);
        }

        // 预约和号源一起暂存，只有业务回调全部成功才向其他连接发布。
        private final List<Appointment> additions = new ArrayList<>();
        private final Map<Appointment, String> transitions = new HashMap<>();

        public boolean lockActivePatient(String patient) {
            Patient p = store.patients.get(patient);
            return p != null && Patient.STATUS_NORMAL.equals(p.getStatus());
        }

        public String scheduleOwner(long key) {
            Schedule slot = slots.get(key);
            return slot == null ? null : slot.getDoctorId();
        }

        public boolean occupied(String patient, Schedule slot) {
            for (Appointment a : store.appointments) {
                if (patient.equals(a.getPatientId()) && !Appointment.STATUS_CANCELLED.equals(a.getStatus())
                        && slot.getSchedDate().equals(a.getSchedDate()) && slot.getPeriod().equals(a.getPeriod())) {
                    return true;
                }
            }
            return false;
        }

        public Appointment appointment(long id) {
            for (Appointment a : store.appointments) if (a.getId() == id) return a;
            return null;
        }

        public long insertBooking(Appointment a) {
            long last = store.appointments.stream().mapToLong(Appointment::getId).max().orElse(0L);
            a.setId(last + additions.size() + 1);
            a.setDoctorName(doctors.get(a.getDoctorId()).getName());
            a.setDeptName(store.departments.get(slots.get(a.getScheduleId()).getDeptId()).getName());
            additions.add(a);
            return a.getId();
        }

        public void transition(long id, String status) throws BusinessException {
            Appointment a = appointment(id);
            if (a == null || !Appointment.STATUS_BOOKED.equals(a.getStatus()) || transitions.containsKey(a)) {
                throw new BusinessException(409, "预约已取消或已完成，请刷新记录");
            }
            transitions.put(a, status);
        }

        public void changeRemaining(long id, int delta) throws BusinessException {
            Schedule s = slots.get(id);
            if ((delta != 1 && delta != -1) || s == null || (delta > 0 && s.getRemain() >= s.getCapacity())
                    || (delta < 0 && s.getRemain() <= 0)) {
                throw new BusinessException(409, "号源余量异常，操作已撤销");
            }
            slots.put(id, new Schedule(id, s.getDoctorId(), s.getDeptId(), s.getSchedDate(),
                    s.getPeriod(), s.getCapacity(), s.getRemain() + delta));
        }

        void commit() {
            transitions.forEach(Appointment::setStatus);
            store.appointments.addAll(additions);
            store.doctors.clear();
            store.doctors.putAll(doctors);
            store.doctorPasswords.clear();
            store.doctorPasswords.putAll(passwords);
            store.disabledDoctors.clear();
            store.disabledDoctors.addAll(disabled);
            store.schedules.clear();
            store.schedules.addAll(slots.values());
            store.nextScheduleId = nextId;
        }

        public Doctor doctor(String id) { return doctors.get(id); }
        public boolean disabled(String id) { return disabled.contains(id); }

        public void saveDoctor(Doctor doctor, String hash, boolean create) {
            doctors.put(doctor.getId(), doctor);
            if (hash != null) passwords.put(doctor.getId(), hash);
        }

        public void removeDoctor(String id, boolean keepHistory) {
            if (keepHistory) {
                disabled.add(id);
            } else {
                doctors.remove(id);
                passwords.remove(id);
            }
        }

        public boolean hasSchedules(String id) {
            return slots.values().stream().anyMatch(s -> id.equals(s.getDoctorId()));
        }

        public boolean hasPastSchedule(String id) {
            String today = java.time.LocalDate.now().toString();
            return slots.values().stream().anyMatch(s -> id.equals(s.getDoctorId()) && s.getSchedDate().compareTo(today) < 0);
        }

        public boolean hasBookings(String id, boolean pendingOnly) {
            return store.appointments.stream().anyMatch(a -> id.equals(slots.get(a.getScheduleId()).getDoctorId())
                    && (!pendingOnly || Appointment.STATUS_BOOKED.equals(a.getStatus())));
        }

        public Schedule schedule(long id) { return slots.get(id); }

        public boolean hasHistory(long id) {
            return store.appointments.stream().anyMatch(a -> a.getScheduleId() == id);
        }

        public boolean overlaps(Schedule s) {
            return slots.values().stream().anyMatch(other -> s.getId() != other.getId()
                    && s.getDoctorId().equals(other.getDoctorId()) && s.getSchedDate().equals(other.getSchedDate())
                    && s.getPeriod().equals(other.getPeriod()));
        }

        public long saveSchedule(Schedule s) {
            if (s.getId() == 0) s.setId(nextId++);
            slots.put(s.getId(), s);
            return s.getId();
        }

        public void deleteSchedule(long id) { slots.remove(id); }
    }
}
