\set ON_ERROR_STOP on
BEGIN;
SET LOCAL TIME ZONE 'UTC';
INSERT INTO public.application__config(name,health_url)
VALUES ('DML test','http://localhost:19102/actuator/health') RETURNING id AS app \gset
UPDATE public.application__config SET name='DML renamed' WHERE id=:app;
MERGE INTO public.application__config AS app
USING (VALUES ('DML merged','http://localhost:19102/actuator/health')) AS data(name, url)
ON app.health_url=data.url
WHEN MATCHED THEN UPDATE SET name=data.name
WHEN NOT MATCHED THEN INSERT (name,health_url) VALUES (data.name,data.url);
INSERT INTO public.monitor__check(application_id,checked_at,status,reason,duration_ms)
VALUES (:app,'2026-01-01 10:00Z','UP','OK',8),
       (:app,'2026-01-01 10:05Z','DOWN','TIMEOUT',3000),
       (:app,'2026-01-01 10:10Z','UP','OK',11);
SELECT id,name,last_status,last_checked_at FROM public.v_applications WHERE id=:app;
SELECT * FROM public.availability(:app,'2026-01-01 10:00Z','2026-01-01 10:20Z');
DELETE FROM public.monitor__check WHERE application_id=:app;
DELETE FROM public.application__config WHERE id=:app;
SELECT action,changed_by,old_name,new_name FROM public.audit_log
WHERE application_id=:app ORDER BY id;
ROLLBACK;
