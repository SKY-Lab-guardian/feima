@echo off
setlocal
cd /d "%~dp0"
if not exist out mkdir out
rem Write relative paths with forward slashes for the javac argument file.
call :sources src > out\sources.txt
javac --release 8 -encoding UTF-8 -cp "lib/*" -d out @out/sources.txt
exit /b %errorlevel%

:sources
for %%F in ("%~1\*.java") do echo "%~2%~nx1/%%~nxF"
for /d %%D in ("%~1\*") do call :sources "%%D" "%~2%~nx1/"
exit /b 0
