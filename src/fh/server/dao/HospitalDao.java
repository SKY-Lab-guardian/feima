package fh.server.dao;

import fh.common.entity.Doctor;
import fh.common.entity.Schedule;

import java.time.LocalDateTime;

/** 一次写操作共用一个事务。查询、校验和写入在同一连接或同一把内存锁下进行。 */
public interface HospitalDao {
    interface Work<T> {
        T run(Records records) throws Exception;
    }

    <T> T transaction(Work<T> work) throws Exception;

    interface Records extends AppointmentDao {
        // 停用医生仍占用原编号，患者端应过滤。
        Doctor doctor(String id) throws Exception;
        boolean disabled(String id) throws Exception;
        void saveDoctor(Doctor doctor, String passwordHash, boolean create) throws Exception;
        void removeDoctor(String id, boolean keepHistory) throws Exception;
        boolean hasSchedules(String doctorId) throws Exception;
        boolean hasStartedSchedule(String doctorId, LocalDateTime now) throws Exception;
        boolean hasBookings(String doctorId, boolean pendingOnly) throws Exception;
        Schedule schedule(long id) throws Exception;
        boolean hasHistory(long scheduleId) throws Exception;
        boolean overlaps(Schedule schedule) throws Exception;
        long saveSchedule(Schedule schedule) throws Exception;
        void deleteSchedule(long id) throws Exception;
    }
}
