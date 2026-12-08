@echo off
rem 编译整个项目（JDK 8/11/17 均可，指定 --release 8）
setlocal enabledelayedexpansion
cd /d "%~dp0"
if not exist out mkdir out
if exist sources.txt del sources.txt
for /r src %%f in (*.java) do (
  set "p=%%f"
  echo "!p:\=/!">> sources.txt
)
javac --release 8 -encoding UTF-8 -d out @sources.txt
set RC=%ERRORLEVEL%
del sources.txt
if not %RC%==0 (
  echo [compile failed]
  exit /b %RC%
)
echo [compile success] output dir: out
exit /b 0