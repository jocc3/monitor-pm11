\set ON_ERROR_STOP on
BEGIN;
INSERT INTO public.application__config(name,health_url,created_at)
VALUES ('Каталог услуг','http://127.0.0.1:19001/actuator/health','2026-12-15 09:59:00+00'),
       ('Служба заявок','http://127.0.0.1:19002/actuator/health','2026-12-15 09:59:00+00');
WITH samples AS (
    SELECT id, name, minute,
        CASE WHEN name = 'Каталог услуг' AND minute BETWEEN 10 AND 13 THEN 'REPORTED_DOWN'
             WHEN name = 'Каталог услуг' AND minute BETWEEN 35 AND 39 THEN 'TIMEOUT'
             WHEN name = 'Каталог услуг' AND minute BETWEEN 40 AND 42 THEN 'CONNECTION_ERROR'
             ELSE 'OK' END AS cause
    FROM public.application__config
    CROSS JOIN generate_series(0,59) AS minute
    WHERE name IN ('Каталог услуг','Служба заявок')
)
INSERT INTO public.monitor__check(application_id,checked_at,status,reason,http_status,duration_ms)
SELECT id, timestamptz '2026-12-15 10:00:00+00' + minute * interval '1 minute',
       CASE WHEN cause='OK' THEN 'UP' ELSE 'DOWN' END, cause,
       CASE cause WHEN 'OK' THEN 200 WHEN 'REPORTED_DOWN' THEN 503 END,
       CASE cause WHEN 'TIMEOUT' THEN 3000 ELSE 8 + minute % 12 END
FROM samples ORDER BY minute, id;
COMMIT;
