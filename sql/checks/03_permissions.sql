\set ON_ERROR_STOP on
BEGIN;
SET LOCAL ROLE pp_operator;
INSERT INTO public.v_applications(name,health_url)
VALUES ('Permissions test','http://localhost:19103/actuator/health') RETURNING id AS app \gset
UPDATE public.v_applications SET name='Operator edit' WHERE id=:app;
DO $$
BEGIN
    BEGIN
        UPDATE public.v_applications SET health_url='file:///actuator/health' WHERE name='Operator edit';
        RAISE EXCEPTION 'Invalid URL accepted';
    EXCEPTION WHEN check_violation THEN
        RAISE NOTICE 'Invalid URL rejected, SQLSTATE %',SQLSTATE;
    END;
    BEGIN
        PERFORM 1 FROM public.application__config;
        RAISE EXCEPTION 'Direct access allowed';
    EXCEPTION WHEN insufficient_privilege THEN
        RAISE NOTICE 'Operator direct read denied, SQLSTATE %',SQLSTATE;
    END;
END;
$$;
SET LOCAL ROLE pp_service;
INSERT INTO public.v_checks(application_id,checked_at,status,reason,duration_ms)
VALUES (:app,'2026-01-01 10:00Z','UP','OK',5);
SET LOCAL ROLE pp_reader;
SELECT name,last_status FROM public.v_applications WHERE id=:app;
SELECT * FROM public.availability(:app,'2026-01-01 10:00Z','2026-01-01 10:01Z');
DO $$
BEGIN
    BEGIN
        UPDATE public.v_applications SET name='Forbidden' WHERE name='Operator edit';
        RAISE EXCEPTION 'Read-only update allowed';
    EXCEPTION WHEN insufficient_privilege THEN
        RAISE NOTICE 'Reader update denied, SQLSTATE %',SQLSTATE;
    END;
    BEGIN
        PERFORM 1 FROM public.access__user;
        RAISE EXCEPTION 'Account access allowed';
    EXCEPTION WHEN insufficient_privilege THEN
        RAISE NOTICE 'Reader account access denied, SQLSTATE %',SQLSTATE;
    END;
END;
$$;
RESET ROLE;
SELECT action,changed_by,old_name,new_name FROM public.audit_log
WHERE application_id=:app ORDER BY id;
ROLLBACK;
