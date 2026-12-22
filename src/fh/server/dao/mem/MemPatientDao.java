package fh.server.dao.mem;

import fh.common.BusinessException;
import fh.common.entity.Appointment;
import fh.common.entity.Patient;
import fh.common.entity.Schedule;
import fh.server.dao.PatientDao;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 患者 DAO 的内存实现。 */
public class MemPatientDao implements PatientDao {

    private final MemStore store;

    public MemPatientDao(MemStore store) {
        this.store = store;
    }

    @Override
    public void insert(Patient p) throws Exception {
        synchronized (store) {
            if (store.patients.containsKey(p.getId()) || findByIdCard(p.getIdCard()) != null) {
                throw new BusinessException(BusinessException.ERR_CONFLICT, "患者ID或身份证号已注册");
            }
            store.patients.put(p.getId(), copy(p));
        }
    }

    @Override
    public Patient findById(String id) {
        synchronized (store) {
            Patient p = store.patients.get(id);
            return p == null ? null : copy(p);
        }
    }

    @Override
    public Patient findByIdCard(String idCard) {
        synchronized (store) {
            for (Patient p : store.patients.values()) {
                if (idCard.equalsIgnoreCase(p.getIdCard())) {
                    return copy(p);
                }
            }
            return null;
        }
    }

    @Override
    public void update(Patient p, boolean changePassword) throws BusinessException {
        synchronized (store) {
            Patient old = activePatient(p.getId());
            old.setName(p.getName());
            if (changePassword) old.setPwd(p.getPwd());
            old.setPhone(p.getPhone());
            old.setGender(p.getGender());
        }
    }

    @Override
    public void cancel(String id) throws BusinessException {
        synchronized (store) {
            Patient patient = activePatient(id);
            // 所有排班检查通过后再写入，避免中途失败留下部分修改。
            Map<Long, Schedule> schedules = new HashMap<>();
            for (Schedule schedule : store.schedules) {
                schedules.put(schedule.getId(), schedule);
            }
            List<Appointment> booked = new ArrayList<>();
            Map<Schedule, Integer> refunds = new HashMap<>();
            java.time.LocalDateTime now = java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"));
            for (Appointment a : store.appointments) {
                if (id.equals(a.getPatientId()) && Appointment.STATUS_BOOKED.equals(a.getStatus())) {
                    Schedule sc = schedules.get(a.getScheduleId());
                    if (sc != null && !now.isBefore(java.time.LocalDateTime.parse(
                            sc.getSchedDate() + "T" + sc.getPeriod().substring(0, 5)))) continue;
                    if (sc == null || refunds.merge(sc, 1, Integer::sum) > sc.getCapacity() - sc.getRemain()) {
                        throw new BusinessException(BusinessException.ERR_CONFLICT, "排班余量异常，注销已撤销");
                    }
                    booked.add(a);
                }
            }
            refunds.forEach((sc, count) -> sc.setRemain(sc.getRemain() + count));
            booked.forEach(a -> a.setStatus(Appointment.STATUS_CANCELLED));
            patient.setStatus(Patient.STATUS_CANCELLED);
        }
    }

    private Patient activePatient(String id) throws BusinessException {
        Patient patient = store.patients.get(id);
        if (patient == null) {
            throw new BusinessException(BusinessException.ERR_NOT_FOUND, "患者不存在");
        }
        if (Patient.STATUS_CANCELLED.equals(patient.getStatus())) {
            throw new BusinessException(BusinessException.ERR_FORBIDDEN, "账号已注销");
        }
        return patient;
    }

    private static Patient copy(Patient p) {
        Patient c = new Patient(p.getId(), p.getName(), p.getPwd(), p.getIdCard(),
                p.getPhone(), p.getGender());
        c.setStatus(p.getStatus());
        return c;
    }
}