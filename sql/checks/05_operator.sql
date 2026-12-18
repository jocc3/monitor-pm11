\set ON_ERROR_STOP on
SET ROLE pp_operator;
INSERT INTO public.v_applications(name,health_url)
SELECT 'Before edit','http://localhost:19105/actuator/health'
WHERE NOT EXISTS (SELECT 1 FROM public.v_applications WHERE health_url='http://localhost:19105/actuator/health');
BEGIN;
UPDATE public.v_applications SET name='After edit'
WHERE health_url='http://localhost:19105/actuator/health';
SELECT pg_backend_pid() AS editor, clock_timestamp() AS editing;
SELECT pg_sleep(6);
RESET ROLE;
SELECT pid AS writer,wait_event_type,wait_event,pg_blocking_pids(pid) AS blocked_by
FROM pg_stat_activity WHERE application_name='pp11_writer' AND datname=current_database();
COMMIT;
SELECT clock_timestamp() AS committed;
