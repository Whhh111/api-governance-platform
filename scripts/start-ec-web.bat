@echo off
set BASE=C:\Users\gengc\WorkBuddy\2026-12-02-20-56-38\api-governance-platform
cd /d "%BASE%\business-services\ec-web"
if not exist "%BASE%\logs" mkdir "%BASE%\logs"
echo [%date% %time%] ec-web starting >> "%BASE%\logs\startup.log"
call npm run dev >> "%BASE%\logs\ec-web.log" 2>&1
