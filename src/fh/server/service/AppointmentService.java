package fh.server.service;

import fh.common.BusinessException;
import fh.common.Response;
import fh.common.entity.Appointment;
import fh.common.entity.Schedule;
import fh.server.Session;
import fh.server.dao.HospitalDao;
import fh.server.dao.HospitalDao.Records;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** 挂号、退号与医院确认就诊。时间和余量以取得排班锁后的服务端数据为准。 */
public final class AppointmentService {
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final HospitalDao dao;
    private final Clock clock;

    public AppointmentService(HospitalDao dao) {
        this(dao, Clock.system(ZoneId.of("Asia/Shanghai")));
    }

    public AppointmentService(HospitalDao dao, Clock clock) {
        this.dao = dao;
        this.clock = clock;
    }

    public Response book(Session session, Map<String, String> fields) throws Exception {
        String patient = patientId(session);
        long key = positiveId(fields.get("scheduleId"), false);
        return dao.transaction(db -> {
            // 先锁患者，防止同一账号在两个连接上同时挂不同医生。再按医院端的医生、排班顺序加锁。
            requireActive(db, patient);
            String owner = db.scheduleOwner(key);
            if (owner == null || db.doctor(owner) == null || db.disabled(owner)) {
                throw new BusinessException(404, "排班不存在或医生已停用，请重新查询");
            }
            Schedule slot = requireSlot(db, key);
            if (!owner.equals(slot.getDoctorId()) || changed(fields, "doctorId", owner)
                    || changed(fields, "schedDate", slot.getSchedDate()) || changed(fields, "period", slot.getPeriod())) {
                throw new BusinessException(409, "排班已更改，请核对新的时间后重新预约");
            }
            if (slot.getRemain() <= 0) throw new BusinessException(409, "该时段已满，请选择其他排班");
            if (db.occupied(patient, slot)) throw new BusinessException(409, "您在该时段已有预约，请勿重复挂号");
            LocalDateTime now = LocalDateTime.now(clock);
            if (!now.isBefore(start(slot))) throw new BusinessException(409, "该时段已开始，不能预约");

            Appointment a = new Appointment();
            a.setPatientId(patient);
            a.setScheduleId(key);
            a.setDoctorId(owner);
            a.setSchedDate(slot.getSchedDate());
            a.setPeriod(slot.getPeriod());
            a.setStatus(Appointment.STATUS_BOOKED);
            a.setCreateTime(now.format(TIMESTAMP));
            db.changeRemaining(key, -1);
            a.setId(db.insertBooking(a));
            if (a.getId() < 1 || a.getId() > 999999999999L) {
                throw new BusinessException(409, "预约号超出 12 位范围，挂号已撤销");
            }
            return result("预约成功", a, Appointment.STATUS_BOOKED, slot.getRemain() - 1);
        });
    }

    public Response cancel(Session session, String number) throws Exception {
        String patient = patientId(session);
        long id = positiveId(number, true);
        return dao.transaction(db -> {
            requireActive(db, patient);
            Appointment a = db.appointment(id);
            if (a == null || !patient.equals(a.getPatientId())) throw new BusinessException(404, "未找到本人的预约");
            Schedule slot = requireSlot(db, a.getScheduleId());
            if (!LocalDateTime.now(clock).isBefore(start(slot))) {
                throw new BusinessException(409, "仅可在就诊时段开始前取消预约");
            }
            // 仅允许从已预约转出，条件更新失败或回补失败会一并回滚。
            db.transition(id, Appointment.STATUS_CANCELLED);
            db.changeRemaining(slot.getId(), 1);
            return result("已取消预约", a, Appointment.STATUS_CANCELLED, slot.getRemain() + 1);
        });
    }

    public Response complete(Session session, String number) throws Exception {
        if (session == null || !session.isAdmin()) throw new BusinessException(403, "需要管理员权限");
        long id = positiveId(number, true);
        return dao.transaction(db -> {
            Appointment a = db.appointment(id);
            if (a == null) throw new BusinessException(404, "预约不存在");
            Schedule slot = requireSlot(db, a.getScheduleId());
            if (LocalDateTime.now(clock).isBefore(start(slot))) throw new BusinessException(409, "尚未到就诊时段");
            db.transition(id, Appointment.STATUS_DONE);
            return result("已确认就诊", a, Appointment.STATUS_DONE, slot.getRemain());
        });
    }

    private static String patientId(Session s) throws BusinessException {
        if (s == null || !s.isValid()) throw new BusinessException(440, "请先登录患者账号");
        return s.getPatientId();
    }

    private static void requireActive(Records db, String patient) throws Exception {
        if (!db.lockActivePatient(patient)) throw new BusinessException(440, "账号已失效，请重新登录");
    }

    private static boolean changed(Map<String, String> f, String key, String current) {
        return f.containsKey(key) && !current.equals(f.get(key));
    }

    private static Schedule requireSlot(Records db, long key) throws Exception {
        Schedule slot = db.schedule(key);
        if (slot == null) throw new BusinessException(404, "未找到排班，请刷新");
        return slot;
    }

    private static LocalDateTime start(Schedule s) {
        return LocalDateTime.parse(s.getSchedDate() + "T" + s.getPeriod().substring(0, 5));
    }

    private static long positiveId(String raw, boolean number) throws BusinessException {
        if (raw != null && raw.matches(number ? "[0-9]{12}" : "[0-9]{1,19}")) {
            try {
                long value = Long.parseLong(raw);
                if (value > 0) return value;
            } catch (NumberFormatException ignored) { /* 19 位溢出 */ }
        }
        throw new BusinessException(400, number ? "预约号须为 12 位非全零数字" : "排班编号须为正整数");
    }

    private static Response result(String message, Appointment a, String status, int remain) {
        Response response = Response.ok(message);
        response.addRecord(a.getAppointmentNumber(), status, String.valueOf(remain));
        return response;
    }
}
