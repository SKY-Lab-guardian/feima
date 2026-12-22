package fh.server.dao.jdbc;

import fh.common.entity.Appointment;
import fh.server.dao.ReportDao;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 统计报表 DAO 的 MySQL 实现。 */
public final class JdbcReportDao implements ReportDao {
    private static final String APPOINTMENTS_SQL =
            "SELECT a.id, DATE_FORMAT(s.sched_date, '%Y-%m-%d') AS sched_date, "
            + "CONCAT(TIME_FORMAT(s.start_time, '%H:%i'), '-', TIME_FORMAT(s.end_time, '%H:%i')) AS period, "
            + "dep.name AS dept_name, d.id AS doctor_id, d.name AS doctor_name, "
            + "a.patient_id, p.name AS patient_name, a.status, "
            + "DATE_FORMAT(a.create_time, '%Y-%m-%d %H:%i:%s') AS create_time "
            + "FROM appointment a "
            + "JOIN schedule s ON s.id = a.schedule_id "
            + "JOIN department dep ON dep.id = s.dept_id "
            + "JOIN doctor d ON d.id = s.doctor_id "
            + "LEFT JOIN patient p ON p.id = a.patient_id "
            + "WHERE s.sched_date >= ? AND s.sched_date < ? "
            + "ORDER BY s.sched_date ASC, s.start_time ASC, a.id ASC "
            + "LIMIT ?";

    private static final String DEPT_STATS_SQL =
            "SELECT dep.id, dep.name, COUNT(a.id) AS valid_cnt "
            + "FROM department dep "
            + "LEFT JOIN schedule s ON s.dept_id = dep.id AND s.sched_date >= ? AND s.sched_date < ? "
            + "LEFT JOIN appointment a ON a.schedule_id = s.id AND a.status <> ? "
            + "GROUP BY dep.id, dep.name "
            + "ORDER BY dep.id ASC";

    private static final String DOCTOR_STATS_SQL =
            "SELECT d.id, d.name, d.title, dep.name AS dept_name, d.active, "
            + "COUNT(DISTINCT s.id) AS slots, COUNT(a.id) AS valid_cnt, "
            + "COALESCE(SUM(CASE WHEN a.status = ? THEN 1 ELSE 0 END), 0) AS done_cnt "
            + "FROM doctor d "
            + "JOIN department dep ON dep.id = d.dept_id "
            + "LEFT JOIN schedule s ON s.doctor_id = d.id AND s.sched_date >= ? AND s.sched_date < ? "
            + "LEFT JOIN appointment a ON a.schedule_id = s.id AND a.status <> ? "
            + "GROUP BY d.id, d.name, d.title, dep.name, d.active "
            + "ORDER BY d.id ASC";

    private static final String CANCELLED_COUNT_SQL =
            "SELECT COUNT(a.id) "
            + "FROM appointment a "
            + "JOIN schedule s ON s.id = a.schedule_id "
            + "WHERE s.sched_date >= ? AND s.sched_date < ? AND a.status = ?";

    private final ConnectionPool pool;

    public JdbcReportDao(ConnectionPool pool) {
        this.pool = pool;
    }

    @Override
    public List<AppointmentRow> appointments(LocalDate start, LocalDate end, int limit) throws Exception {
        Connection c = pool.getConnection();
        try {
            try (PreparedStatement ps = c.prepareStatement(APPOINTMENTS_SQL)) {
                ps.setDate(1, Date.valueOf(start));
                ps.setDate(2, Date.valueOf(end));
                ps.setInt(3, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    List<AppointmentRow> rows = new ArrayList<AppointmentRow>();
                    while (rs.next()) {
                        rows.add(new AppointmentRow(
                                rs.getLong("id"),
                                rs.getString("sched_date"),
                                rs.getString("period"),
                                rs.getString("dept_name"),
                                rs.getString("doctor_id"),
                                rs.getString("doctor_name"),
                                rs.getString("patient_id"),
                                rs.getString("patient_name"),
                                rs.getString("status"),
                                rs.getString("create_time")));
                    }
                    return rows;
                }
            }
        } finally {
            pool.release(c);
        }
    }

    @Override
    public Summary summary(LocalDate start, LocalDate end) throws Exception {
        Connection c = pool.getConnection();
        try {
            // 让科室、医生、退号三次查询读取同一快照，避免导出期间其他人挂号导致合计不符。
            int previous = c.getTransactionIsolation();
            try {
                c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
                c.setAutoCommit(false);
                Summary result = readSummary(c, start, end);
                c.commit();
                return result;
            } catch (Exception error) {
                c.rollback();
                throw error;
            } finally {
                c.setAutoCommit(true);
                c.setTransactionIsolation(previous);
            }
        } finally {
            pool.release(c);
        }
    }

    private Summary readSummary(Connection c, LocalDate start, LocalDate end) throws Exception {
        Date from = Date.valueOf(start);
        Date to = Date.valueOf(end);
        List<DeptStat> depts = new ArrayList<DeptStat>();
        try (PreparedStatement ps = c.prepareStatement(DEPT_STATS_SQL)) {
            ps.setDate(1, from);
            ps.setDate(2, to);
            ps.setString(3, Appointment.STATUS_CANCELLED);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    depts.add(new DeptStat(rs.getInt("id"), rs.getString("name"), rs.getInt("valid_cnt")));
                }
            }
        }
        List<DoctorStat> doctors = new ArrayList<DoctorStat>();
        try (PreparedStatement ps = c.prepareStatement(DOCTOR_STATS_SQL)) {
            ps.setString(1, Appointment.STATUS_DONE);
            ps.setDate(2, from);
            ps.setDate(3, to);
            ps.setString(4, Appointment.STATUS_CANCELLED);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    doctors.add(new DoctorStat(
                            rs.getString("id"),
                            rs.getString("name"),
                            rs.getString("title"),
                            rs.getString("dept_name"),
                            rs.getBoolean("active"),
                            rs.getInt("slots"),
                            rs.getInt("valid_cnt"),
                            rs.getInt("done_cnt")));
                }
            }
        }
        int cancelled = 0;
        try (PreparedStatement ps = c.prepareStatement(CANCELLED_COUNT_SQL)) {
            ps.setDate(1, from);
            ps.setDate(2, to);
            ps.setString(3, Appointment.STATUS_CANCELLED);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) cancelled = rs.getInt(1);
            }
        }
        return new Summary(depts, doctors, cancelled);
    }
}
