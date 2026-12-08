@echo off
rem 启动患者端图形客户端
rem   用法：run_client.bat [host] [port]
setlocal
cd /d "%~dp0"
java -cp out fh.client.ClientMain %*