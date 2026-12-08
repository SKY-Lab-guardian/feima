-- 飞马星球医院预约挂号微系统 · 患者端
-- 建库建表 + 种子数据
-- 执行方式：mysql -u root -p < hospital.sql

CREATE DATABASE IF NOT EXISTS feima_hospital
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;

USE feima_hospital;

-- 科室表
CREATE TABLE IF NOT EXISTS department (
  id          INT          NOT NULL AUTO_INCREMENT,
  name        VARCHAR(30)  NOT NULL,
  description VARCHAR(200) DEFAULT NULL,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 医生表
CREATE TABLE IF NOT EXISTS doctor (
  id        CHAR(8)      NOT NULL,
  dept_id   INT          NOT NULL,
  name      VARCHAR(20)  NOT NULL,
  title     VARCHAR(20)  DEFAULT NULL,
  specialty VARCHAR(200) DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_dept (dept_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 患者表
CREATE TABLE IF NOT EXISTS patient (
  id      CHAR(10)     NOT NULL,
  name    VARCHAR(20)  NOT NULL,
  pwd     VARCHAR(50)  NOT NULL,
  id_card CHAR(18)     NOT NULL,
  phone   CHAR(11)     NOT NULL,
  gender  CHAR(1)      NOT NULL,
  status  VARCHAR(10)  NOT NULL DEFAULT '正常',
  PRIMARY KEY (id),
  UNIQUE KEY uk_id_card (id_card)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 排班表
CREATE TABLE IF NOT EXISTS schedule (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  doctor_id  CHAR(8)     NOT NULL,
  dept_id    INT         NOT NULL,
  sched_date DATE        NOT NULL,
  period     VARCHAR(10) NOT NULL,
  capacity   INT         NOT NULL DEFAULT 20,
  remain     INT         NOT NULL DEFAULT 20,
  PRIMARY KEY (id),
  KEY idx_doctor_date (doctor_id, sched_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 预约表
CREATE TABLE IF NOT EXISTS appointment (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  patient_id  CHAR(10)     NOT NULL,
  schedule_id BIGINT       NOT NULL,
  status      VARCHAR(10)  NOT NULL DEFAULT '已预约',
  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_patient (patient_id),
  KEY idx_schedule (schedule_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 种子数据 ----------

INSERT INTO department (id, name, description) VALUES
  (1, '心血管内科', '冠心病、高血压、心律失常等'),
  (2, '神经内科',   '头痛、眩晕、脑血管疾病等'),
  (3, '消化内科',   '胃炎、肠炎、肝胆疾病等'),
  (4, '呼吸内科',   '哮喘、肺炎、慢阻肺等'),
  (5, '骨科',       '骨折、关节、脊柱疾病等'),
  (6, '儿科',       '儿童常见病与保健');

INSERT INTO doctor (id, dept_id, name, title, specialty) VALUES
  ('10000001', 1, '王明', '主任医师',   '冠心病介入治疗、高血压管理'),
  ('10000002', 2, '李静', '副主任医师', '脑血管疾病、癫痫'),
  ('10000003', 3, '张伟', '主治医师',   '消化性溃疡、慢性胃炎'),
  ('10000004', 4, '陈芳', '副主任医师', '支气管哮喘、慢阻肺'),
  ('10000005', 5, '刘强', '主任医师',   '关节置换、脊柱微创'),
  ('10000006', 6, '赵敏', '主治医师',   '小儿呼吸道感染、儿童保健');

INSERT INTO patient (id, name, pwd, id_card, phone, gender) VALUES
  ('2023000001', '张三', '1234', '110101200301150015', '13800138001', 'M'),
  ('2023000002', '李四', '1234', '31010120020820002X', '13900139002', 'F');

-- 84 条排班：6 医生 × 14 天（当天起）
INSERT INTO schedule (doctor_id, dept_id, sched_date, period, capacity, remain)
SELECT d.id, d.dept_id,
       DATE_ADD(CURDATE(), INTERVAL (n.day) DAY),
       IF(n.day % 2 = 0, '上午', '下午'),
       20, 20
FROM doctor d
JOIN (SELECT 0 AS day UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4
      UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9
      UNION SELECT 10 UNION SELECT 11 UNION SELECT 12 UNION SELECT 13) n
ORDER BY d.id, n.day;

-- 2 条演示预约
INSERT INTO appointment (patient_id, schedule_id, status) VALUES
  ('2023000001', 1, '已预约'),
  ('2023000002', 2, '已预约');