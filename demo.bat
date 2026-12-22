@echo off
setlocal
cd /d "%~dp0"
call compile.bat
if errorlevel 1 goto error
java -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai -cp "out;lib/*" fh.server.LocalDemo
if not errorlevel 1 exit /b 0
:error
pause
exit /b 1
