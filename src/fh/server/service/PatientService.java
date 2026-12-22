package fh.server.service;

import fh.common.BusinessException;
import fh.common.Validator;
import fh.common.entity.Patient;
import fh.server.Session;
import fh.server.dao.PatientDao;

/** 患者业务规则：注册/登录/查询/修改/注销。 */
public class PatientService {

    private final PatientDao patientDao;

    public PatientService(PatientDao patientDao) {
        this.patientDao = patientDao;
    }

    /** 注册（R1~R8 统一校验，非法输入抛 400）。 */
    public Patient register(String id, String name, String pwd, String idCard,
                            String phone, String gender) throws Exception {
        validateRegister(id, name, pwd, idCard, phone, gender);
        if (patientDao.findById(id) != null) {
            throw new BusinessException(BusinessException.ERR_CONFLICT, "患者ID已存在");
        }
        if (patientDao.findByIdCard(idCard.trim()) != null) {
            throw new BusinessException(BusinessException.ERR_CONFLICT, "身份证号已被注册");
        }
        Patient p = new Patient(id.trim(), name.trim(), PatientPassword.encode(pwd), idCard.trim(), phone.trim(),
                gender);
        patientDao.insert(p);
        return p;
    }

    private void validateRegister(String id, String name, String pwd, String idCard,
                                  String phone, String gender) throws BusinessException {
        if (!Validator.checkPatientId(id)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "患者ID必须为10位数字");
        }
        if (!Validator.checkName(name)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "姓名须为1~20个字符");
        }
        if (!Validator.checkPassword(pwd)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "密码须为 4 至 128 位，不能包含空白字符");
        }
        if (!Validator.checkIdCard(idCard)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "身份证号须为18位数字，且出生日期和校验位有效");
        }
        if (!Validator.checkAge(idCard)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "患者须年满10岁");
        }
        if (!Validator.checkPhone(phone)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "手机号格式不正确");
        }
        if (!"M".equals(gender) && !"F".equals(gender)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "性别须为M或F");
        }
    }

    /** 登录：校验通过后由调用方建立会话。 */
    public Patient login(String id, String pwd) throws Exception {
        if (!Validator.checkPatientId(id)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "患者ID必须为10位数字");
        }
        Patient p = patientDao.findById(id);
        if (p == null) {
            throw new BusinessException(BusinessException.ERR_NOT_FOUND, "患者不存在");
        }
        if (Patient.STATUS_CANCELLED.equals(p.getStatus())) {
            throw new BusinessException(BusinessException.ERR_FORBIDDEN, "账号已注销");
        }
        if (!PatientPassword.matches(p.getPwd(), pwd)) {
            throw new BusinessException(BusinessException.ERR_UNAUTHORIZED, "密码错误");
        }
        return p;
    }

    /** 查询本人信息。 */
    public Patient profile(Session session) throws Exception {
        requireLogin(session);
        Patient p = patientDao.findById(session.getPatientId());
        if (p == null) {
            throw new BusinessException(BusinessException.ERR_NOT_FOUND, "患者不存在");
        }
        if (!Patient.STATUS_NORMAL.equals(p.getStatus())) {
            session.invalidate();
            throw new BusinessException(440, "账号已失效，请重新登录");
        }
        return p;
    }

    /**
     * 修改本人信息（R13：id 与 idCard 不参与修改；密码为空表示不修改）。
     */
    public Patient updateProfile(Session session, String name, String pwd,
                                 String phone, String gender) throws Exception {
        requireLogin(session);
        Patient p = patientDao.findById(session.getPatientId());
        if (p == null) {
            throw new BusinessException(BusinessException.ERR_NOT_FOUND, "患者不存在");
        }
        if (!Validator.checkName(name)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "姓名须为1~20个字符");
        }
        if (!Validator.checkPhone(phone)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "手机号格式不正确");
        }
        if (!"M".equals(gender) && !"F".equals(gender)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "性别须为M或F");
        }
        if (pwd != null && pwd.length() > 0 && !Validator.checkPassword(pwd)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "密码须为 4 至 128 位，不能包含空白字符");
        }
        p.setName(name.trim());
        p.setPhone(phone.trim());
        p.setGender(gender);
        if (pwd != null && pwd.length() > 0) {
            p.setPwd(PatientPassword.encode(pwd));
        }
        patientDao.update(p, pwd != null && !pwd.isEmpty());
        return p;
    }

    /**
     * 注销（两步）：
     *   第一步 传入密码但未确认（force != Y）时仅校验并提示确认，不执行注销；
     *   第二步 确认（force == Y）后执行软删除，连带取消预约并失效会话。
     */
    public void cancel(Session session, String pwd, String force) throws Exception {
        requireLogin(session);
        Patient p = patientDao.findById(session.getPatientId());
        if (p == null) {
            throw new BusinessException(BusinessException.ERR_NOT_FOUND, "患者不存在");
        }
        if (!PatientPassword.matches(p.getPwd(), pwd)) {
            throw new BusinessException(BusinessException.ERR_UNAUTHORIZED, "密码错误");
        }
        if (!"Y".equalsIgnoreCase(force)) {
            throw new BusinessException(BusinessException.ERR_BAD_REQUEST, "请确认注销操作");
        }
        patientDao.cancel(p.getId());
        session.invalidate();
    }

    private void requireLogin(Session session) throws BusinessException {
        if (session == null || !session.isValid()) {
            throw new BusinessException(BusinessException.ERR_SESSION, "请先登录");
        }
    }
}