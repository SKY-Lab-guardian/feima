package fh.server.dao.jdbc;

import fh.common.BusinessException;
import fh.common.entity.Doctor;
import fh.common.entity.Schedule;
import fh.server.dao.HospitalDao;

import java.sql.*;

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
                    throw new BusinessException(409, "医生或排班已发生变化，请刷新后重试");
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

        public boolean hasPastSchedule(String id) throws SQLException {
            return exists("SELECT id FROM schedule WHERE doctor_id=? AND sched_date < CURDATE() FOR UPDATE", id);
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
