# Symphony / Oracle unic daily backup  -  runs 00:05 via scheduled task "SymphonyDailyBackup"
# Produces one compressed zip containing: Oracle Data Pump FULL export, Unicorn Config, Search (BRS index),
# Database (index dirs), Custom, Oracle net config, and a RESTORE-README.  Keeps 14 days on D:, 7 on C:, mirrors to F: if attached.
$ErrorActionPreference = 'Continue'
$env:ORACLE_HOME = 'D:\app\Administrator\product\11.2.0\dbhome_1'
$env:ORACLE_SID  = 'unic'
$env:TNS_ADMIN   = 'D:\SirsiDynix\instantclient_11_1'
$Root     = 'D:\Backups\Symphony'
$Work     = "$Root\work"
$LogDir   = "$Root\logs"
$Mirror   = 'C:\Backups\Symphony'
$Usb      = 'F:\Symphony_Backups'
$KeepD    = 14
$KeepC    = 7
$Stamp    = Get-Date -Format 'yyyyMMdd_HHmm'
$Day      = Get-Date -Format 'yyyyMMdd'
$Log      = "$LogDir\backup_$Day.log"
$Zip      = "$Root\Symphony_Backup_$Stamp.zip"
New-Item -ItemType Directory -Force -Path $Work,$LogDir,$Mirror | Out-Null
function Log($m) { $line = "{0} {1}" -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $m; $line | Tee-Object -FilePath $Log -Append }
Log "===== Symphony backup start ($Stamp) ====="
$ok = $true
try {
  # 0. clean staging
  Get-ChildItem $Work -Force -ErrorAction SilentlyContinue | Remove-Item -Recurse -Force -ErrorAction SilentlyContinue

  # 1. Oracle Data Pump full export (OS-authenticated sysdba; task runs as SYSTEM which is in ORA_DBA)
  $dmp = "FULL_DB_EXPORT_$Day.DMP"
  $par = "$Work\expdp.par"
  @"
userid='/ as sysdba'
directory=BACKUP_DIR
dumpfile=$dmp
logfile=expdp_$Day.log
full=y
reuse_dumpfiles=y
"@ | Out-File -Encoding ascii $par
  Log "expdp full=y -> $Work\$dmp"
  $p = Start-Process -FilePath "$env:ORACLE_HOME\bin\expdp.exe" -ArgumentList "parfile=$par" -Wait -PassThru -NoNewWindow -RedirectStandardOutput "$Work\expdp_stdout.txt" -RedirectStandardError "$Work\expdp_stderr.txt"
  $expLog = Get-Content "$Work\expdp_$Day.log" -ErrorAction SilentlyContinue
  $done = $expLog | Select-String 'successfully completed|completed with'
  if (-not (Test-Path "$Work\$dmp") -or -not $done) { $ok = $false; Log "ERROR: expdp did not complete. exit=$($p.ExitCode)"; $expLog | Select -Last 15 | ForEach-Object { Log "  $_" } }
  else { Log ("expdp OK: {0:N0} MB  - {1}" -f ((Get-Item "$Work\$dmp").Length/1MB), ($done | Select -Last 1).Line.Trim()) }

  # 2. Symphony application folders - copied with Symphony services HALTED so the BRS keyword
  #    index (Searchdb) is not captured half-updated. Wait first for any running report
  #    (e.g. the nightly adutext, which can run for hours) so it is never interrupted.
  $pidFile = 'D:\SirsiDynix\Unicorn\Locks\reportrun.pid'
  $waitUntil = (Get-Date).AddHours(6)
  while ((Test-Path $pidFile) -and ((Get-Content $pidFile -Raw -ErrorAction SilentlyContinue) -match '\d') -and ((Get-Date) -lt $waitUntil)) {
    Log "waiting: report running (pid $((Get-Content $pidFile -Raw).Trim()))"; Start-Sleep -Seconds 300
  }
  $halted = $false
  if ((Test-Path $pidFile) -and ((Get-Content $pidFile -Raw -ErrorAction SilentlyContinue) -match '\d')) {
    Log "WARNING: a report is still running after 6 h - copying with services UP (not halting)"
  } else {
    Log "halting Symphony services (auto_haltrun halt)"
    & cmd.exe /c "D:\SirsiDynix\Unicorn\Bin\auto_haltrun.bat halt" 2>&1 | Out-Null
    $halted = $true
  }
  try {
    foreach ($d in 'Config','Search','Database','Custom','Rptcustom','Bincustom','Searchdb','Autoids','Webcat','Webcatcommon') {
      $src = "D:\SirsiDynix\Unicorn\$d"
      if (Test-Path $src) {
        $null = robocopy $src "$Work\Unicorn\$d" /E /COPY:DAT /R:2 /W:2 /NP /NFL /NDL /NJH /XD Locks
        if ($LASTEXITCODE -ge 8) { $ok = $false; Log "ERROR: robocopy $d exit $LASTEXITCODE" } else { Log "copied Unicorn\$d (robocopy exit $LASTEXITCODE)" }
      }
    }
  } finally {
    # always bring Symphony back, even if a copy failed
    if ($halted) {
      Log "restarting Symphony services (auto_haltrun run)"
      & cmd.exe /c "D:\SirsiDynix\Unicorn\Bin\auto_haltrun.bat run" 2>&1 | Out-Null
      Start-Sleep -Seconds 20
      if (Test-Path 'D:\SirsiDynix\Unicorn\Locks\sockserver.pid') { Log "Symphony services running again" }
      else { $ok = $false; Log "ERROR: Symphony services may not have restarted - check D:\SirsiDynix\Unicorn\Logs\error" }
    }
  }
  # 3. Oracle network config + listener (for recovery)
  New-Item -ItemType Directory -Force -Path "$Work\OracleNet" | Out-Null
  Copy-Item "$env:TNS_ADMIN\tnsnames.ora","$env:TNS_ADMIN\sqlnet.ora" "$Work\OracleNet" -ErrorAction SilentlyContinue
  Copy-Item "$env:ORACLE_HOME\NETWORK\ADMIN\*.ora" "$Work\OracleNet" -ErrorAction SilentlyContinue
  reg export "HKLM\SOFTWARE\ODBC\ODBC.INI" "$Work\OracleNet\odbc_dsn.reg" /y | Out-Null
  Copy-Item "$Root\RESTORE-README.txt" $Work -ErrorAction SilentlyContinue

  # 4. compress
  Log "compressing -> $Zip"
  Remove-Item "$Work\expdp.par" -ErrorAction SilentlyContinue
  # Compress-Archive (PS 5.1) fails on any file > 2 GB ("Stream was too long"); ZipFile streams and writes ZIP64.
  Add-Type -AssemblyName System.IO.Compression.FileSystem
  if (Test-Path $Zip) { Remove-Item $Zip -Force }
  [System.IO.Compression.ZipFile]::CreateFromDirectory($Work, $Zip, [System.IO.Compression.CompressionLevel]::Optimal, $false)
  if (Test-Path $Zip) { Log ("zip OK: {0:N0} MB" -f ((Get-Item $Zip).Length/1MB)) } else { $ok = $false; Log "ERROR: zip not created" }

  # 5. mirror to C: (other RAID array) and to USB F: if present
  if (Test-Path $Zip) {
    Copy-Item $Zip $Mirror -Force; Log "mirrored to $Mirror"
    if (Test-Path 'F:\') { New-Item -ItemType Directory -Force -Path $Usb | Out-Null; Copy-Item $Zip $Usb -Force; Log "mirrored to $Usb" } else { Log "F: not attached - USB mirror skipped" }
  }

  # 6. retention
  Get-ChildItem "$Root\Symphony_Backup_*.zip"   | Where-Object { $_.LastWriteTime -lt (Get-Date).AddDays(-$KeepD) } | ForEach-Object { Log "prune $($_.Name)"; Remove-Item $_.FullName -Force }
  Get-ChildItem "$Mirror\Symphony_Backup_*.zip" | Where-Object { $_.LastWriteTime -lt (Get-Date).AddDays(-$KeepC) } | ForEach-Object { Log "prune mirror $($_.Name)"; Remove-Item $_.FullName -Force }
  Get-ChildItem "$LogDir\backup_*.log" | Where-Object { $_.LastWriteTime -lt (Get-Date).AddDays(-60) } | Remove-Item -Force

  # 7. clean staging (dump is inside the zip)
  Get-ChildItem $Work -Force -ErrorAction SilentlyContinue | Remove-Item -Recurse -Force -ErrorAction SilentlyContinue
} catch { $ok = $false; Log "ERROR: $($_.Exception.Message)" }
if ($ok) { Log "===== backup finished OK =====" } else { Log "===== backup finished WITH ERRORS =====" }
exit ([int](-not $ok))
