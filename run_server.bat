@echo off
rem 启动服务端
rem   用法：run_server.bat [port] [jdbcUrl] [user] [password]
rem   内存模式：run_server.bat --mode=memory
setlocal enabledelayedexpansion
cd /d "%~dp0"
set CP=out
if exist lib (
  for %%j in (lib\*.jar) do set CP=!CP!;%%j
)
java -cp "!CP!" fh.server.ServerMain %*
pause