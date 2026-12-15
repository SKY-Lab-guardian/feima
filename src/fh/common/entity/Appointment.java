package fh.common.entity;

/** 预约实体（患者模块只读，注销时连带取消）。 */
public class Appointment {
    public static final String STATUS_BOOKED = "已预约";
    public static final String STATUS_CANCELLED = "已取消";
    public static final String STATUS_DONE = "已完成";

    private long id;
    private String patientId;
    private long scheduleId;
    private String doctorId;
    private String doctorName;
    private String deptName;
    private String schedDate; // yyyy-MM-dd
    private String period;
    private String status;
    private String createTime;

    public Appointment() {
    }

    /** R9：内部自增主键在接口和界面上统一显示为 12 位。 */
    public String getAppointmentNumber() {
        return String.format(java.util.Locale.ROOT, "%012d", id);
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getPatientId() {
        return patientId;
    }

    public void setPatientId(String patientId) {
        this.patientId = patientId;
    }

    public long getScheduleId() {
        return scheduleId;
    }

    public void setScheduleId(long scheduleId) {
        this.scheduleId = scheduleId;
    }

    public String getDoctorId() {
        return doctorId;
    }

    public void setDoctorId(String doctorId) {
        this.doctorId = doctorId;
    }

    public String getDoctorName() {
        return doctorName;
    }

    public void setDoctorName(String doctorName) {
        this.doctorName = doctorName;
    }

    public String getDeptName() {
        return deptName;
    }

    public void setDeptName(String deptName) {
        this.deptName = deptName;
    }

    public String getSchedDate() {
        return schedDate;
    }

    public void setSchedDate(String schedDate) {
        this.schedDate = schedDate;
    }

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getCreateTime() {
        return createTime;
    }

    public void setCreateTime(String createTime) {
        this.createTime = createTime;
    }
}