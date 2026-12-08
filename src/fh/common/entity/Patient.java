package fh.common.entity;

/**
 * 患者实体。
 * R13：id 与 idCard 注册后不可修改；其余字段（name/pwd/phone/gender）可改。
 */
public class Patient {
    private String id;      // 10 位数字
    private String name;    // ≤20
    private String pwd;     // ≥4
    private String idCard;  // 18 位
    private String phone;   // 11 位
    private String gender;  // M/F
    private String status = "正常"; // 正常 / 已注销

    public static final String STATUS_NORMAL = "正常";
    public static final String STATUS_CANCELLED = "已注销";

    public Patient() {
    }

    public Patient(String id, String name, String pwd, String idCard, String phone, String gender) {
        this.id = id;
        this.name = name;
        this.pwd = pwd;
        this.idCard = idCard;
        this.phone = phone;
        this.gender = gender;
        this.status = STATUS_NORMAL;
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

    public String getPwd() {
        return pwd;
    }

    public void setPwd(String pwd) {
        this.pwd = pwd;
    }

    public String getIdCard() {
        return idCard;
    }

    public void setIdCard(String idCard) {
        this.idCard = idCard;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}