DO $$
DECLARE
    login_name text;
BEGIN
    FOREACH login_name IN ARRAY ARRAY['pp_service', 'pp_operator', 'pp_reader', 'pp_backup'] LOOP
        IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = login_name) THEN
            EXECUTE format('CREATE ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE', login_name);
        END IF;
    END LOOP;
    EXECUTE format('REVOKE ALL ON DATABASE %I FROM PUBLIC', current_database());
    EXECUTE format('GRANT CONNECT ON DATABASE %I TO pp_service, pp_operator, pp_reader, pp_backup',
                   current_database());
END;
$$;

REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO pp_service, pp_operator, pp_reader, pp_backup;
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM PUBLIC, pp_operator, pp_reader, pp_backup, pp_service;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM PUBLIC, pp_operator, pp_reader, pp_backup, pp_service;
REVOKE ALL ON FUNCTION public.availability(bigint, timestamptz, timestamptz),
    public.sync_status(), public.audit_configuration() FROM PUBLIC, pp_operator, pp_reader, pp_backup, pp_service;

GRANT SELECT ON public.v_applications, public.v_checks TO pp_operator, pp_reader, pp_service;
GRANT EXECUTE ON FUNCTION public.availability(bigint, timestamptz, timestamptz)
    TO pp_operator, pp_reader, pp_service;
GRANT INSERT (name, health_url), UPDATE (name, health_url) ON public.v_applications TO pp_operator;
GRANT INSERT (name, health_url) ON public.v_applications TO pp_service;
GRANT INSERT (application_id, checked_at, status, reason, http_status, duration_ms)
    ON public.v_checks TO pp_service;
GRANT SELECT, INSERT ON public.access__user, public.access__role TO pp_service;

GRANT SELECT ON ALL TABLES IN SCHEMA public TO pp_backup;
GRANT SELECT ON ALL SEQUENCES IN SCHEMA public TO pp_backup;
GRANT INSERT ON public.backup_log TO pp_backup;
GRANT USAGE ON SEQUENCE public.backup_log_id_seq TO pp_backup;
