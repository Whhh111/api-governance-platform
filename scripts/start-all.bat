@echo off
setlocal enabledelayedexpansion

set JAVA_HOME=D:\dev\jdk-17.0.21.1
set PATH=%JAVA_HOME%\bin;%PATH%
set BASE=C:\Users\gengc\WorkBuddy\2026-12-02-20-56-38\api-governance-platform
set LOGDIR=%BASE%\logs
if not exist "%LOGDIR%" mkdir "%LOGDIR%"

echo [%date% %time%] start-all begin >> "%LOGDIR%\startup.log"

rem Wait for MySQL port 3306 (max 60s)
set tries=0
:wait_mysql
powershell -NoProfile -Command "exit [int](-not (Test-NetConnection -ComputerName 127.0.0.1 -Port 3306 -InformationLevel Quiet))"
if !errorlevel! equ 0 goto mysql_ok
set /a tries=!tries!+1
if !tries! GEQ 30 (
  echo [%date% %time%] MySQL not ready after 60s, start anyway >> "%LOGDIR%\startup.log"
  goto mysql_ok
)
timeout /t 2 /nobreak >nul
goto wait_mysql
:mysql_ok

rem Start admin-api (8080)
echo [%date% %time%] starting admin-api >> "%LOGDIR%\startup.log"
start "admin-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\control-plane\admin-api\target\admin-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\admin-api.log" 2^>^&1^"

rem Start test-api (8081)
echo [%date% %time%] starting test-api >> "%LOGDIR%\startup.log"
start "test-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\business-services\test-api\target\test-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\test-api.log" 2^>^&1^"

rem Start logistics-api (8082)
echo [%date% %time%] starting logistics-api >> "%LOGDIR%\startup.log"
start "logistics-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\business-services\logistics-api\target\logistics-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\logistics-api.log" 2^>^&1^"

rem Start merchant-api (8083)
echo [%date% %time%] starting merchant-api >> "%LOGDIR%\startup.log"
start "merchant-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\business-services\merchant-api\target\merchant-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\merchant-api.log" 2^>^&1^"

rem Start reconcile-api (8084)
echo [%date% %time%] starting reconcile-api >> "%LOGDIR%\startup.log"
start "reconcile-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\business-services\reconcile-api\target\reconcile-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\reconcile-api.log" 2^>^&1^"

rem Start commerce-api (8085, 目标态电商中台)
echo [%date% %time%] starting commerce-api >> "%LOGDIR%\startup.log"
start "commerce-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\business-services\commerce-api\target\commerce-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\commerce-api.log" 2^>^&1^"

echo [%date% %time%] start-all end >> "%LOGDIR%\startup.log"
endlocal
exit /b 0
