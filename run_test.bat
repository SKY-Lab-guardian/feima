@echo off
rem 运行单元测试（无需数据库，使用内存 DAO）
setlocal
cd /d "%~dp0"
java -cp out fh.test.TestRunner