@echo off
set BASE=%~dp0..
cd /d "%BASE%\frontend\admin-web"
if not exist "%BASE%\logs" mkdir "%BASE%\logs"
echo [%date% %time%] admin-web starting >> "%BASE%\logs\startup.log"
call npm run dev >> "%BASE%\logs\admin-web.log" 2>&1
