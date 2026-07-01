# Deploying the MARC21 export on the server (Apache + Java)

Architecture: **Apache** serves the Vue static files and reverse-proxies
`/api/*` to the **Spring Boot** app, which talks to **Oracle 11g** and writes
CSVs to a folder on disk.

```
Browser ──► Apache :80 ──┬─► /          → Vue static files (dist/)
                         └─► /api/*      → Spring Boot :8080 ─► Oracle (unic)
                                                              └─► /var/lib/marc-export/*.csv
```

---

## 1. Build the backend (on a build machine with JDK 17)

```bash
cd /path/to/noman
./gradlew bootJar          # or: gradle bootJar
# -> build/libs/marc21-export-1.0.0.jar  (self-contained, embeds Tomcat)
```

Copy that jar to the server, e.g. `/opt/marc-export/app.jar`.

> The server only needs a **JRE 17+** to run the jar — no Gradle, no Tomcat
> install. Check with `java -version`.

## 2. Create the output dir + a service user

```bash
sudo useradd -r -s /usr/sbin/nologin marcexport
sudo mkdir -p /var/lib/marc-export
sudo chown marcexport:marcexport /var/lib/marc-export
```

## 3. Put credentials in an EnvironmentFile (NOT in code)

```bash
sudo install -m 600 -o marcexport -g marcexport /dev/null /etc/marc-export.env
sudoedit /etc/marc-export.env
```
```ini
DB_HOST=192.168.100.150
DB_PORT=1521
DB_SID=unic
DB_USER=sirsi
DB_PASS=sirsi
EXPORT_DIR=/var/lib/marc-export
SERVER_PORT=8080
```
- Mode `600`, owned by the service user → only it (and root) can read the secret.
- **To change the DB password:** edit this file, then `sudo systemctl restart
  marc-export`. No rebuild.

## 4. Run the backend as a systemd service

`/etc/systemd/system/marc-export.service`:
```ini
[Unit]
Description=MARC21 catalog export API
After=network.target

[Service]
User=marcexport
EnvironmentFile=/etc/marc-export.env
ExecStart=/usr/bin/java -Xmx512m -jar /opt/marc-export/app.jar
SuccessExitStatus=143
Restart=on-failure

[Install]
WantedBy=multi-user.target
```
`-Xmx512m` is plenty — the export streams, so memory stays flat (verified: 31 MB
for a 3k-row run, same for 253k).

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now marc-export
sudo systemctl status marc-export
curl -s -X POST http://127.0.0.1:8080/api/export   # should return {"jobId":"..."}
```

## 5. Build + deploy the Vue front end

In your Vue project, mount `frontend/ExportButton.vue` somewhere, then:
```bash
npm run build                 # produces dist/
sudo rsync -a --delete dist/ /var/www/library/dist/
```
The component calls `/api/export` (relative) so Apache routing just works.

## 6. Apache config

Enable modules and drop in the vhost (already provided in `apache/marc-export.conf`):
```bash
sudo a2enmod proxy proxy_http headers
sudo cp apache/marc-export.conf /etc/apache2/sites-available/
sudo a2ensite marc-export
sudo apachectl configtest && sudo systemctl reload apache2
```
Key lines it sets (see the file for the full vhost):
- `DocumentRoot /var/www/library/dist` + SPA fallback to `index.html`
- `ProxyPass /api/  http://127.0.0.1:8080/api/  timeout=1800`
- `ProxyTimeout 1800` / `Timeout 1800` — so a slow 200k-row **download** isn't cut off
  (the export itself is async, so the start call returns instantly anyway)

> On RHEL/CentOS the paths differ: config goes in
> `/etc/httpd/conf.d/marc-export.conf`, modules are usually built in, reload with
> `sudo systemctl reload httpd`. SELinux: allow Apache outbound proxy with
> `sudo setsebool -P httpd_can_network_connect 1`.

## 7. Smoke test end-to-end

1. Browse to `http://<server>/` → click **Export catalog to Excel (CSV)**.
2. Button shows *Preparing…* with a live row count.
3. When done, the download link appears → opens in Excel with Arabic intact (BOM).

## 8. Optional hardening

- **HTTPS:** put this vhost behind `mod_ssl` / certbot (`*:443`).
- **Concurrency:** the worker pool runs 2–4 exports at once (`AsyncConfig`).
- **Retention:** old CSVs auto-delete after `EXPORT_DIR` retention (24h default,
  `export.retention-hours`). Nothing to cron.
- **Clustering:** job state is in-memory (single node). For 2+ backend nodes,
  move `JobRegistry` to a shared store and `EXPORT_DIR` to shared storage.
