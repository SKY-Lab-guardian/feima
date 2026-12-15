package fh.server.service;

import fh.common.BusinessException;
import fh.common.Validator;
import fh.common.entity.Appointment;
import fh.common.entity.Department;
import fh.common.entity.Doctor;
import fh.common.entity.Schedule;
import fh.server.Session;
import fh.server.dao.QueryDao;

import java.util.List;

/** 查询业务规则：科室/医生/排班/我的预约。 */
public class QueryService {

    private final QueryDao queryDao;

    public QueryService(QueryDao queryDao) {
        this.queryDao = queryDao;
    }

    public List<Department> deptList() throws Exception {
        return queryDao.listDepartments();
    }

    /** deptId=0 查全部；keyword 模糊匹配姓名/专长。 */
    public List<Doctor> doctorList(String deptId, String keyword) throws Exception {
        int did = 0;
        if (deptId != null && deptId.trim().length() > 0) {
            try {
                did = Integer.parseInt(deptId.trim());
            } catch (NumberFormatException e) {
                throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "科室编号必须为非负整数");
            }
        }
        if (did < 0) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "科室编号必须为非负整数");
        }
        return queryDao.listDoctors(did, keyword);
    }

    /** 医生排班（R2 校验医生 ID，医生不存在抛 404）。 */
    public List<Schedule> scheduleList(String doctorId) throws Exception {
        if (!Validator.checkDoctorId(doctorId)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "医生ID必须为8位数字");
        }
        String id = doctorId.trim();
        if (queryDao.findDoctor(id) == null) {
            throw new BusinessException(BusinessException.ERR_NOT_FOUND, "医生不存在");
        }
        return queryDao.listSchedules(id);
    }

    /** 我的预约（只读，需登录）。 */
    public List<Appointment> myAppointments(Session session) throws Exception {
        if (session == null || !session.isValid()) {
            throw new BusinessException(BusinessException.ERR_SESSION, "请先登录");
        }
        return queryDao.listAppointments(session.getPatientId());
    }
}