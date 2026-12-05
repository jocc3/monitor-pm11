# Сервис мониторинга ПМ.11

Вариант 1: сервис мониторинга доступности приложений с REST API и хранением результатов в PostgreSQL.

## Требования

- JDK 17+.
- Maven 3.9+.
- PostgreSQL 16+.
- PowerShell, curl.
- Команды `java`, `mvn` и `psql` доступны в PATH.

## Структура проекта

```text
pom.xml
README.md
src/
  main/
    java/ru/practice/monitor/
      Monitor__Application.java
      access/
      api/
      application/
      monitor/
      statistics/
    resources/
      application.properties
      sql/schema.sql
  test/java/ru/practice/monitor/
target/
  monitor-1.0.0.jar
```

## Получение проекта

```powershell
git clone https://github.com/jocc3/monitor-pm11.git
cd monitor-pm11
```

## Создание БД

```powershell
psql -h localhost -U postgres -d postgres
```

В psql:

```sql
CREATE ROLE monitor LOGIN;
\password monitor
CREATE DATABASE monitor OWNER monitor;
\q
```

SQL-скрипт таблиц: `src/main/resources/sql/schema.sql`. Схема создаётся автоматически при запуске. Ручное выполнение:

```powershell
psql -h localhost -U monitor -d monitor -f src/main/resources/sql/schema.sql
```

## Конфигурация

Файл: `src/main/resources/application.properties`.

```powershell
$env:DB_URL='jdbc:postgresql://localhost:5432/monitor'
$env:DB_USER='monitor'
$env:DB_PASSWORD='replace-with-database-password'
$env:MONITOR_ADMIN_PASSWORD='replace-with-admin-password'
$env:MONITOR_READER_PASSWORD='replace-with-reader-password'
$env:MONITOR_CRON='0 * * * * *'
```

Пароли учётных записей API должны содержать не менее 12 символов. Проверки выполняются каждую минуту. Учётные записи `admin` и `reader` создаются при первом запуске.

## Запуск

```powershell
mvn spring-boot:run
```

## Проверка API

Аутентификация: HTTP Basic. Пароль в командах `--user admin` и `--user reader` вводится по запросу curl. При изменённых именах аккаунтов использовать соответствующие имена.

### Добавление целевого приложения

Целевое приложение должно предоставлять `GET /actuator/health` с JSON `{"status":"UP"}` или `{"status":"DOWN"}`. Допускаются дополнительные `details` и `components`.

```powershell
'{"name":"demo","healthUrl":"http://127.0.0.1:9000/actuator/health"}' | curl.exe --user admin -H 'Content-Type: application/json' --data-binary '@-' http://127.0.0.1:8080/api/admin/apps
```

Ответ: `201 Created`.

### Доступность и периоды простоя

Подставить фактический `appId` и прошедший период после первого наблюдения. Время: ISO 8601 с часовым поясом, точность до миллисекунд; `from < to <= текущее время`.

```powershell
curl.exe --user reader --get http://127.0.0.1:8080/api/stats/uptime --data-urlencode 'appId=1' --data-urlencode 'from=2026-12-03T10:00:00Z' --data-urlencode 'to=2026-12-03T10:10:00Z'
curl.exe --user reader --get http://127.0.0.1:8080/api/stats/downtimes --data-urlencode 'appId=1' --data-urlencode 'from=2026-12-03T10:00:00Z' --data-urlencode 'to=2026-12-03T10:10:00Z'
```
