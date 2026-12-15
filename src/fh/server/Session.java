package fh.server;

/** 连接级会话：患者与管理员身份互斥，连接断开或注销后失效。 */
public class Session {
    private String patientId;
    private boolean admin;

    public Session() {
    }

    public Session(String patientId) {
        this.patientId = patientId;
        this.admin = false;
    }

    public String getPatientId() {
        return patientId;
    }

    public void setPatientId(String patientId) {
        this.patientId = patientId;
        this.admin = false;
    }

    public boolean isValid() {
        return patientId != null;
    }

    public void loginAdmin() {
        patientId = null;
        admin = true;
    }

    public boolean isAdmin() {
        return admin;
    }

    public void invalidate() {
        this.patientId = null;
        this.admin = false;
    }
}