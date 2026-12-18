\set ON_ERROR_STOP on
BEGIN;
SET LOCAL TIME ZONE 'UTC';
INSERT INTO public.application__config(name,health_url)
VALUES ('Plan test','http://localhost:19104/actuator/health') RETURNING id AS app \gset
INSERT INTO public.monitor__check(application_id,checked_at,status,reason,duration_ms)
SELECT :app, timestamptz '2026-01-01 00:00Z' + n * interval '1 minute', 'UP','OK',8
FROM generate_series(0,4999) AS n;
ANALYZE public.monitor__check;
EXPLAIN (ANALYZE, BUFFERS)
SELECT id,checked_at,status FROM public.v_checks
WHERE application_id=:app AND checked_at <= '2026-01-03 12:00Z'
ORDER BY checked_at DESC,id DESC LIMIT 1;
ROLLBACK;
