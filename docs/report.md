# 模块四  数据库连接池与统计报表

徐可欣负责本模块，分工权重 24%。对应评分项 P7（预约记录 XLS 导出与月度统计 PDF）、T1（JDBC 数据库与连接池维护）及 R15（非法输入反馈）。运行步骤见 [README](../README.md)。

## 实现与关键代码

报表在服务端统一生成，通过 `Protocol` 返回文件名与 Base64 内容，客户端仅负责使用 `SwingWorker` 异步发起请求并通过 `JFileChooser` 保存到本地。权限校验直接复用 `ClientHandler` 中的 `Session.isAdmin()`，非管理员调用返回 `403`。

| 实现位置 | 设计与作用 |
|---|---|
| [ReportDao](../src/fh/server/dao/ReportDao.java) | 定义只读报表查询契约（左闭右开日期区间 `[start, end)`），统一内存版与 JDBC 版统计口径 |
| [JdbcReportDao](../src/fh/server/dao/jdbc/JdbcReportDao.java) / [MemReportDao](../src/fh/server/dao/mem/MemReportDao.java) | 按 `schedule.sched_date` 归属日期与月份、按 `schedule.dept_id` 汇总科室预约量，排除 `已取消` 预约，保留 0 单科室/医生与已停用医生历史记录 |
| [ReportService](../src/fh/server/report/ReportService.java) | 校验日期与月份参数、XLS 单表 65535 行上限及 `Protocol.encodeResponse` 编码后的 12 MiB 单帧体积上限 |
| [ReportXls](../src/fh/server/report/ReportXls.java) | 复用 `jxl-2.6.10.jar` 导出全部状态预约明细（保留 12 位预约号与编号前导零，不导出身份证号与手机号） |
| [ReportPdf](../src/fh/server/report/ReportPdf.java) | 基于 `openpdf-1.3.45.jar` 生成月度报告，支持 `FEIMA_PDF_FONT` 覆盖及 Linux/鲲鹏、macOS、Windows 中文字体自动探测与子集嵌入 |
| [ReportPanel](../src/fh/client/ui/hospital/ReportPanel.java) | 医院管理端的选项卡「统计报表」，支持按日期区间导出 XLS、按月份生成 PDF 及展示本次会话导出记录 |
| [ConnectionPool](../src/fh/server/dao/jdbc/ConnectionPool.java) | `getConnection()` 增加 `isValid(2)` 检测与失效连接自动重连；重连异常时保留池槽位不缩容 |

## 跨平台与鲲鹏 Linux 中文字体方案

`ReportPdf` 在服务端按以下优先级定位并校验中文字体（自动为 `.ttc` 追加 `,0` 索引，验证汉字字形存在后开启 `setSubset(true)` 子集嵌入）：

1. JVM 属性 `-Dfeima.pdf.font` 或环境变量 `FEIMA_PDF_FONT`。
2. 服务端工作目录下的 `fonts/` 目录（可放置 `.ttf` / `.ttc` / `.otf`）。
3. 系统常见中文字体路径：
   - **Linux / 鲲鹏**：文泉驿微米黑（`wqy-microhei.ttc`）、文泉驿正黑（`wqy-zenhei.ttc`）、Noto Sans CJK（`NotoSansCJK-Regular.ttc`）、Droid Sans Fallback。
   - **macOS**：`Arial Unicode.ttf`、`Hiragino Sans GB.ttc`、`PingFang.ttc` 等。
   - **Windows**：微软雅黑（`msyh.ttc` / `msyh.ttf`）、黑体（`simhei.ttf`）、宋体（`simsun.ttc`）。

未找到可用中文字体时返回 `500` 及安装提示，避免输出乱码或空白方块 PDF。

## 测试记录

模块独立开发阶段的测试于 2026 年 12 月 18 日在 macOS（Temurin OpenJDK 21，`javac --release 8`）、`jxl-2.6.10.jar` 和 `openpdf-1.3.45.jar` 上执行；Windows、鲲鹏 Linux 与 MySQL 实库（`./run_test.sh --jdbc`）当时尚未验证。当前整合版的复测方式见 README。

| 用例 | 操作和实际结果 |
|---|---|
| 全量编译与回归 | 自动准备 JXL 与 OpenPDF 并校验 SHA-256，`javac --release 8` 零错误编译；原有 94 项与 [ReportTest](../src/fh/test/ReportTest.java) 新增 37 项合计 131 项全部通过 |
| 统计口径与边界 | 同一排班混合已预约/已完成/已取消时准确排除取消单；`2031-01-31` 与闰年 `2032-02-29` 计入当月，次月 1 日不串月；按 `schedule.dept_id` 汇总科室 |
| 停用医生与 0 单项 | 停用医生从患者端隐藏后，月度统计仍保留其历史工作量并标注“已停用”；无排班医生与 0 单科室均完整列出 |
| XLS / PDF 生成 | XLS 读回核对 10 列表头（无身份证号/手机号）、包含已取消记录且保留 12 位预约号与医生编号前导零；PDF 校验 `%PDF-` 头并通过 `PdfTextExtractor` 提取出中文科室名与停用医生记录 |
| 异常、体积与权限 | 非法日期/月份、跨度超 366 天、帧体积超限均返回 `400`；字体缺失优雅返回 `500`；未登录和患者身份调用报表接口均被 `ClientHandler` 拦截返回 `403` |
| 连接池自愈 | 关闭借出的连接归还后，重连失败不丢失池槽位，恢复后自动建立新连接 |
