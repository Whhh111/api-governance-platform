@echo off
setlocal
set JAVA_HOME=D:\dev\jdk-17.0.21.1
set BASE=%~dp0..
if not exist "%BASE%\logs" mkdir "%BASE%\logs"
"%JAVA_HOME%\bin\java.exe" -jar "%BASE%\backend\reconcile-api\target\reconcile-api-0.1.0-SNAPSHOT.jar" >> "%BASE%\logs\reconcile-api.log" 2>&1
endlocal
