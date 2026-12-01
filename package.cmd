@echo off
rem Double-click to build the Windows app. Arguments are passed on to package.ps1.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0package.ps1" %*
set result=%errorlevel%
echo.
pause
exit /b %result%
