-- 飞马星球医院预约挂号微系统 · 患者与医院管理端
-- 仅用于空白演示库，不能用于升级旧库。
SET NAMES utf8mb4;
SET time_zone = '+08:00';
-- 执行方式：mysql -u root -p < hospital.sql

CREATE DATABASE IF NOT EXISTS feima_hospital
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;

USE feima_hospital;

-- 科室表
CREATE TABLE department (
  id          INT          NOT NULL AUTO_INCREMENT,
  name        VARCHAR(30)  NOT NULL,
  description VARCHAR(200) DEFAULT NULL,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 医生表
CREATE TABLE doctor (
  id        CHAR(8)      NOT NULL,
  dept_id   INT          NOT NULL,
  name      VARCHAR(20)  NOT NULL,
  title     VARCHAR(20)  DEFAULT NULL,
  specialty VARCHAR(200) DEFAULT NULL,
  pwd_hash  VARCHAR(160) DEFAULT NULL,
  active    BOOLEAN      NOT NULL DEFAULT TRUE,
  PRIMARY KEY (id),
  FOREIGN KEY (dept_id) REFERENCES department(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 患者表
CREATE TABLE patient (
  id      CHAR(10)     NOT NULL,
  name    VARCHAR(20)  NOT NULL,
  pwd     VARCHAR(50)  NOT NULL, -- 加盐 PBKDF2 摘要
  id_card CHAR(18)     NOT NULL,
  phone   CHAR(11)     NOT NULL,
  gender  CHAR(1)      NOT NULL,
  status  VARCHAR(10)  NOT NULL DEFAULT '正常',
  PRIMARY KEY (id),
  UNIQUE KEY uk_id_card (id_card)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 排班表
CREATE TABLE schedule (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  doctor_id  CHAR(8)     NOT NULL,
  dept_id    INT         NOT NULL,
  sched_date DATE        NOT NULL,
  start_time TIME        NOT NULL,
  end_time   TIME        NOT NULL,
  capacity   INT         NOT NULL DEFAULT 20,
  remain     INT         NOT NULL DEFAULT 20,
  PRIMARY KEY (id),
  UNIQUE KEY uk_doctor_slot (doctor_id, sched_date, start_time),
  FOREIGN KEY (doctor_id) REFERENCES doctor(id),
  FOREIGN KEY (dept_id) REFERENCES department(id),
  CHECK (capacity > 0 AND remain BETWEEN 0 AND capacity),
  CHECK (start_time >= '00:00:00' AND end_time < '24:00:00'
         AND MINUTE(start_time) IN (0, 30) AND SECOND(start_time) = 0
         AND TIME_TO_SEC(end_time) - TIME_TO_SEC(start_time) = 1800)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 预约表
CREATE TABLE appointment (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  patient_id  CHAR(10)     NOT NULL,
  schedule_id BIGINT       NOT NULL,
  status      VARCHAR(10)  NOT NULL DEFAULT '已预约',
  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  FOREIGN KEY (patient_id) REFERENCES patient(id),
  FOREIGN KEY (schedule_id) REFERENCES schedule(id),
  CHECK (status IN ('已预约', '已取消', '已完成'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 种子数据 ----------

INSERT INTO department (id, name, description) VALUES
  (1, '心血管内科', '冠心病、高血压、心律失常等'),
  (2, '神经内科',   '头痛、眩晕、脑血管疾病等'),
  (3, '消化内科',   '胃炎、肠炎、肝胆疾病等'),
  (4, '呼吸内科',   '哮喘、肺炎、慢阻肺等'),
  (5, '骨科',       '骨折、关节、脊柱疾病等'),
  (6, '儿科',       '儿童常见病与保健');

-- 初始医生使用独立随机密码的加盐摘要，不提供通用登录口令。
INSERT INTO doctor (id, dept_id, name, title, specialty, pwd_hash) VALUES
  ('10000001', 1, '王明', '主任医师',   '冠心病介入治疗、高血压管理',
   'pbkdf2-sha256$120000$FOcA1aY4uoWHZKNRPVTXNg==$FHra9gHAose7lozA4bjJXqQt9VUUVEIOcR+NhEbQUlM='),
  ('10000002', 2, '李静', '副主任医师', '脑血管疾病、癫痫',
   'pbkdf2-sha256$120000$UYJcdCHU1tpSivzmCZC1oQ==$IGIXj0KIvxJ5bq9yscvHnnzsanfBNtGT3EfKLGGohBU='),
  ('10000003', 3, '张伟', '主治医师',   '消化性溃疡、慢性胃炎',
   'pbkdf2-sha256$120000$ER1B6ZmwDeGuHxK8eksGRQ==$yhZbrn8aDEEQeOI1konAWm7FC/CD66ZsyCd5dQTTL7Q='),
  ('10000004', 4, '陈芳', '副主任医师', '支气管哮喘、慢阻肺',
   'pbkdf2-sha256$120000$zUgx3PkeRESV0gr2iAJHFg==$y7+ElVynuKCnCzghllDN1yDzdB9geFup8kYjIA9pVmE='),
  ('10000005', 5, '刘强', '主任医师',   '关节置换、脊柱微创',
   'pbkdf2-sha256$120000$52UDNANYN2Ks3yZEN6XLtw==$tp5wHKM8gakv2nTlaU2bmDuC1i5EIiW5y7gSahaHZBE='),
  ('10000006', 6, '赵敏', '主治医师',   '小儿呼吸道感染、儿童保健',
   'pbkdf2-sha256$120000$AkfJ8Rdkx0dDQsK6Ylw6lQ==$dWESGum9LnWL+sARKxlgOvro/PzROIrvOC+d4PXyxJQ=');

INSERT INTO patient (id, name, pwd, id_card, phone, gender) VALUES
  ('2023000001', '张三', '$fm1$6kcQaT5OQcGmtLUOSpSeDrhEDJjoTZeHmQx5dXoVsKg', '110101200301150015', '13800138001', 'M'),
  ('2023000002', '李四', '$fm1$UsY9LHP+Qto+VHjxuNBCrP9p5WHEFO0+G0N8JYNWEfE', '310101200208200038', '13900139002', 'F');

-- 84 条排班：6 医生 × 14 天（明天起）
INSERT INTO schedule (doctor_id, dept_id, sched_date, start_time, end_time, capacity, remain)
SELECT d.id, d.dept_id,
       DATE_ADD(CURDATE(), INTERVAL (n.day + 1) DAY),
       IF(n.day % 2 = 0, '08:00', '14:00'),
       IF(n.day % 2 = 0, '08:30', '14:30'),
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

-- 两条预约各占用一个号源，与内存演示数据一致。
UPDATE schedule SET remain = capacity - 1 WHERE id IN (1, 2);
