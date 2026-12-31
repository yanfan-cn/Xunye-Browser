@echo off
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File "%~dp0tools\xunye-debug.ps1" -Check %*
set "rc=%errorlevel%"
if not "%rc%"=="0" pause
exit /b %rc%
