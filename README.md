# Сервис мониторинга доступности приложений

## Получение проекта

Для запуска в Windows нужны PowerShell, Git, JDK 17, Maven 3.9, curl, PostgreSQL 18 с клиентскими утилитами, MS Access и драйвер PostgreSQL Unicode ODBC разрядности Access.

```powershell
git clone https://github.com/jocc3/monitor-pm11.git
Set-Location monitor-pm11
```

## База данных и права

Локальный сервер PostgreSQL должен принимать подключения по TLS на порту 55471. Команда `createdb` нужна только для новой базы. При обновлении использовать копию базы учебной практики с именем `monitor_pp11`.

```powershell
$env:PGHOST = '127.0.0.1'
$env:PGPORT = '55471'
$env:PGSSLMODE = 'require'
$env:PGUSER = 'postgres'
$env:PGCLIENTENCODING = 'UTF8'
createdb monitor_pp11
psql -X -v ON_ERROR_STOP=1 -d monitor_pp11 -f sql/migrate.sql
psql -X -d monitor_pp11
```

Скрипт `sql/migrate.sql` применяет начальную схему `src/main/resources/sql/schema.sql`, миграции и права. Задайте пароли ролей в `psql`.

```text
\password pp_service
\password pp_operator
\password pp_reader
\password pp_backup
\q
```

## Запуск

Задайте параметры `application.properties` через переменные окружения. Пароль API должен содержать не менее 12 символов и занимать не более 72 байт в UTF-8.

```powershell
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:55471/monitor_pp11?sslmode=require'
$env:DB_USER = 'pp_service'
$env:DB_PASSWORD = (Get-Credential -UserName pp_service -Message 'PostgreSQL').GetNetworkCredential().Password
$env:MONITOR_ADMIN_PASSWORD = (Get-Credential -UserName admin -Message 'REST API').GetNetworkCredential().Password
$env:MONITOR_READER_PASSWORD = (Get-Credential -UserName reader -Message 'REST API').GetNetworkCredential().Password
mvn spring-boot:run
```

## REST API

Выполните во втором окне PowerShell. curl запросит пароль API.

```powershell
$api = 'http://127.0.0.1:8080/api'
$body = '{"name":"demo","healthUrl":"http://127.0.0.1:8080/actuator/health"}'
$app = $body | curl.exe --user admin -H 'Content-Type: application/json' --data-binary '@-' "$api/admin/apps" | ConvertFrom-Json
$id = $app.id
curl.exe --user reader "$api/apps"
curl.exe --user reader "$api/apps/$id"
```

Через две минуты после регистрации запросите статистику за последнюю минуту.

```powershell
$end = [DateTime]::UtcNow
$from = $end.AddMinutes(-1).ToString('yyyy-MM-ddTHH:mm:ss.fffZ')
$to = $end.ToString('yyyy-MM-ddTHH:mm:ss.fffZ')
curl.exe --user reader --get "$api/stats/uptime" --data-urlencode "appId=$id" --data-urlencode "from=$from" --data-urlencode "to=$to"
curl.exe --user reader --get "$api/stats/downtimes" --data-urlencode "appId=$id" --data-urlencode "from=$from" --data-urlencode "to=$to"
```

## MS Access

В администраторе источников ODBC создать пользовательский источник `PM11_Local` с драйвером PostgreSQL Unicode. Указать сервер `127.0.0.1`, порт `55471`, базу `monitor_pp11` и режим SSL `require`. Пароль в источнике не сохранять.

Откройте `access/Monitor.accdb` и подключитесь под ролью `pp_operator` или `pp_reader`.

## Резервное копирование и восстановление

Создать в `%LOCALAPPDATA%\PM11` два файла libpq с доступом только для владельца. Формат строки `хост:порт:база:пользователь:пароль`. В `pp_backup.conf` нужна запись для `pp_backup` в `monitor_pp11`. В `postgres.conf` нужны записи для `postgres` в базах `postgres` и `monitor_restore`. Для всех записей указать `127.0.0.1` и порт `55471`.

```powershell
$dir = Join-Path $env:LOCALAPPDATA 'PM11'
$copies = Join-Path $dir 'copies'
$pass = Join-Path $dir 'pp_backup.conf'
$adminPass = Join-Path $dir 'postgres.conf'
.\backup\Backup.ps1 -Destination $copies -PassFile $pass
.\backup\Register-Backup.ps1 -Destination $copies -PassFile $pass -Time '02:00'
Get-ScheduledTaskInfo -TaskName 'PM11-Monitor-Backup'
```

Задание запускается ежедневно в 02:00 по местному времени при открытом сеансе Windows. Для восстановления храните вместе файлы `.dump` и `.dump.check`. База `monitor_restore` должна быть новой.

```powershell
$latest = Get-ChildItem $copies -Filter 'monitor_pp11_*.dump' | Sort-Object Name -Descending | Select-Object -First 1
.\backup\Restore.ps1 -Archive $latest.FullName -Target monitor_restore -PassFile $adminPass
```
