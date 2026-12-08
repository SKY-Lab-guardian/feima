package fh.server.dao.mem;

import fh.common.BusinessException;
import fh.common.entity.Appointment;
import fh.common.entity.Patient;
import fh.server.dao.PatientDao;

/** 患者 DAO 的内存实现。 */
public class MemPatientDao implements PatientDao {

    private final MemStore store;

    public MemPatientDao(MemStore store) {
        this.store = store;
    }

    @Override
    public void insert(Patient p) throws Exception {
        Patient copy = copy(p);
        // putIfAbsent 原子判重，配合并发注册测试
        if (store.patients.putIfAbsent(p.getId(), copy) != null) {
            throw new BusinessException(BusinessException.ERR_CONFLICT, "患者ID已存在");
        }
    }

    @Override
    public Patient findById(String id) throws Exception {
        Patient p = store.patients.get(id);
        return p == null ? null : copy(p);
    }

    @Override
    public Patient findByIdCard(String idCard) throws Exception {
        for (Patient p : store.patients.values()) {
            if (p.getIdCard() != null && p.getIdCard().equals(idCard)) {
                return copy(p);
            }
        }
        return null;
    }

    @Override
    public void update(Patient p) throws Exception {
        Patient old = store.patients.get(p.getId());
        if (old == null) {
            throw new BusinessException(BusinessException.ERR_NOT_FOUND, "患者不存在");
        }
        // R13：只更新 name/pwd/phone/gender
        old.setName(p.getName());
        old.setPwd(p.getPwd());
        old.setPhone(p.getPhone());
        old.setGender(p.getGender());
    }

    @Override
    public void cancel(String id) throws Exception {
        Patient old = store.patients.get(id);
        if (old == null) {
            throw new BusinessException(BusinessException.ERR_NOT_FOUND, "患者不存在");
        }
        // 软删除：标记已注销
        old.setStatus(Patient.STATUS_CANCELLED);
        // 连带取消预约
        for (Appointment a : store.appointments) {
            if (id.equals(a.getPatientId()) && Appointment.STATUS_BOOKED.equals(a.getStatus())) {
                a.setStatus(Appointment.STATUS_CANCELLED);
            }
        }
    }

    private static Patient copy(Patient p) {
        Patient c = new Patient(p.getId(), p.getName(), p.getPwd(), p.getIdCard(),
                p.getPhone(), p.getGender());
        c.setStatus(p.getStatus());
        return c;
    }
}