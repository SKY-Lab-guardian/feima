# 开发约定与联调清单

[运行方法](../README.md) · [数据库脚本](../sql/hospital.sql) · [协议实现](../src/fh/common/Protocol.java) · [服务端分发](../src/fh/server/ClientHandler.java)

## 四位负责人先看这里

分工表示各自牵头的验收事项，可跨模块协作。公共接口调整时在同一个改动里同步本文、调用方、两套 DAO 及测试，提前告诉受影响的同学。

| 牵头人 | 需要接好的接口 | 交付与验收 |
|---|---|---|
| 组长（28%） | 复用 `ServerMain`、`ClientHandler` 和 `Session`，统一管理员身份与患者身份，接入预约和取消 | P3、T3、T4。两客户端抢最后一号只能成功一次，同一患者同一时段不能跨医生重复挂号。与模块三共用排班锁。负责鲲鹏部署、汇总和提交 |
| 王炳凡（24%） | `fh.client.ui`、`PatientService`、`QueryService`。预约成功或取消后刷新余量和我的预约 | P1、P2、P4。保留身份证和患者 ID 只读。确认注销与退出登录的区别。联调新增医生、排班和停用过滤，留图 5-1、5-2、5-4 |
| 李思睿（24%） | 独立医院端入口，共用 `ServerClient`。医生、排班、导入各自封装业务。与组长对接管理员权限，与模块四共用科室、排班及统计入口 | P5、P6、R14。验证已有预约时的改班限制、错误行反馈和回滚。准备图 3-5、5-5、5-6 及正常、错误 XLS 样例 |
| 徐可欣（24%） | 维护 `sql/`、JDBC 连接池和迁移脚本。医院端接入预约 XLS 导出、月度 PDF | P7、T1。与组长约定统计日期和状态，按排班所属科室统计，校对取消记录、月末边界和医生工作量，留图 5-7 |

## 已实现的接口

`fh.client.net.ServerClient` 每条连接按顺序一问一答。使用 `Protocol` 编解码 4 字节大端长度和 UTF-8 正文。请求参数用字符串传递，响应为 `Response`，先检查 `isOk()`。下表的返回列从左到右对应 `String[]`，已有列不得调序。密码只作为输入。

| 命令 | 请求参数 | 每条记录的返回列或效果 |
|---|---|---|
| `PING` | 无 | 消息 `PONG` |
| `REGISTER` | `id,name,pwd,idCard,phone,gender` | `id,name,idCard,phone,gender`，注册后需登录 |
| `LOGIN` | `id,pwd` | 同上，绑定当前连接 |
| `PROFILE` / `UPDATE_PROFILE` | 无 / `name,phone,gender,pwd`，空密码保持原值 | 同上，只操作本人 |
| `LOGOUT` | 无 | 退出登录，保留账号及预约 |
| `CANCEL` | `pwd,force=Y` | **注销患者账号**，取消其已预约记录并归还号源，保留历史 |
| `DEPT_LIST` | 无 | `id,name,description` |
| `DOCTOR_LIST` | `deptId` 省略或 0 表示全部，`keyword` 匹配姓名或专长 | `id,name,title,specialty,deptId,deptName` |
| `SCHEDULE_LIST` | `doctorId` | `id,doctorId,deptId,schedDate,period,capacity,remain`，从今天起，含满号排班 |
| `MY_APPOINTMENTS` | 无 | `id,doctorId,doctorName,deptName,schedDate,period,status,createTime`，首列为 12 位预约号 |

错误码沿用 `BusinessException`。400 输入格式、401 认证失败、403 禁止操作、404 记录不存在、409 冲突、440 未登录或会话失效、500 服务端错误。服务端负责最终校验，界面提示可修正原因。不要把数据库异常、密码和完整证件号输出到日志。

## 后续接口约定（尚未实现）

| 命令 | 输入与责任 |
|---|---|
| `BOOK` / `CANCEL_APPOINTMENT` | `scheduleId` / `appointmentId`。从会话取患者身份，成功后返回预约号、状态和剩余量。取消截止时间由组长在实现前明确并补边界测试 |
| `ADMIN_LOGIN` | `id,pwd`。管理员与医生分开，服务端逐项检查管理员权限，患者端不可写排班 |
| `DOCTOR_ADD` / `DOCTOR_UPDATE` / `DOCTOR_DELETE` | `id,name,deptId,title,specialty,pwd`，更新时空密码保持原值，删除仅传 `id`。查询复用患者端的科室及医生接口 |
| `SCHEDULE_ADD` / `SCHEDULE_UPDATE` / `SCHEDULE_DELETE` | `doctorId,schedDate,startTime,endTime,capacity`，更新另传 `id`，删除仅传 `id`。科室由医生确定，剩余量由服务端计算 |
| `HOSPITAL_IMPORT` | `content` 为 XLS 文件内容的 Base64，服务端解析、校验并一次提交。返回新增医生数、排班数，失败反馈工作表、行号、列名和原因 |
| `APPOINTMENT_EXPORT` / `MONTHLY_REPORT` | 起止日期 `from,to` / 月份 `month`（yyyy-MM）。服务端返回文件名和 Base64 内容，客户端选择本机保存位置 |

医院端规划为医生管理、排班管理、批量导入、统计与导出四页。医生 ID 为 8 位文本，姓名最多 20 字，科室最多 30 字，专长最多 200 字，密码至少 4 位。医生密码字段与停用状态由模块三、四在管理功能接入时一起迁移，不将密码加入公共 `Doctor` 查询结果。

使用 JXL 读取 `.xls`。工作表 **医生信息** 的表头依次为 `医生ID、姓名、密码、科室、职称、专长`，**医生排班** 为 `医生ID、排班日期、开始时间、结束时间、总号源`。可单独导入任一表，排班允许引用本批新医生或已有医生。科室必须存在，预览隐藏密码。先校验重复编号、日期、引用及冲突，确认时在同一事务重新检查，任意一项失败整批回滚。

## 数据库与升级

- 患者 ID 为 10 位文本，医生 ID 为 8 位文本，保留前导零。预约内部主键 `appointment.id` 自增，协议和界面用左补零的 12 位十进制串。通过 `appointment.schedule_id` 关联医生、科室和日期。历史数据不能级联删除。
- 医院业务日期按上海时间，部署时 JVM 和 MySQL 会话使用同一时区。数据库使用 `sched_date DATE`、`start_time TIME`、`end_time TIME`，通过协议返回 `yyyy-MM-dd` 和 `HH:mm-HH:mm`。排班采用半小时整点或半点起的固定时段，左闭右开，不跨日。新建时按医生、日期、开始时间判重。预约时检查患者同日同时段的所有医生。
- `0 ≤ remain ≤ capacity`。已预约和已完成占用名额，已取消不占。新排班余量等于总量。调容量时保留已占用数，例如总量 20、剩余 12，调到 15 后剩余 7，调到 7 应拒绝。有有效预约时禁止删除、改时间或换医生。有关联历史时保留原记录，停用医生要同步过滤患者端查询。
- 预约、取消、注销需在同一事务先锁患者行，再按排班 ID 升序处理其号源。预约扣减须检查 `remain > 0` 和受影响行数。仅从“已预约”变为“已取消”时回补一次。排班调整同样锁定目标排班，检查和写入共用连接。内存模式以同一个 `MemStore` 为同步对象。
- **旧库升级**　旧版 `period` 只有上午、下午，无法反推出实际分钟。请先备份并保留旧库，在独立空库验证新版。仅有演示数据时可直接使用全新的演示实例。有业务记录时由模块四核对每个原排班对应的开始、结束时间，保留主键和预约引用，按未取消记录核算余量，排查超额和重复时段，再添加约束并切换配置。`hospital.sql` 不会迁移旧表，禁止在已有库上重复初始化。

## 提交前检查

1. 从最新 `main` 建短分支。GUI 用 Swing 布局和逻辑字体，长任务放后台，界面更新回到事件线程。同一 Socket 的请求串行执行。业务放服务层或实体，DAO 只处理持久化及必要事务。复用现有接口，避免重复校验和只有转发的封装。
2. 在仓库根目录按 README 编译、跑测试。新增行为至少覆盖成功、非法输入和相关数据的一致性。完整验收要用 MySQL，两客户端分别测试预约和管理，核对数据库与界面。Windows、macOS、Linux 各记录实际系统、JDK、命令和结果，未运行的环境注明待测。
3. 提交时说明改了哪些接口、是否要升级数据库和实测结果。各自整理关键代码、测试表、截图及分工，报告保持 P1–P7、T1–T4、Q 和 R1–R15 的编号。组长合并前检查源码、依赖、SQL、样例及独立 PDF。
