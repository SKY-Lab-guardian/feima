package fh.server.dao;

import fh.common.entity.Appointment;
import fh.common.entity.Schedule;

/** 在 HospitalDao.transaction 的同一连接/内存批次内访问预约，不能跨事务保存此对象。 */
public interface AppointmentDao {
    boolean lockActivePatient(String patientId) throws Exception;
    String scheduleOwner(long scheduleId) throws Exception;
    boolean occupied(String patientId, Schedule slot) throws Exception;
    Appointment appointment(long id) throws Exception;
    long insertBooking(Appointment a) throws Exception;
    void transition(long id, String newStatus) throws Exception;
    void changeRemaining(long scheduleId, int delta) throws Exception;
}
