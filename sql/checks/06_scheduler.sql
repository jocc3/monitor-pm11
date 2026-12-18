\set ON_ERROR_STOP on
SET ROLE pp_service;
SET application_name='pp11_writer';
BEGIN;
SET LOCAL lock_timeout='15s';
SELECT pg_backend_pid() AS writer, clock_timestamp() AS saving;
INSERT INTO public.v_checks(application_id,checked_at,status,reason,http_status,duration_ms)
SELECT id, date_trunc('milliseconds',clock_timestamp()), 'UP','OK',200,6
FROM public.v_applications WHERE health_url='http://localhost:19105/actuator/health';
COMMIT;
SELECT name,last_status,last_checked_at,clock_timestamp() AS committed
FROM public.v_applications WHERE health_url='http://localhost:19105/actuator/health';
