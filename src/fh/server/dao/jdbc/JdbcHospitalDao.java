package fh.server.dao.jdbc;

import fh.common.BusinessException;
import fh.common.entity.Doctor;
import fh.common.entity.Appointment;
import fh.common.entity.Schedule;
import fh.server.dao.HospitalDao;

import java.sql.*;
import java.time.LocalDateTime;

public final class JdbcHospitalDao implements HospitalDao {
    private final ConnectionPool pool;

    public JdbcHospitalDao(ConnectionPool pool) { this.pool = pool; }

    @Override
    public <T> T transaction(Work<T> work) throws Exception {
        Connection c = pool.getConnection();
        try {
            c.setAutoCommit(false);
            try {
                T result = work.run(new Batch(c));
                c.commit();
                return result;
            } catch (Exception e) {
                c.rollback();
                if (e instanceof SQLIntegrityConstraintViolationException || e instanceof SQLTransactionRollbackException) {
                    throw new BusinessException(409, "数据已发生变化，请刷新后重试");
                }
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        } finally {
            pool.release(c);
        }
    }

    private static final class Batch implements Records {
        private final Connection c;
        Batch(Connection c) { this.c = c; }

        private boolean exists(String sql, Object... args) throws SQLException {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
                try (ResultSet rows = ps.executeQuery()) { return rows.next(); }
            }
        }

        @Override
        public boolean lockActivePatient(String patient) throws SQLException {
            return exists("SELECT id FROM patient WHERE id=? AND status='正常' FOR UPDATE", patient);
        }

        @Override
        public String scheduleOwner(long key) throws SQLException {
            try (PreparedStatement ps = c.prepareStatement("SELECT doctor_id FROM schedule WHERE id=?")) {
                ps.setLong(1, key);
                try (ResultSet r = ps.executeQuery()) { return r.next() ? r.getString(1) : null; }
            }
        }

        @Override
        public boolean occupied(String patient, Schedule slot) throws SQLException {
            // 排班固定为整点或半点开始的 30 分钟。患者行已加锁，此处不会并发插入同一患者的预约。
            return exists("SELECT 1 FROM appointment a JOIN schedule s ON a.schedule_id=s.id "
                    + "WHERE a.patient_id=? AND a.status<>'已取消' AND s.sched_date=? AND s.start_time=? LIMIT 1",
                    patient, slot.getSchedDate(), slot.getPeriod().substring(0, 5));
        }

        @Override
        public Appointment appointment(long id) throws SQLException {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT patient_id,schedule_id,status FROM appointment WHERE id=?")) {
                ps.setLong(1, id);
                try (ResultSet r = ps.executeQuery()) {
                    if (!r.next()) return null;
                    Appointment a = new Appointment();
                    a.setId(id);
                    a.setPatientId(r.getString(1));
                    a.setScheduleId(r.getLong(2));
                    a.setStatus(r.getString(3));
                    return a;
                }
            }
        }

        @Override
        public long insertBooking(Appointment a) throws SQLException {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO appointment(patient_id,schedule_id,status,create_time) VALUES(?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, a.getPatientId());
                ps.setLong(2, a.getScheduleId());
                ps.setString(3, a.getStatus());
                ps.setString(4, a.getCreateTime());
                if (ps.executeUpdate() != 1) throw new SQLException("预约未写入");
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) throw new SQLException("未取得预约号");
                    return keys.getLong(1);
                }
            }
        }

        @Override
        public void transition(long id, String status) throws Exception {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE appointment SET status=? WHERE id=? AND status='已预约'")) {
                ps.setString(1, status);
                ps.setLong(2, id);
                if (ps.executeUpdate() != 1) throw new BusinessException(409, "预约已取消或已完成，请刷新记录");
            }
        }

        @Override
        public void changeRemaining(long id, int delta) throws Exception {
            if (delta != 1 && delta != -1) throw new IllegalArgumentException("号源变更量无效");
            String condition = delta < 0 ? "remain > 0" : "remain < capacity";
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE schedule SET remain=remain+? WHERE id=? AND " + condition)) {
                ps.setInt(1, delta);
                ps.setLong(2, id);
                if (ps.executeUpdate() != 1) throw new BusinessException(409, "号源余量异常，操作已撤销");
            }
        }

        public Doctor doctor(String id) throws SQLException {
            try (PreparedStatement ps = c.prepareStatement("SELECT * FROM doctor WHERE id=? FOR UPDATE")) {
                ps.setString(1, id);
                try (ResultSet r = ps.executeQuery()) {
                    if (!r.next()) return null;
                    return new Doctor(id, r.getString("name"), r.getString("title"), r.getString("specialty"),
                            r.getInt("dept_id"), null);
                }
            }
        }

        public boolean disabled(String id) throws SQLException {
            return exists("SELECT 1 FROM doctor WHERE id=? AND active=0 FOR UPDATE", id);
        }

        public void saveDoctor(Doctor d, String hash, boolean create) throws SQLException {
            String sql = create ? "INSERT INTO doctor(name,dept_id,title,specialty,pwd_hash,id) VALUES(?,?,?,?,?,?)"
                    : "UPDATE doctor SET name=?,dept_id=?,title=?,specialty=?,pwd_hash=COALESCE(?,pwd_hash) WHERE id=?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, d.getName());
                ps.setInt(2, d.getDeptId());
                ps.setString(3, d.getTitle());
                ps.setString(4, d.getSpecialty());
                ps.setString(5, hash);
                ps.setString(6, d.getId());
                ps.executeUpdate();
            }
        }

        public void removeDoctor(String id, boolean keepHistory) throws SQLException {
            String sql = keepHistory ? "UPDATE doctor SET active=0 WHERE id=?" : "DELETE FROM doctor WHERE id=?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, id);
                ps.executeUpdate();
            }
        }

        public boolean hasSchedules(String id) throws SQLException {
            return exists("SELECT id FROM schedule WHERE doctor_id=? FOR UPDATE", id);
        }

        public boolean hasStartedSchedule(String id, LocalDateTime now) throws SQLException {
            return exists("SELECT id FROM schedule WHERE doctor_id=? AND TIMESTAMP(sched_date,start_time)<=? FOR UPDATE",
                    id, now);
        }

        public boolean hasBookings(String id, boolean pendingOnly) throws SQLException {
            return exists("SELECT a.id FROM schedule s JOIN appointment a ON a.schedule_id=s.id "
                    + "WHERE s.doctor_id=? " + (pendingOnly ? "AND a.status='已预约' " : "") + "FOR UPDATE", id);
        }

        public Schedule schedule(long id) throws SQLException {
            try (PreparedStatement ps = c.prepareStatement("SELECT * FROM schedule WHERE id=? FOR UPDATE")) {
                ps.setLong(1, id);
                try (ResultSet r = ps.executeQuery()) {
                    if (!r.next()) return null;
                    String period = r.getTime("start_time").toLocalTime() + "-" + r.getTime("end_time").toLocalTime();
                    return new Schedule(id, r.getString("doctor_id"), r.getInt("dept_id"), r.getString("sched_date"),
                            period, r.getInt("capacity"), r.getInt("remain"));
                }
            }
        }

        public boolean hasHistory(long id) throws SQLException {
            return exists("SELECT id FROM appointment WHERE schedule_id=? FOR UPDATE", id);
        }

        public boolean overlaps(Schedule s) throws SQLException {
            return exists("SELECT id FROM schedule WHERE doctor_id=? AND sched_date=? AND start_time=? AND id<>? FOR UPDATE",
                    s.getDoctorId(), s.getSchedDate(), s.getPeriod().substring(0, 5), s.getId());
        }

        public long saveSchedule(Schedule s) throws SQLException {
            boolean add = s.getId() == 0;
            String sql = add ? "INSERT INTO schedule(doctor_id,dept_id,sched_date,start_time,end_time,capacity,remain) VALUES(?,?,?,?,?,?,?)"
                    : "UPDATE schedule SET doctor_id=?,dept_id=?,sched_date=?,start_time=?,end_time=?,capacity=?,remain=? WHERE id=?";
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, s.getDoctorId());
                ps.setInt(2, s.getDeptId());
                ps.setString(3, s.getSchedDate());
                ps.setString(4, s.getPeriod().substring(0, 5));
                ps.setString(5, s.getPeriod().substring(6));
                ps.setInt(6, s.getCapacity());
                ps.setInt(7, s.getRemain());
                if (!add) ps.setLong(8, s.getId());
                ps.executeUpdate();
                if (!add) return s.getId();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return keys.getLong(1);
                }
            }
        }

        public void deleteSchedule(long id) throws SQLException {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM schedule WHERE id=?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
        }
    }
}
