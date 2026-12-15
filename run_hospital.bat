@echo off
setlocal
cd /d "%~dp0"
java -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai -cp "out;lib/*" fh.client.HospitalClientMain %*
exit /b %errorlevel%
