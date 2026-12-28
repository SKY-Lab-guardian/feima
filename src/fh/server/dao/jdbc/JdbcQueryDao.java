package fh.server.dao.jdbc;

import fh.common.entity.Appointment;
import fh.common.entity.Department;
import fh.common.entity.Doctor;
import fh.common.entity.Schedule;
import fh.server.dao.QueryDao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

/** 查询 DAO 的 MySQL 实现。 */
public class JdbcQueryDao implements QueryDao {

    // 维持患者端的 period 返回列，数据库按 TIME 排序和判重。
    private static final String PERIOD = "CONCAT(TIME_FORMAT(s.start_time, '%H:%i'), '-', "
            + "TIME_FORMAT(s.end_time, '%H:%i')) AS period";
    private final ConnectionPool pool;

    public JdbcQueryDao(ConnectionPool pool) {
        this.pool = pool;
    }

    @Override
    public List<Department> listDepartments() throws Exception {
        Connection c = pool.getConnection();
        try {
            PreparedStatement ps = c.prepareStatement(
                    "SELECT id, name, description FROM department ORDER BY id");
            try {
                ResultSet rs = ps.executeQuery();
                try {
                    List<Department> list = new ArrayList<Department>();
                    while (rs.next()) {
                        Department d = new Department();
                        d.setId(rs.getInt("id"));
                        d.setName(rs.getString("name"));
                        d.setDescription(rs.getString("description"));
                        list.add(d);
                    }
                    return list;
                } finally {
                    rs.close();
                }
            } finally {
                ps.close();
            }
        } finally {
            pool.release(c);
        }
    }

    @Override
    public Doctor findDoctor(String id) throws Exception {
        Connection c = pool.getConnection();
        try {
            PreparedStatement ps = c.prepareStatement(
                    "SELECT d.id, d.dept_id, d.name, d.title, d.specialty, dep.name AS dept_name "
                    + "FROM doctor d JOIN department dep ON d.dept_id = dep.id WHERE d.active=1 AND d.id = ?");
            try {
                ps.setString(1, id);
                ResultSet rs = ps.executeQuery();
                try {
                    if (rs.next()) {
                        Doctor d = new Doctor();
                        d.setId(rs.getString("id"));
                        d.setDeptId(rs.getInt("dept_id"));
                        d.setName(rs.getString("name"));
                        d.setTitle(rs.getString("title"));
                        d.setSpecialty(rs.getString("specialty"));
                        d.setDeptName(rs.getString("dept_name"));
                        return d;
                    }
                    return null;
                } finally {
                    rs.close();
                }
            } finally {
                ps.close();
            }
        } finally {
            pool.release(c);
        }
    }

    @Override
    public List<Doctor> listDoctors(int deptId, String keyword) throws Exception {
        String kw = keyword == null ? "" : keyword.trim();
        Connection c = pool.getConnection();
        try {
            PreparedStatement ps = c.prepareStatement(
                    "SELECT d.id, d.dept_id, d.name, d.title, d.specialty, dep.name AS dept_name "
                    + "FROM doctor d JOIN department dep ON d.dept_id = dep.id "
                    + "WHERE d.active=1 AND (? = 0 OR d.dept_id = ?) "
                    // 与内存端 String.contains 一致，按字面匹配，% 和 _ 不是通配符。
                    + "AND (LOCATE(?, d.name COLLATE utf8mb4_bin)>0 OR LOCATE(?, d.specialty COLLATE utf8mb4_bin)>0 "
                    + "OR LOCATE(?, d.id COLLATE utf8mb4_bin)>0) "
                    + "ORDER BY d.id");
            try {
                ps.setInt(1, deptId);
                ps.setInt(2, deptId);
                ps.setString(3, kw);
                ps.setString(4, kw);
                ps.setString(5, kw);
                ResultSet rs = ps.executeQuery();
                try {
                    List<Doctor> list = new ArrayList<Doctor>();
                    while (rs.next()) {
                        Doctor d = new Doctor();
                        d.setId(rs.getString("id"));
                        d.setDeptId(rs.getInt("dept_id"));
                        d.setName(rs.getString("name"));
                        d.setTitle(rs.getString("title"));
                        d.setSpecialty(rs.getString("specialty"));
                        d.setDeptName(rs.getString("dept_name"));
                        list.add(d);
                    }
                    return list;
                } finally {
                    rs.close();
                }
            } finally {
                ps.close();
            }
        } finally {
            pool.release(c);
        }
    }

    @Override
    public List<Schedule> listSchedules(String doctorId) throws Exception {
        Connection c = pool.getConnection();
        try {
            PreparedStatement ps = c.prepareStatement(
                    "SELECT id, doctor_id, dept_id, sched_date, " + PERIOD + ", capacity, remain "
                    + "FROM schedule s WHERE doctor_id = ? AND sched_date >= CURDATE() "
                    + "AND EXISTS (SELECT 1 FROM doctor d WHERE d.id=s.doctor_id AND d.active=1) "
                    + "ORDER BY sched_date, start_time");
            try {
                ps.setString(1, doctorId);
                ResultSet rs = ps.executeQuery();
                try {
                    List<Schedule> list = new ArrayList<Schedule>();
                    while (rs.next()) {
                        Schedule sc = new Schedule();
                        sc.setId(rs.getLong("id"));
                        sc.setDoctorId(rs.getString("doctor_id"));
                        sc.setDeptId(rs.getInt("dept_id"));
                        sc.setSchedDate(rs.getString("sched_date"));
                        sc.setPeriod(rs.getString("period"));
                        sc.setCapacity(rs.getInt("capacity"));
                        sc.setRemain(rs.getInt("remain"));
                        list.add(sc);
                    }
                    return list;
                } finally {
                    rs.close();
                }
            } finally {
                ps.close();
            }
        } finally {
            pool.release(c);
        }
    }

    @Override
    public List<Appointment> listAppointments(String patientId) throws Exception {
        Connection c = pool.getConnection();
        try {
            PreparedStatement ps = c.prepareStatement(
                    "SELECT a.id, a.patient_id, a.schedule_id, s.doctor_id, "
                    + "d.name AS doctor_name, dep.name AS dept_name, s.sched_date, " + PERIOD + ", "
                    + "a.status, a.create_time "
                    + "FROM appointment a "
                    + "JOIN schedule s ON a.schedule_id = s.id "
                    + "JOIN doctor d ON s.doctor_id = d.id "
                    + "JOIN department dep ON s.dept_id = dep.id "
                    + "WHERE a.patient_id = ? ORDER BY s.sched_date, s.start_time, a.id");
            try {
                ps.setString(1, patientId);
                ResultSet rs = ps.executeQuery();
                try {
                    List<Appointment> list = new ArrayList<Appointment>();
                    while (rs.next()) {
                        Appointment a = new Appointment();
                        a.setId(rs.getLong("id"));
                        a.setPatientId(rs.getString("patient_id"));
                        a.setScheduleId(rs.getLong("schedule_id"));
                        a.setDoctorId(rs.getString("doctor_id"));
                        a.setDoctorName(rs.getString("doctor_name"));
                        a.setDeptName(rs.getString("dept_name"));
                        a.setSchedDate(rs.getString("sched_date"));
                        a.setPeriod(rs.getString("period"));
                        a.setStatus(rs.getString("status"));
                        a.setCreateTime(rs.getString("create_time"));
                        list.add(a);
                    }
                    return list;
                } finally {
                    rs.close();
                }
            } finally {
                ps.close();
            }
        } finally {
            pool.release(c);
        }
    }
}