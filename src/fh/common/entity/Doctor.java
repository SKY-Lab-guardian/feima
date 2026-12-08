package fh.common.entity;

/** 医生实体。 */
public class Doctor {
    private String id;        // 8 位数字
    private String name;
    private String title;     // 职称
    private String specialty; // 专长 ≤200
    private int deptId;
    private String deptName;  // 冗余字段，方便展示

    public Doctor() {
    }

    public Doctor(String id, String name, String title, String specialty, int deptId, String deptName) {
        this.id = id;
        this.name = name;
        this.title = title;
        this.specialty = specialty;
        this.deptId = deptId;
        this.deptName = deptName;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSpecialty() {
        return specialty;
    }

    public void setSpecialty(String specialty) {
        this.specialty = specialty;
    }

    public int getDeptId() {
        return deptId;
    }

    public void setDeptId(int deptId) {
        this.deptId = deptId;
    }

    public String getDeptName() {
        return deptName;
    }

    public void setDeptName(String deptName) {
        this.deptName = deptName;
    }
}