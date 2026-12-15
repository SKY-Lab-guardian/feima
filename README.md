# 飞马星球医院预约挂号微系统

四人 Java 课程项目。Swing 客户端通过 TCP 连接多线程服务端，只有服务端访问 MySQL。开始开发前请读 [协作规范与四人联调清单](docs/team.md)，尤其是命令名、返回列顺序和号源规则。

当前可以演示患者注册、登录、个人信息修改、查询科室和医生、查看排班及本人预约、注销。预约写入、医院管理、XLS 导入导出和 PDF 统计尚待接入。

## 先跑内存版

建议安装 JDK 17，确认 `java -version` 和 `javac -version` 可用。脚本用 `--release 8` 编译，不能直接用 JDK 8 的 javac。源码和网络数据使用 UTF-8。在仓库根目录执行下表命令，启动服务端后另开一个终端启动患者端。

| 步骤 | Windows（PowerShell 或 CMD） | macOS / Linux |
|---|---|---|
| 编译 | `.\compile.bat` | `./compile.sh` |
| 跑内存测试 | `.\run_test.bat` | `./run_test.sh` |
| 启动服务端 | `.\run_server.bat --mode=memory` | `./run_server.sh --mode=memory` |
| 启动患者端 | `.\run_client.bat 127.0.0.1 9527` | `./run_client.sh 127.0.0.1 9527` |

内存版无需安装 MySQL，重启服务端会重置数据。解压后脚本若没有执行权限，可使用 `sh compile.sh` 等命令。鲲鹏 Linux 服务器只运行服务端，图形客户端在有中文字体的桌面系统运行，连接时把本机地址换成服务器地址。

**两分钟自查**　用演示账号 `2023000001` / `1234` 登录，在「科室·医生·排班」搜索“高血压”，选择王明。首条排班总量 20、剩余 19。「我的预约」应显示 12 位预约号和对应的分钟时段。只在可重置的演示环境测试注销，注销后用 `2023000002` / `1234` 登录查看同一条排班，余量应为 20。退出登录不会取消预约。

## 接入 MySQL

1. 用 MySQL 8.4 和 [Connector/J 8.4.0](https://repo.maven.apache.org/maven2/com/mysql/mysql-connector-j/8.4.0/mysql-connector-j-8.4.0.jar)。把下载的文件原样放到 `lib/mysql-connector-j-8.4.0.jar`，服务端脚本会加载 `lib/*`。不要混放资料里的旧 `mysql.jar`。驱动 SHA-256 为 `d77962877d010777cff997015da90ee689f0f4bb76848340e1488f2b83332af5`。
2. 仅在**空白演示实例**执行 [初始化脚本](sql/hospital.sql)。从仓库根目录进入 `mysql --default-character-set=utf8mb4 -u root -p`，在 MySQL 提示符输入 `source sql/hospital.sql`。脚本建立 `feima_hospital` 和演示数据，只运行一次。已有旧库请看[升级说明](docs/team.md#数据库与升级)。
3. 在启动服务端的终端设置 `FEIMA_DB_USER`、`FEIMA_DB_PASS`，需要时设置 `FEIMA_DB_URL`。PowerShell 用 `$env:FEIMA_DB_USER = 'feima'`，macOS / Linux 用 `export FEIMA_DB_USER=feima`。密码用同样方式在本机设置，勿提交真实配置。数据库用户需要目标库的读写权限。
4. 运行 `./run_server.sh --mode=jdbc` 或 `.\run_server.bat --mode=jdbc`。客户端启动方式不变。服务端出现“等待客户端连接”后再登录。此模式下数据持久化，勿用正式库做注销测试。

默认配置见 [server.properties](server.properties)。优先级从高到低为命令行、环境变量、JVM 系统属性、配置文件、内置默认值。可组合 `--mode=jdbc --port=9527 --threads=8 --pool-size=4`。环境变量还包括 `FEIMA_MODE`、`FEIMA_PORT`、`FEIMA_THREADS`、`FEIMA_POOL_SIZE`。端口被占用时客户端和服务端要一起改。

提交课程压缩包时带上源码、脚本、SQL、运行所需的依赖及许可、示例数据。报告按模板编号单独导出 PDF。只使用虚构的课程演示数据，当前账号存储与传输方案不适合实际医疗业务。
