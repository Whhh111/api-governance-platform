@echo off
rem 启动目标态电商中台服务 commerce-api (8085)
set BASE=%~dp0..
set JAVA_HOME=D:\dev\jdk-17.0.21.1
set PATH=%JAVA_HOME%\bin;%PATH%
if not exist "%BASE%\logs" mkdir "%BASE%\logs"
cd /d "%BASE%\backend\commerce-api"
echo Starting commerce-api on port 8085 ...
call mvn -q -s ..\settings.xml spring-boot:run > "%BASE%\logs\commerce-api.log" 2>&1
