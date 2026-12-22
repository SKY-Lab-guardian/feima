package fh.server.dao.jdbc;

import fh.common.BusinessException;
import fh.common.entity.Patient;
import fh.server.dao.PatientDao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLIntegrityConstraintViolationException;

/** 患者 DAO 的 MySQL 实现。 */
public class JdbcPatientDao implements PatientDao {

    private final ConnectionPool pool;

    public JdbcPatientDao(ConnectionPool pool) {
        this.pool = pool;
    }

    @Override
    public void insert(Patient p) throws Exception {
        Connection c = pool.getConnection();
        try {
            PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO patient(id, name, pwd, id_card, phone, gender, status) "
                    + "VALUES(?,?,?,?,?,?,?)");
            try {
                ps.setString(1, p.getId());
                ps.setString(2, p.getName());
                ps.setString(3, p.getPwd());
                ps.setString(4, p.getIdCard());
                ps.setString(5, p.getPhone());
                ps.setString(6, p.getGender());
                ps.setString(7, p.getStatus() == null ? Patient.STATUS_NORMAL : p.getStatus());
                ps.executeUpdate();
            } catch (SQLIntegrityConstraintViolationException duplicate) {
                throw new BusinessException(BusinessException.ERR_CONFLICT, "患者ID或身份证号已注册");
            } finally {
                ps.close();
            }
        } finally {
            pool.release(c);
        }
    }

    @Override
    public Patient findById(String id) throws Exception {
        Connection c = pool.getConnection();
        try {
            PreparedStatement ps = c.prepareStatement(
                    "SELECT id, name, pwd, id_card, phone, gender, status FROM patient WHERE id = ?");
            try {
                ps.setString(1, id);
                ResultSet rs = ps.executeQuery();
                try {
                    if (rs.next()) {
                        return map(rs);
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
    public Patient findByIdCard(String idCard) throws Exception {
        Connection c = pool.getConnection();
        try {
            PreparedStatement ps = c.prepareStatement(
                    "SELECT id, name, pwd, id_card, phone, gender, status FROM patient WHERE id_card = ?");
            try {
                ps.setString(1, idCard);
                ResultSet rs = ps.executeQuery();
                try {
                    if (rs.next()) {
                        return map(rs);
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
    public void update(Patient p, boolean changePassword) throws Exception {
        Connection c = pool.getConnection();
        try {
            // R13：UPDATE 语句不包含 id_card 与 id
            PreparedStatement ps = c.prepareStatement(
                    "UPDATE patient SET name = ?, pwd = COALESCE(?, pwd), phone = ?, gender = ? WHERE id = ? AND status = '正常'");
            try {
                ps.setString(1, p.getName());
                ps.setString(2, changePassword ? p.getPwd() : null);
                ps.setString(3, p.getPhone());
                ps.setString(4, p.getGender());
                ps.setString(5, p.getId());
                int rows = ps.executeUpdate();
                if (rows == 0) {
                    throw new BusinessException(BusinessException.ERR_NOT_FOUND, "患者不存在");
                }
            } finally {
                ps.close();
            }
        } finally {
            pool.release(c);
        }
    }

    @Override
    public void cancel(String id) throws Exception {
        Connection c = pool.getConnection();
        try {
            c.setAutoCommit(false);
            try {
                // 先锁患者，串行化同一患者的注销和预约操作。
                try (PreparedStatement patient = c.prepareStatement(
                        "UPDATE patient SET status = '已注销' WHERE id = ? AND status = '正常'")) {
                    patient.setString(1, id);
                    if (patient.executeUpdate() != 1) {
                        throw new BusinessException(BusinessException.ERR_FORBIDDEN, "账号不可用");
                    }
                }
                // 患者锁阻止并发挂号。按主键顺序先更新排班，再处理预约，避免与排班管理反向加锁。
                try (PreparedStatement booked = c.prepareStatement(
                        "SELECT a.id, a.schedule_id FROM appointment a JOIN schedule s ON s.id=a.schedule_id "
                        + "WHERE a.patient_id=? AND a.status='已预约' AND TIMESTAMP(s.sched_date,s.start_time)>NOW() "
                        + "ORDER BY a.schedule_id");
                     PreparedStatement release = c.prepareStatement(
                        "UPDATE schedule SET remain=remain+1 WHERE id=? AND remain<capacity "
                        + "AND TIMESTAMP(sched_date,start_time)>NOW()");
                     PreparedStatement cancel = c.prepareStatement(
                        "UPDATE appointment SET status='已取消' WHERE id=? AND status='已预约'")) {
                    booked.setString(1, id);
                    try (ResultSet rows = booked.executeQuery()) {
                        while (rows.next()) {
                            release.setLong(1, rows.getLong(2));
                            cancel.setLong(1, rows.getLong(1));
                            if (release.executeUpdate() != 1 || cancel.executeUpdate() != 1) {
                                throw new BusinessException(409, "预约或号源已变化，注销已撤销，请刷新后重试");
                            }
                        }
                    }
                }
                c.commit();
            } catch (Exception e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        } finally {
            pool.release(c);
        }
    }

    private static Patient map(ResultSet rs) throws Exception {
        Patient p = new Patient();
        p.setId(rs.getString("id"));
        p.setName(rs.getString("name"));
        p.setPwd(rs.getString("pwd"));
        p.setIdCard(rs.getString("id_card"));
        p.setPhone(rs.getString("phone"));
        p.setGender(rs.getString("gender"));
        p.setStatus(rs.getString("status"));
        return p;
    }
}