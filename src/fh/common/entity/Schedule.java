package fh.common.entity;

import fh.common.BusinessException;
import java.time.LocalDateTime;

/** 排班实体。 */
public class Schedule {
    /** 挂号、就诊登记和月报必须覆盖同一业务年份。 */
    public static final int FIRST_YEAR = 2000;
    public static final int LAST_YEAR = 2099;

    public static boolean supportsYear(int year) {
        return year >= FIRST_YEAR && year <= LAST_YEAR;
    }

    private long id;
    private String doctorId; // 8 位
    private int deptId;
    private String schedDate; // yyyy-MM-dd
    private String period;    // HH:mm-HH:mm
    private int capacity;
    private int remain;

    public Schedule() {
    }

    public Schedule(long id, String doctorId, int deptId, String schedDate, String period,
                    int capacity, int remain) {
        this.id = id;
        this.doctorId = doctorId;
        this.deptId = deptId;
        this.schedDate = schedDate;
        this.period = period;
        this.capacity = capacity;
        this.remain = remain;
    }

    public boolean hasStarted(LocalDateTime now) {
        return !LocalDateTime.parse(schedDate + "T" + period.substring(0, 5)).isAfter(now);
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getDoctorId() {
        return doctorId;
    }

    public void setDoctorId(String doctorId) {
        this.doctorId = doctorId;
    }

    public int getDeptId() {
        return deptId;
    }

    public void setDeptId(int deptId) {
        this.deptId = deptId;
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

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    /** 改容量时保留已占用的名额，包括已完成的预约。 */
    public int remainingAfterResize(int newCapacity) throws BusinessException {
        int used = capacity - remain;
        if (newCapacity < used) {
            throw new BusinessException(BusinessException.ERR_CONFLICT, "已占用 " + used + " 个号源，总号源不能更小");
        }
        return newCapacity - used;
    }

    public int getRemain() {
        return remain;
    }

    public void setRemain(int remain) {
        this.remain = remain;
    }
}