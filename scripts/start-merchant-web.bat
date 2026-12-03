@echo off
set BASE=%~dp0..
cd /d "%BASE%\frontend\merchant-web"
if not exist "%BASE%\logs" mkdir "%BASE%\logs"
echo [%date% %time%] merchant-web starting >> "%BASE%\logs\startup.log"
call npm run dev >> "%BASE%\logs\merchant-web.log" 2>&1
