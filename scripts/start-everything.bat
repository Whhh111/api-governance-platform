@echo off
setlocal enabledelayedexpansion

set JAVA_HOME=D:\dev\jdk-17.0.21.1
set PATH=%JAVA_HOME%\bin;%PATH%
set BASE=C:\Users\gengc\WorkBuddy\2026-12-02-20-56-38\api-governance-platform
set LOGDIR=%BASE%\logs
if not exist "%LOGDIR%" mkdir "%LOGDIR%"

echo 启动后端服务（8080/8081/8082/8083/8084/8085）...
start "admin-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\control-plane\admin-api\target\admin-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\admin-api.log" 2^>^&1^"
start "test-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\business-services\test-api\target\test-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\test-api.log" 2^>^&1^"
start "logistics-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\business-services\logistics-api\target\logistics-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\logistics-api.log" 2^>^&1^"
start "merchant-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\business-services\merchant-api\target\merchant-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\merchant-api.log" 2^>^&1^"
start "reconcile-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\business-services\reconcile-api\target\reconcile-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\reconcile-api.log" 2^>^&1^"
start "commerce-api" /min cmd /c ^""%JAVA_HOME%\bin\java.exe" -jar "%BASE%\business-services\commerce-api\target\commerce-api-0.1.0-SNAPSHOT.jar" ^>^> "%LOGDIR%\commerce-api.log" 2^>^&1^"

echo 启动前端（5173/5174/5175）...
start "admin-web" /min cmd /c "cd /d "%BASE%\control-plane\admin-web" && npm run dev"
start "ec-web" /min cmd /c "cd /d "%BASE%\business-services\ec-web" && npm run dev"
start "merchant-web" /min cmd /c "cd /d "%BASE%\business-services\merchant-web" && npm run dev"

echo 全部服务已启动：
echo   治理门户 http://localhost:5173  买家商城 http://localhost:5174  商家中心 http://localhost:5175
echo   admin 8080 / test 8081 / logistics 8082 / merchant 8083 / reconcile 8084
echo   Dubbo 20881/20882 / Nacos http://localhost:8848/nacos
endlocal
