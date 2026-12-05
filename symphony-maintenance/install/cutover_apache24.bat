@echo off
set LOG=C:\SirsiDynix\installers\cutover_apache24.log
set CONF=C:\SirsiDynix\Apache24\conf\httpd.conf
echo ==== %DATE% %TIME% cutover start > %LOG%
copy /y "%CONF%" "%CONF%.8081.bak" >> %LOG%
powershell -NoProfile -Command "(Get-Content '%CONF%') -replace '^Define HTTPPORT 8081$','Define HTTPPORT 80' | Set-Content -Encoding ASCII '%CONF%'" >> %LOG% 2>&1
findstr /b "Define HTTPPORT" "%CONF%" >> %LOG%
C:\SirsiDynix\Apache24\bin\httpd.exe -t >> %LOG% 2>&1
if errorlevel 1 goto :rollback
net stop Apache2.4 >> %LOG% 2>&1
net stop Apache2.2 >> %LOG% 2>&1
sc config Apache2.2 start= demand >> %LOG% 2>&1
net start Apache2.4 >> %LOG% 2>&1
if errorlevel 1 goto :rollback
sc config Apache2.4 start= auto >> %LOG% 2>&1
echo CUTOVER OK >> %LOG%
goto :end
:rollback
echo !!! FAILED - rolling back to Apache2.2 >> %LOG%
net stop Apache2.4 >> %LOG% 2>&1
copy /y "%CONF%.8081.bak" "%CONF%" >> %LOG%
sc config Apache2.4 start= demand >> %LOG% 2>&1
sc config Apache2.2 start= auto >> %LOG% 2>&1
net start Apache2.2 >> %LOG% 2>&1
:end
sc query Apache2.2 | findstr STATE >> %LOG%
sc query Apache2.4 | findstr STATE >> %LOG%
echo ==== %DATE% %TIME% done >> %LOG%
