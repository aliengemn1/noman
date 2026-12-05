@echo off
set LOG=C:\SirsiDynix\installers\install_apache24.log
echo ==== %DATE% %TIME% start > %LOG%
echo -- vc_redist >> %LOG%
C:\SirsiDynix\installers\vc_redist.x64.exe /install /quiet /norestart >> %LOG% 2>&1
echo vc_redist exit %ERRORLEVEL% >> %LOG%
if exist C:\Windows\System32\vcruntime140.dll (echo vcruntime140 present >> %LOG%) else (echo vcruntime140 MISSING >> %LOG%)
echo -- copy htdocs/cgi-bin from 2.2 >> %LOG%
robocopy "C:\SirsiDynix\Apache2.2.15\Apache-2.2\htdocs" "C:\SirsiDynix\Apache24\htdocs" /E /R:1 /W:1 /NP /NFL /NDL >> %LOG% 2>&1
robocopy "C:\SirsiDynix\Apache2.2.15\Apache-2.2\cgi-bin" "C:\SirsiDynix\Apache24\cgi-bin" /E /R:1 /W:1 /NP /NFL /NDL >> %LOG% 2>&1
if exist "C:\SirsiDynix\Apache24\cgi-bin\printenv.pl" del /q "C:\SirsiDynix\Apache24\cgi-bin\printenv.pl"
echo -- Apache2.2 service config >> %LOG%
sc qc Apache2.2 >> %LOG% 2>&1
echo -- syntax test >> %LOG%
C:\SirsiDynix\Apache24\bin\httpd.exe -t >> %LOG% 2>&1
echo httpd -t exit %ERRORLEVEL% >> %LOG%
echo -- install service >> %LOG%
C:\SirsiDynix\Apache24\bin\httpd.exe -k install -n Apache2.4 >> %LOG% 2>&1
sc config Apache2.4 start= demand >> %LOG% 2>&1
net start Apache2.4 >> %LOG% 2>&1
sc query Apache2.4 >> %LOG% 2>&1
echo ==== %DATE% %TIME% done >> %LOG%
