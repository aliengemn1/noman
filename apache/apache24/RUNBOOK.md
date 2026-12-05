# Runbook: Apache 2.2.15 -> Apache 2.4.71 (SirsiDynix Symphony WebCat + MARC export)

Server: <server> (Windows). All commands are for an **elevated cmd.exe**
("Run as administrator") **on the server** unless marked *[workstation]*.

| Item | Value |
|---|---|
| Old Apache | `C:\SirsiDynix\Apache2.2.15\Apache-2.2` -- service **`Apache2.2`** (from the MSI log: `HKLM\System\CurrentControlSet\Services\Apache2.2`), port 80 |
| New Apache | `C:\SirsiDynix\Apache24` -- service **`Apache2.4`**, port 8081 for testing, then 80 |
| Export tool static | `C:\SirsiDynix\marc-export\integration` (index.html, dashboard.html, vue.global.prod.js) |
| Export backend | Spring Boot on `127.0.0.1:8080` (must be running for `/api/` to work) |
| Port switch | `C:\SirsiDynix\Apache24\conf\httpd.conf`, line `Define HTTPPORT 8081` -> `Define HTTPPORT 80` |

Prepared bundle (on the admin workstation):

```
C:\Users\asheh\AppData\Local\Temp\claude\s\306961554357\scratchpad\apache24\stage\Apache24\              (Apache 2.4.71 + migrated conf)
C:\Users\asheh\AppData\Local\Temp\claude\s\306961554357\scratchpad\apache24\stage\marc-export\integration\
C:\Users\asheh\AppData\Local\Temp\claude\s\306961554357\scratchpad\dl\vc_redist.x64.exe
```

Nothing in steps 0-5 touches the running 2.2 service; WebCat stays up on :80 until step 6.

---

## 0. Pre-checks (server)

```bat
:: Confirm the old service name, its start type and the account it runs as
sc qc Apache2.2
sc query Apache2.2
:: If "Apache2.2" is not found, list every Apache service:
sc query state= all | findstr /i "SERVICE_NAME DISPLAY_NAME" | findstr /i apache
wmic service where "PathName like '%%httpd%%'" get Name,DisplayName,PathName,StartMode,StartName

:: Make sure 8081 is free and see who owns 80
netstat -ano | findstr /r /c:":8081 " /c:":80 "
```

Note `SERVICE_START_NAME` from `sc qc Apache2.2`. If it is **not** `LocalSystem`,
apply the same account to Apache2.4 in step 3 (the WebCat CGI needs read access to
`D:\SirsiDynix\Unicorn` and the Oracle instant client).

Backup the 2.2 config (read-only copy, for reference):

```bat
mkdir C:\SirsiDynix\backup-apache22
robocopy C:\SirsiDynix\Apache2.2.15\Apache-2.2\conf C:\SirsiDynix\backup-apache22\conf /E
```

## 1. Copy the bundle to the server  *[workstation]*

From an elevated cmd on the admin workstation (admin share already authenticated):

```bat
set SP=C:\Users\asheh\AppData\Local\Temp\claude\s\306961554357\scratchpad
robocopy "%SP%\apache24\stage\Apache24" "\\<server>\C$\SirsiDynix\Apache24" /E
robocopy "%SP%\apache24\stage\marc-export\integration" "\\<server>\C$\SirsiDynix\marc-export\integration" /E
mkdir "\\<server>\C$\SirsiDynix\install"
copy /Y "%SP%\dl\vc_redist.x64.exe" "\\<server>\C$\SirsiDynix\install\"
```

(robocopy exit codes 0-7 are success.)

## 2. Install VC++ 2015-2022 x64 runtime  (server)

```bat
C:\SirsiDynix\install\vc_redist.x64.exe /install /quiet /norestart /log C:\SirsiDynix\install\vc_redist.log
echo %ERRORLEVEL%
:: 0 = installed, 1638 = newer version already present (fine), 3010 = installed, reboot pending
dir C:\Windows\System32\vcruntime140.dll C:\Windows\System32\vcruntime140_1.dll
```

A 3010 does not block Apache; do not reboot during business hours just for it.

## 3. Copy WebCat content from 2.2 into the new tree (2.2 stays intact)

Remove the Apache Lounge sample files first so only the WebCat content is present:

```bat
del /Q C:\SirsiDynix\Apache24\htdocs\index.html
del /Q C:\SirsiDynix\Apache24\cgi-bin\printenv.pl

robocopy C:\SirsiDynix\Apache2.2.15\Apache-2.2\htdocs   C:\SirsiDynix\Apache24\htdocs   /E /COPY:DAT /R:1 /W:1
robocopy C:\SirsiDynix\Apache2.2.15\Apache-2.2\cgi-bin  C:\SirsiDynix\Apache24\cgi-bin  /E /COPY:DAT /R:1 /W:1

dir C:\SirsiDynix\Apache24\cgi-bin\cgisirsi.exe
```

(The 2.2 `cgi-bin\printenv.pl` is the stock Apache sample and gets copied too; it
dumps the CGI environment. Delete `C:\SirsiDynix\Apache24\cgi-bin\printenv.pl` after
the copy unless you want it for troubleshooting.)

Syntax-check and install the service:

```bat
cd /d C:\SirsiDynix\Apache24\bin
httpd.exe -t
httpd.exe -S
httpd.exe -k install -n Apache2.4
:: only if Apache2.2 does NOT run as LocalSystem (see step 0):
::   sc config Apache2.4 obj= "DOMAIN\user" password= "********"
```

`httpd -t` must print `Syntax OK` (an AH00558 "Could not reliably determine the
server's fully qualified domain name" warning is harmless; 2.2 logs the same one).

## 4. Start 2.4 side-by-side on port 8081

```bat
sc start Apache2.4
sc query Apache2.4
netstat -ano | findstr /c:":8081 "
type C:\SirsiDynix\Apache24\logs\error.log
```

Optional, only if you want to test from another PC (remove it in step 6):

```bat
netsh advfirewall firewall add rule name="Apache24 test 8081" dir=in action=allow protocol=TCP localport=8081
```

## 5. Side-by-side tests

On the server (curl.exe ships with Windows Server 2019+/Windows 10+), or in a browser:

```bat
curl -s -o NUL -w "%{http_code}\n" http://localhost:8081/
curl -s -o NUL -w "%{http_code}\n" http://localhost:8081/uhtbin/cgisirsi.exe/X/0/0/49
curl -s -o NUL -w "%{http_code}\n" http://localhost:8081/integration/index.html
curl -s -o NUL -w "%{http_code}\n" http://localhost:8081/integration/dashboard.html
curl -s -o NUL -w "%{http_code}\n" http://localhost:8081/integration/vue.global.prod.js
curl -s http://localhost:8081/api/dashboard/summary
```

(These are for typing interactively; inside a .bat file write `%%{http_code}`.)

Expected:

| URL | Expected |
|---|---|
| `/` | 200, the WebCat start page (same as `http://localhost/`) |
| `/uhtbin/cgisirsi.exe/X/0/0/49` | 200, the WebCat search page; byte size close to what 2.2 returns (`curl -s http://localhost/uhtbin/cgisirsi.exe/X/0/0/49 -o 22.html` vs `... :8081 ... -o 24.html`) |
| `/integration/index.html`, `dashboard.html`, `vue.global.prod.js` | 200 |
| `/api/dashboard/summary` | 200 + JSON when the Spring Boot backend is running; **503** means Apache is fine but nothing listens on 127.0.0.1:8080 |

Also click through in a browser on `http://<server>:8081/uhtbin/cgisirsi.exe/X/0/0/49`:
run a keyword search, open a full record, log in as a patron. Then check
`C:\SirsiDynix\Apache24\logs\error.log` for errors. A WebCat CGI error there that does
not appear in 2.2 most likely means an environment/permission difference
(service account, `UPATH`, `TNS_ADMIN`).

Note: WebCat may build absolute links that point back to port 80 (2.2) during this
test -- that is expected while side-by-side, and goes away after cutover.

## 6. Cutover (short outage, ~1 minute)

```bat
:: 6a. stop 2.4 (test instance) and 2.2, set 2.2 to Manual
sc stop Apache2.4
sc stop Apache2.2
sc config Apache2.2 start= demand

:: 6b. switch port 8081 -> 80 (the one-line change)
powershell -NoProfile -Command "(Get-Content 'C:\SirsiDynix\Apache24\conf\httpd.conf') -replace '^Define HTTPPORT 8081$','Define HTTPPORT 80' | Set-Content -Encoding ASCII 'C:\SirsiDynix\Apache24\conf\httpd.conf'"
findstr /b /c:"Define HTTPPORT" C:\SirsiDynix\Apache24\conf\httpd.conf
::   must show:  Define HTTPPORT 80
::   (or edit it by hand in notepad: the line is marked ">>> PORT SWITCH")

:: 6c. confirm port 80 is free, test syntax, start 2.4, make it automatic
netstat -ano | findstr /c:":80 "
C:\SirsiDynix\Apache24\bin\httpd.exe -t
sc config Apache2.4 start= auto
sc start Apache2.4
sc query Apache2.4

:: 6d. remove the temporary firewall rule if you added one
netsh advfirewall firewall delete rule name="Apache24 test 8081"
```

Re-run the step 5 checks against port 80:

```bat
curl -s -o NUL -w "%{http_code}\n" http://localhost/uhtbin/cgisirsi.exe/X/0/0/49
curl -s -o NUL -w "%{http_code}\n" http://localhost/integration/index.html
curl -s http://localhost/api/dashboard/summary
```

## 7. Rollback (any time)

Back to 2.2 on port 80:

```bat
sc stop Apache2.4
sc config Apache2.4 start= demand
sc config Apache2.2 start= auto
sc start Apache2.2
sc query Apache2.2
curl -s -o NUL -w "%{http_code}\n" http://localhost/uhtbin/cgisirsi.exe/X/0/0/49
```

Nothing under `C:\SirsiDynix\Apache2.2.15` was modified, so 2.2 comes back exactly as it was.
(Note: 2.2 does not serve `/integration/` or `/api/`; the MARC export tool is only
available through 2.4 or directly on the backend.)

Full removal of 2.4 (only if abandoning the upgrade):

```bat
sc stop Apache2.4
C:\SirsiDynix\Apache24\bin\httpd.exe -k uninstall -n Apache2.4
netsh advfirewall firewall delete rule name="Apache24 test 8081"
rmdir /S /Q C:\SirsiDynix\Apache24
```

The VC++ runtime can stay installed (it is shared and harmless); to remove it use
"Apps & features" -> "Microsoft Visual C++ 2015-2022 Redistributable (x64)".

## Reference: what was migrated

* All 2.2 modules kept (authn_default/authz_default -> authn_core/authz_core); added
  headers, proxy, proxy_http, reqtimeout, filter, version. No mod_access_compat.
* `Order/Allow/Deny/Satisfy` -> `Require all denied|granted`.
* `DefaultType text/plain` dropped (obsolete in 2.4).
* `Timeout 300` set explicitly (2.2 effective default; 2.4 default is 60).
* Log files keep 2.2 names `logs\error.log`, `logs\access.log` (common format).
* WebCat: `ScriptAlias /uhtbin/` + `/cgi-bin/` -> `C:/SirsiDynix/Apache24/cgi-bin/`,
  `SetEnv UPATH / ORACLE_SID / TNS_ADMIN / NLS_LANG` unchanged.
* Export tool in `conf\extra\httpd-marc-export.conf`: `Alias /integration/`,
  `ProxyPass /api/ http://127.0.0.1:8080/api/`, `ProxyTimeout 1800`, `ProxyPreserveHost On`.
