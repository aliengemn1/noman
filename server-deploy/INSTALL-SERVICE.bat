@echo off
REM ============================================================
REM  Install the MARC21 export backend as a Windows service.
REM  Run this from an ADMINISTRATOR command prompt, from inside
REM  the folder where this file lives.
REM ============================================================
cd /d "%~dp0"

echo Installing MARC21 Export service...
marc-export-service.exe install
if errorlevel 1 goto :err

echo Starting service...
marc-export-service.exe start
if errorlevel 1 goto :err

echo.
echo Done. Service "marc-export" is installed and running on port 8080.
echo Test:  curl http://127.0.0.1:8080/api/dashboard/summary
goto :eof

:err
echo.
echo ERROR. Make sure you ran this as Administrator.
pause
