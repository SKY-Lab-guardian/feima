# 飞马星球医院预约挂号微系统

Java 课程大作业二，采用模式二。患者端和医院端为独立 Swing 程序，通过 TCP 连接多线程服务端。仅服务端使用 JDBC 访问 MySQL。支持患者注册与注销、科室及医生查询、预约及退号、个人资料维护、医生及排班管理、XLS 导入导出、就诊登记与每月 PDF 统计。

## 一键本地演示

安装带图形组件的 JDK 17 或 21。解压完整项目，在含有 `demo.sh` 的目录运行 `sh demo.sh`（macOS / Linux）或双击 `demo.bat`（Windows）。脚本会编译到 `out/`，在本机随机空闲端口启动内存服务，并打开两个客户端。保留预填的地址和端口。关闭两端后服务自动退出，内存数据随之重置。演示只用虚构数据。

| 登录窗口 | 账号 | 初始密码 |
|---|---|---|
| 患者端 | `2023000001` 或 `2023000002` | `1234` |
| 医院管理端 | `admin` | 内存版默认 `demo1234`，环境变量 `FEIMA_ADMIN_PASS` 优先 |

1. 患者端选择「心血管内科」或搜索「高血压」，选择王明的**第三条**排班，点击「预约挂号」。确认后得到 12 位预约号，余号由 20 变为 19。
2. 在医院端「就诊登记」输入刚才的就诊日期，点击「查询预约」。找到相同预约号，时段未开始时不能确认就诊。
3. 患者端「我的预约」中选中对应号码，点击「取消预约」。回到排班页，余号应恢复为 20。医院端再次查询，记录显示「已取消」。
4. 测试新账号时可用虚构样例 `2023000003`、王五、`abcd`、`110101200403150016`、`13700137003`、M。身份证号须为 18 位数字，程序校验生日、周岁及校验位。姓名不得含数字，密码须为 4 至 128 个非空白字符。注册成功后登录页只回填 ID，请重新输入密码。患者 ID 和证件号均须唯一，注销后也不释放。个人中心可修改姓名、电话、性别和密码。患者 ID 和身份证号只读。

**时间与状态**　北京时间，就诊时段开始前可挂号和退号，到达开始时刻即截止。时段开始后，医院在「就诊登记」核对患者，再手动确认「已完成」。同一患者不能在同一时段挂不同医生。退号只归还一次，完成就诊不归还。退出登录保留账号和记录。注销账号需要密码和二次确认，取消未开始的预约，保留历史。

## 分别启动服务端和客户端

建议安装 JDK 17，确认 `java -version` 和 `javac -version` 可用。脚本用 `--release 8` 编译，不能直接用 JDK 8 的 javac。源码和网络数据使用 UTF-8。在仓库根目录执行下表命令，启动服务端后，分别在新终端启动患者端和医院端。完整压缩包已附三个 JAR。仅从 Git 仓库获取代码时，若缺依赖，编译脚本会从相邻的课程资料目录复制 JXL 与 OpenPDF，找不到时从 Maven Central 下载并验证 SHA-256。离线环境可预先将 `jxl-2.6.10.jar` 和 `openpdf-1.3.45.jar` 放进 `lib/`。

| 步骤 | Windows（PowerShell 或 CMD） | macOS / Linux |
|---|---|---|
| 编译 | `.\compile.bat` | `./compile.sh` |
| 跑内存测试 | `.\run_test.bat` | `./run_test.sh` |
| 启动服务端 | `.\run_server.bat --mode=memory` | `./run_server.sh --mode=memory` |
| 启动患者端 | `.\run_client.bat 127.0.0.1 9527` | `./run_client.sh 127.0.0.1 9527` |
| 启动医院端 | `.\run_hospital.bat 127.0.0.1 9527` | `./run_hospital.sh 127.0.0.1 9527` |

内存版无需安装 MySQL，重启服务端会重置数据。解压后脚本若没有执行权限，可使用 `sh compile.sh` 等命令。鲲鹏 Linux 服务器只运行服务端，图形客户端在有中文字体的桌面系统运行，远程连接方式见下文。

## 医院管理演示

内存版默认用 `admin` / `demo1234` 登录医院端。若设置了 `FEIMA_ADMIN_PASS`，则使用服务端指定的密码。患者和管理员分别使用独立连接。

1. 在「排班管理」选王明，首条排班已有 1 人占号。将总号源从 20 改为 15 后，剩余应为 14。尝试改期或删除会收到拒绝提示。
2. 在「批量导入」选择 [错误示例](examples/错误示例.xls)。核对 5 条错误及行号，确认按钮应处于禁用状态。
3. 选择 [正常导入](examples/正常导入.xls)，核对预览后确认导入。患者端重新查询 `00100007`，应能看到陈伟的两个半小时时段。重复导入会被拒绝。
4. 用 [空白模板](examples/医院导入模板.xls) 练习。医生 ID 按文本填写，日期用 `yyyy-MM-dd`，时间用 `HH:mm`。如在 2030 年 6 月后演示，请将样例日期改为未来日期并相应更新测试夹具。
5. 在「统计报表」选项卡选择起止日期点击「导出 XLS」，或选择月份点击「生成 PDF」并保存到本地。鲲鹏 Linux 服务端需安装中文字体（例如 `sudo yum install -y wqy-microhei-fonts` 或 `google-noto-sans-cjk-ttc-fonts`），也可通过环境变量 `FEIMA_PDF_FONT` 或 `-Dfeima.pdf.font` 指定 `.ttf` / `.ttc` 字体路径。

手工维护与 XLS 导入都只接受北京时间尚未开始的排班，最晚至 2099 年 12 月 31 日。查询关键词按字面匹配，区分英文大小写，`%`、`_` 不代表通配符。

更多细节见 [模块三报告与截图](docs/hospital.md)、[模块四报告](docs/report.md) 和 [四人联调清单](docs/team.md)。

## 接入 MySQL

**已经使用 PR #1 分钟排班表的同学**　先备份，进入 MySQL 后执行 `USE feima_hospital;`，再执行一次 `source sql/upgrade_hospital.sql`。这一步为医生表补充两个字段。跳过下文第 2 步。全新数据库直接执行初始化脚本，无需再执行升级脚本。

**启动医院端前**　在运行服务端的终端设置环境变量 `FEIMA_ADMIN_PASS`，重启服务端使它生效。JDBC 模式未设置时只开放患者端。管理员账号固定为 `admin`，与医生资料中的密码分开。

1. 用 MySQL 8.4 和 [Connector/J 8.4.0](https://repo.maven.apache.org/maven2/com/mysql/mysql-connector-j/8.4.0/mysql-connector-j-8.4.0.jar)。完整包已附驱动。单独下载时把文件原样放到 `lib/mysql-connector-j-8.4.0.jar`，服务端脚本会加载 `lib/*`。不要混放资料里的旧 `mysql.jar`。驱动 SHA-256 为 `d77962877d010777cff997015da90ee689f0f4bb76848340e1488f2b83332af5`。
2. 仅在**空白演示实例**执行 [初始化脚本](sql/hospital.sql)。从仓库根目录进入 `mysql --default-character-set=utf8mb4 -u root -p`，在 MySQL 提示符输入 `source sql/hospital.sql`。脚本建立 `feima_hospital` 和演示数据，只运行一次。6 名初始医生与内存版均使用独立随机密码的加盐摘要；医生资料不用于医院端登录，管理员可在编辑医生时重设密码。已有旧库请看[升级说明](docs/team.md#数据库与升级)。
3. 在启动服务端的终端设置 `FEIMA_DB_USER`、`FEIMA_DB_PASS`，需要时设置 `FEIMA_DB_URL`。PowerShell 用 `$env:FEIMA_DB_USER = 'feima'`，macOS / Linux 用 `export FEIMA_DB_USER=feima`。密码用同样方式在本机设置，勿提交真实配置。数据库用户需要目标库的读写权限。
4. 运行 `./run_server.sh --mode=jdbc` 或 `.\run_server.bat --mode=jdbc`。客户端启动方式不变。服务端出现“等待客户端连接”后再登录。此模式下数据持久化，勿用正式库做注销测试。

默认配置见 [server.properties](server.properties)。优先级从高到低为命令行、环境变量、JVM 系统属性、配置文件、内置默认值。可组合 `--mode=jdbc --port=9527 --threads=8 --pool-size=4`。环境变量还包括 `FEIMA_BIND`、 `FEIMA_MODE`、`FEIMA_PORT`、`FEIMA_THREADS`、`FEIMA_POOL_SIZE`、`FEIMA_PDF_FONT`。端口被占用时客户端和服务端要一起改。固定线程池的线程数也是同时在线的连接上限。满员时新连接直接被拒绝（503），请稍后重连。默认 `--threads=0` 使用缓存线程池。

## 鲲鹏服务器部署与连通性

1. 把项目目录上传到鲲鹏 Linux 主机。执行 `uname -m`、`java -version`、`javac -version` 确认架构与 JDK。服务器用 ARM64 版 JDK，三个 JAR 可直接复用。检查中文字体。按上节准备 MySQL、运行账号与环境变量，执行 `sh compile.sh` 后运行 `sh run_server.sh --mode=jdbc`。服务端默认只监听本机 9527。
2. 在服务器的另一个终端进入项目目录，执行 `java -cp out fh.test.ServerProbe 127.0.0.1 9527`。命令只发送 PING、科室和医生列表查询。新库应返回 PONG、6 个科室和 6 位医生。
3. 程序使用普通 TCP。跨公网演示建议通过 SSH 转发，在自己电脑的终端执行 `ssh -N -L 19527:127.0.0.1:9527 用户名@鲲鹏主机地址`，替换为自己的登录信息。保持该终端打开，无需对公网开放 3306 或 9527。也可在 PuTTY 的 SSH → Tunnels 添加本地端口 19527，目标填 `127.0.0.1:9527`，选 Local 后添加并登录。
4. 本机单独编译后执行 `java -cp out fh.test.ServerProbe 127.0.0.1 19527`，然后分别运行 `sh run_client.sh 127.0.0.1 19527` 和 `sh run_hospital.sh 127.0.0.1 19527`。Windows 对应用上表两个 .bat 并将端口改为 19527。远程验收用分开启动方式，一键演示始终使用本地内存。
5. 在测试账号挂号后，重启 JDBC 服务并重新登录，核对预约号和余量仍在。验证退号、XLS 和 PDF。在可信内网直接连接时，可用 `--bind=服务器内网IP` 指定监听地址，客户端同时改为该地址和服务端口。

## 跨平台打包

使用 UTF-8 文件名打包，保留 `examples` 的中文文件名。在仓库根目录运行 `java --source 11 -Dfile.encoding=UTF-8 tools/SourceZip.java`，会在项目上一级目录生成 `feima-source.zip`（同名文件存在时不会覆盖），只包含源码、脚本、文档、样例和三个依赖，不带本地编译产物或 Git 历史。

## 自动测试与代码合入

- 先编译，`sh run_test.sh` 验证内存版，`sh run_test.sh --jdbc` 追加 MySQL 测试。Windows 用 `run_test.bat`。测试程序自行建立回环 TCP 连接，无须先启动服务端。PDF 测试需要中文字体。
- JDBC 测试请在独立测试实例使用有创建和删除临时库权限的测试账号。程序以 `FEIMA_DB_URL` 的主机和端口连接，仅在本次新建的随机 `feima_test_*` 库建表和写数据，退出时清理该库。建库失败会停止。日常服务账号只需业务库读写权限。
- 完整包直接解压运行。若使用相对于 `44850ec` 的独立补丁，请在干净的原仓库中新建分支，将补丁放在仓库的上一级目录，依次执行 `git apply --check ../feima-44850ec.patch` 和 `git apply ../feima-44850ec.patch`。第一条只检查，第二条修改工作区。将完整包的 `lib/` 复制到仓库对应目录即可离线编译。补丁不含 JAR，也不会提交或推送代码。
