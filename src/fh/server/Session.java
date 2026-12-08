package fh.server;

/** 连接级会话：登录后记住患者身份，连接断开或注销后失效。 */
public class Session {
    private String patientId;
    private boolean valid;

    public Session() {
    }

    public Session(String patientId) {
        this.patientId = patientId;
        this.valid = patientId != null;
    }

    public String getPatientId() {
        return patientId;
    }

    public void setPatientId(String patientId) {
        this.patientId = patientId;
        this.valid = patientId != null;
    }

    public boolean isValid() {
        return valid && patientId != null;
    }

    public void invalidate() {
        this.patientId = null;
        this.valid = false;
    }
}