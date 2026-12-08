package fh.server.dao.jdbc;

import fh.common.BusinessException;
import fh.common.entity.Patient;
import fh.server.dao.PatientDao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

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
    public void update(Patient p) throws Exception {
        Connection c = pool.getConnection();
        try {
            // R13：UPDATE 语句不包含 id_card 与 id
            PreparedStatement ps = c.prepareStatement(
                    "UPDATE patient SET name = ?, pwd = ?, phone = ?, gender = ? WHERE id = ?");
            try {
                ps.setString(1, p.getName());
                ps.setString(2, p.getPwd());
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
                // 连带取消未完成预约
                PreparedStatement ps1 = c.prepareStatement(
                        "UPDATE appointment SET status = '已取消' WHERE patient_id = ? AND status = '已预约'");
                try {
                    ps1.setString(1, id);
                    ps1.executeUpdate();
                } finally {
                    ps1.close();
                }

                // 软删除：置为已注销
                PreparedStatement ps2 = c.prepareStatement(
                        "UPDATE patient SET status = '已注销' WHERE id = ?");
                try {
                    ps2.setString(1, id);
                    int rows = ps2.executeUpdate();
                    if (rows == 0) {
                        throw new BusinessException(BusinessException.ERR_NOT_FOUND, "患者不存在");
                    }
                } finally {
                    ps2.close();
                }
                c.commit();
            } catch (Exception e) {
                try {
                    c.rollback();
                } catch (Exception ignored) {
                }
                throw e;
            } finally {
                try {
                    c.setAutoCommit(true);
                } catch (Exception ignored) {
                }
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