@echo off
set BASE=%~dp0..
cd /d "%BASE%\frontend\ec-web"
if not exist "%BASE%\logs" mkdir "%BASE%\logs"
echo [%date% %time%] ec-web starting >> "%BASE%\logs\startup.log"
call npm run dev >> "%BASE%\logs\ec-web.log" 2>&1
