# 开发约定与联调清单

[运行方法](../README.md) · [数据库脚本](../sql/hospital.sql) · [协议实现](../src/fh/common/Protocol.java) · [服务端分发](../src/fh/server/ClientHandler.java)

## 2026-12-18 联调进度

**模块三 P5、P6 与模块四 P7、T1 已实现。** 医院端入口为 `fh.client.HospitalClientMain`，包括医生管理、排班管理、XLS 批量导入以及统计报表（预约 XLS 导出与月度 PDF 统计报告）。内存模式与 MySQL 双套 DAO 均已接入，`ConnectionPool` 已补充失效连接自动重连。查看 [运行命令](../README.md)、[模块三报告](hospital.md)、[模块四报告](report.md)、[导入样例](../examples/)。

| 负责人 | 拉取后需要做的事 |
|---|---|
| 组长 | 复用 `Session.isAdmin()` 和 `ADMIN_LOGIN`。在 `ClientHandler` 现有患者分发区接入 `BOOK`、`CANCEL_APPOINTMENT`，不要复用注销账号的 `CANCEL`。预约时锁定目标排班并重新核对医生仍在职、时间和余量，避免使用患者界面旧值。部署 JDBC 时设置 `FEIMA_ADMIN_PASS` |
| 王炳凡 | `DOCTOR_LIST` 现在也按医生 ID 搜索，返回列顺序不变。导入后点击「查询医生」并重新选中医生刷新排班。挂号按钮需保存 `SCHEDULE_LIST` 第 0 列的排班 ID |
| 李思睿 | 医生、排班和导入已完成，见 `fh.server.hospital`、`fh.client.ui.hospital`、`HospitalTest`。等预约业务合并后补测管理员缩容与患者抢号同时发生的场景 |
| 徐可欣 | 已完成预约 XLS 导出、月度 PDF 报告、双套 `ReportDao`、`ReportPanel` 及 `ConnectionPool` 自愈校验，见 `fh.server.report`、`ReportTest`、[report.md](report.md)。无表结构变更，无需执行额外 SQL 迁移；鲲鹏 Linux 部署请确保已安装文泉驿或 Noto CJK 中文字体 |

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
| `DOCTOR_LIST` | `deptId` 省略或 0 表示全部，`keyword` 匹配编号、姓名或专长 | `id,name,title,specialty,deptId,deptName` |
| `SCHEDULE_LIST` | `doctorId` | `id,doctorId,deptId,schedDate,period,capacity,remain`，从今天起，含满号排班 |
| `MY_APPOINTMENTS` | 无 | `id,doctorId,doctorName,deptName,schedDate,period,status,createTime`，首列为 12 位预约号 |

错误码沿用 `BusinessException`。400 输入格式、401 认证失败、403 禁止操作、404 记录不存在、409 冲突、440 未登录或会话失效、500 服务端错误。服务端负责最终校验，界面提示可修正原因。不要把数据库异常、密码和完整证件号输出到日志。

### 医院管理端已实现的接口

除登录和公共查询外，以下命令都要求当前连接为管理员。`LOGOUT` 或断开连接会清除身份。登录患者和管理员互斥，`Session.isValid()` 专指已登录患者。

| 命令 | 请求与结果 |
|---|---|
| `ADMIN_LOGIN` | `id=admin,pwd`。内存演示默认密码 `demo1234`，`FEIMA_ADMIN_PASS` 可覆盖。JDBC 必须由服务端设置该变量才能启用 |
| `DOCTOR_ADD` / `DOCTOR_UPDATE` | `id,name,deptId,title,specialty,pwd`。编号不变，更新时空密码保持原值。有排班时禁止换科。医生密码只存加盐摘要，旧记录允许为空，公共查询不返回该字段 |
| `DOCTOR_DELETE` | `id`。有待就诊预约时拒绝。存在历史预约或往日排班则停用，保留关联。只有未关联的未来或当天排班时需先清理排班，无关联才物理删除 |
| `SCHEDULE_ADD` / `SCHEDULE_UPDATE` | `doctorId,schedDate,startTime,endTime,capacity`，更新另传 `id`。科室取自医生，返回 `id,remain`。更新不得换医生，已有任何预约记录不得改期，允许在已占用量以上调容量 |
| `SCHEDULE_DELETE` | 只传排班 `id`。已有预约记录或已过日期时拒绝 |
| `HOSPITAL_PREVIEW` / `HOSPITAL_IMPORT` | `content` 传 XLS 文件的 Base64，文件上限 2 MiB，两表合计最多 500 条。预览不写库，确认重新校验相同文件。成功消息含医生数与排班数，每行返回工作表、行号、医生 ID、姓名、科室或日期、职称或时段、专长或号源。行错误返回 400 和多条 `工作表,行号,错误字段及原因` |
| `APPOINTMENT_EXPORT` | `from,to`（`yyyy-MM-dd`，`from ≤ to`，跨度不超过 366 天，单表最多 65535 条）。按 `schedule.sched_date` 导出全部状态预约明细（不含身份证号与手机号），返回 1 条记录 `fileName,base64`，编码后单帧不超过 12 MiB |
| `MONTHLY_REPORT` | `month`（`yyyy-MM`）。按 `schedule.sched_date` 归属月份、按 `schedule.dept_id` 汇总各科室有效预约量及医生工作量（排除 `已取消`，保留已停用医生及 0 单科室/医生），返回 1 条记录 `fileName,base64`，编码后单帧不超过 12 MiB |

医生 ID 为 8 位文本，姓名最多 20 字，科室最多 30 字，职称最多 20 字，专长最多 200 字，密码至少 4 位。`doctor.active=0` 仅从医生列表及可用排班中过滤，保留历史关联。

使用 JXL 读取 `.xls`。工作表 **医生信息** 的表头依次为 `医生ID、姓名、密码、科室、职称、专长`，**医生排班** 为 `医生ID、排班日期、开始时间、结束时间、总号源`。可单独导入任一表，排班允许引用本批新医生或已有医生。科室必须存在，预览隐藏密码。先校验重复编号、日期、引用及冲突，确认时在同一事务重新检查，任意一项失败整批回滚。

### 仍待接入的接口

| 命令 | 输入与责任 |
|---|---|
| `BOOK` / `CANCEL_APPOINTMENT` | `scheduleId` / `appointmentId`。从会话取患者身份，成功后返回预约号、状态和剩余量。取消截止时间由组长明确并补边界测试 |

## 数据库与升级

- 模块四统计与导出直接基于现有 5 张表查询，**无表结构变更，无需新增 SQL 升级脚本**。

- 患者 ID 为 10 位文本，医生 ID 为 8 位文本，保留前导零。预约内部主键 `appointment.id` 自增，协议和界面用左补零的 12 位十进制串。通过 `appointment.schedule_id` 关联医生、科室和日期。历史数据不能级联删除。
- 医院业务日期按上海时间，部署时 JVM 和 MySQL 会话使用同一时区。数据库使用 `sched_date DATE`、`start_time TIME`、`end_time TIME`，通过协议返回 `yyyy-MM-dd` 和 `HH:mm-HH:mm`。排班采用半小时整点或半点起的固定时段，左闭右开，不跨日。新建时按医生、日期、开始时间判重。预约时检查患者同日同时段的所有医生。
- `0 ≤ remain ≤ capacity`。已预约和已完成占用名额，已取消不占。新排班余量等于总量。调容量时保留已占用数，例如总量 20、剩余 12，调到 15 后剩余 7，调到 7 应拒绝。有有效预约时禁止删除、改时间或换医生。有关联历史时保留原记录，停用医生要同步过滤患者端查询。
- 预约、取消、注销需在同一事务先锁患者行，再按排班 ID 升序处理其号源。预约扣减须检查 `remain > 0` 和受影响行数。仅从“已预约”变为“已取消”时回补一次。排班调整同样锁定目标排班，检查和写入共用连接。内存模式以同一个 `MemStore` 为同步对象。
- **旧库升级**　旧版 `period` 只有上午、下午，无法反推出实际分钟。请先备份并保留旧库，在独立空库验证新版。仅有演示数据时可直接使用全新的演示实例。有业务记录时由模块四核对每个原排班对应的开始、结束时间，保留主键和预约引用，按未取消记录核算余量，排查超额和重复时段，再添加约束并切换配置。`hospital.sql` 不会迁移旧表，禁止在已有库上重复初始化。

## 提交前检查

1. 从最新 `main` 建短分支。GUI 用 Swing 布局和逻辑字体，长任务放后台，界面更新回到事件线程。同一 Socket 的请求串行执行。业务放服务层或实体，DAO 只处理持久化及必要事务。复用现有接口，避免重复校验和只有转发的封装。
2. 在仓库根目录按 README 编译、跑测试。新增行为至少覆盖成功、非法输入和相关数据的一致性。完整验收要用 MySQL，两客户端分别测试预约和管理，核对数据库与界面。Windows、macOS、Linux 各记录实际系统、JDK、命令和结果，未运行的环境注明待测。
3. 提交时说明改了哪些接口、是否要升级数据库和实测结果。各自整理关键代码、测试表、截图及分工，报告保持 P1–P7、T1–T4、Q 和 R1–R15 的编号。组长合并前检查源码、依赖、SQL、样例及独立 PDF。
