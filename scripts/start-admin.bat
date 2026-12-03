@echo off
set JAVA_HOME=D:\dev\jdk-17.0.21.1
set PATH=%JAVA_HOME%\bin;%PATH%
set BASE=%~dp0..
if not exist "%BASE%\logs" mkdir "%BASE%\logs"
echo [%date% %time%] admin-api starting >> "%BASE%\logs\startup.log"
"%JAVA_HOME%\bin\java.exe" -jar "%BASE%\backend\admin-api\target\admin-api-0.1.0-SNAPSHOT.jar" >> "%BASE%\logs\admin-api.log" 2>&1
