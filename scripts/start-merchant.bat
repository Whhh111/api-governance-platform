@echo off
set JAVA_HOME=D:\dev\jdk-17.0.21.1
set PATH=%JAVA_HOME%\bin;%PATH%
set BASE=%~dp0..
if not exist "%BASE%\logs" mkdir "%BASE%\logs"
echo [%date% %time%] merchant-api starting >> "%BASE%\logs\startup.log"
"%JAVA_HOME%\bin\java.exe" -jar "%BASE%\backend\merchant-api\target\merchant-api-0.1.0-SNAPSHOT.jar" >> "%BASE%\logs\merchant-api.log" 2>&1
