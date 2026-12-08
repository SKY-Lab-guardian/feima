package fh.server.dao;

import fh.common.entity.Appointment;
import fh.common.entity.Department;
import fh.common.entity.Doctor;
import fh.common.entity.Schedule;

import java.util.List;

/** 查询数据访问接口（jdbc / mem 两套实现）。 */
public interface QueryDao {

    List<Department> listDepartments() throws Exception;

    /** 按医生 ID 查询，用于排班查询前的存在性校验。 */
    Doctor findDoctor(String id) throws Exception;

    /** deptId=0 查全部；keyword 匹配医生姓名或专长。 */
    List<Doctor> listDoctors(int deptId, String keyword) throws Exception;

    /** 医生排班（今天及以后）。 */
    List<Schedule> listSchedules(String doctorId) throws Exception;

    List<Appointment> listAppointments(String patientId) throws Exception;
}