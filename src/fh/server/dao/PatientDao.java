package fh.server.dao;

import fh.common.entity.Patient;

/** 患者数据访问接口（jdbc / mem 两套实现）。 */
public interface PatientDao {

    void insert(Patient p) throws Exception;

    Patient findById(String id) throws Exception;

    /** 按身份证号查询，用于注册时校验身份证唯一（含已注销账号）。 */
    Patient findByIdCard(String idCard) throws Exception;

    /** 仅更新可修改字段：name/pwd/phone/gender（R13 保护 id、idCard）。 */
    void update(Patient p, boolean changePassword) throws Exception;

    /**
     * 注销（软删除）：将患者状态置为“已注销”，
     * 并连带将其尚未开始的“已预约”记录置为“已取消”并归还号源（JDBC 下在同一事务内完成）。
     */
    void cancel(String id) throws Exception;
}