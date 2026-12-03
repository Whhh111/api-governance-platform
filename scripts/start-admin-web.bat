@echo off
set BASE=C:\Users\gengc\WorkBuddy\2026-12-02-20-56-38\api-governance-platform
cd /d "%BASE%\control-plane\admin-web"
if not exist "%BASE%\logs" mkdir "%BASE%\logs"
echo [%date% %time%] admin-web starting >> "%BASE%\logs\startup.log"
call npm run dev >> "%BASE%\logs\admin-web.log" 2>&1
