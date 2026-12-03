@echo off
setlocal
set JAVA_HOME=D:\dev\jdk-17.0.21.1
set BASE=C:\Users\gengc\WorkBuddy\2026-12-02-20-56-38\api-governance-platform
if not exist "%BASE%\logs" mkdir "%BASE%\logs"
"%JAVA_HOME%\bin\java.exe" -jar "%BASE%\business-services\reconcile-api\target\reconcile-api-0.1.0-SNAPSHOT.jar" >> "%BASE%\logs\reconcile-api.log" 2>&1
endlocal
