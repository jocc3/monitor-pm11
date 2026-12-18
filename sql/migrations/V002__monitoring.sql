CREATE OR REPLACE VIEW public.v_applications AS
SELECT id, name, health_url, created_at, last_status, last_checked_at
FROM public.application__config;

CREATE OR REPLACE VIEW public.v_checks AS
SELECT id, application_id, checked_at, status, reason, http_status, duration_ms
FROM public.monitor__check;

CREATE OR REPLACE FUNCTION public.sync_status()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
DECLARE
    app_id bigint;
BEGIN
    FOR app_id IN
        SELECT DISTINCT x FROM unnest(ARRAY[OLD.application_id, NEW.application_id]) AS x
        WHERE x IS NOT NULL ORDER BY x
    LOOP
        PERFORM 1 FROM public.application__config WHERE id = app_id FOR NO KEY UPDATE;
        UPDATE public.application__config
        SET (last_status, last_checked_at) = (
            SELECT status, checked_at FROM public.monitor__check
            WHERE application_id = app_id ORDER BY checked_at DESC, id DESC LIMIT 1
        )
        WHERE id = app_id;
    END LOOP;
    RETURN NULL;
END;
$$;

CREATE OR REPLACE TRIGGER check_status
AFTER INSERT OR UPDATE OF status, checked_at, application_id OR DELETE ON public.monitor__check
FOR EACH ROW EXECUTE FUNCTION public.sync_status();

CREATE OR REPLACE FUNCTION public.audit_configuration()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND (OLD.name, OLD.health_url) IS NOT DISTINCT FROM (NEW.name, NEW.health_url) THEN
        RETURN NULL;
    END IF;
    INSERT INTO public.audit_log
        (changed_by, action, application_id, old_name, new_name, old_health_url, new_health_url)
    VALUES (COALESCE(NULLIF(current_setting('role', true), 'none'), session_user::text),
        TG_OP, COALESCE(NEW.id, OLD.id), OLD.name, NEW.name, OLD.health_url, NEW.health_url);
    RETURN NULL;
END;
$$;

CREATE OR REPLACE TRIGGER configuration_audit
AFTER INSERT OR UPDATE OF name, health_url OR DELETE ON public.application__config
FOR EACH ROW EXECUTE FUNCTION public.audit_configuration();

CREATE OR REPLACE FUNCTION public.availability(p_app bigint, p_from timestamptz, p_to timestamptz)
RETURNS TABLE(total_ms bigint, downtime_ms bigint, uptime_percent double precision)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $$
BEGIN
    IF p_app IS NULL OR p_from IS NULL OR p_to IS NULL OR p_from >= p_to
       OR NOT isfinite(p_from) OR p_to > statement_timestamp()
       OR p_from <> date_trunc('milliseconds', p_from)
       OR p_to <> date_trunc('milliseconds', p_to) THEN
        RAISE EXCEPTION 'Invalid application or time range' USING ERRCODE = '22023';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.application__config WHERE id = p_app) THEN
        RAISE EXCEPTION 'Application not found' USING ERRCODE = 'P0002';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.monitor__check
                   WHERE application_id = p_app AND checked_at <= p_from) THEN
        RAISE EXCEPTION 'No observation at or before start' USING ERRCODE = 'P0001';
    END IF;
    total_ms := (extract(epoch FROM p_to - p_from) * 1000)::bigint;
    WITH observations AS (
        (SELECT id, p_from AS t, status FROM public.monitor__check
         WHERE application_id = p_app AND checked_at <= p_from
         ORDER BY checked_at DESC, id DESC LIMIT 1)
        UNION ALL
        SELECT id, checked_at, status FROM public.monitor__check
        WHERE application_id = p_app AND checked_at > p_from AND checked_at < p_to
    ), transitions AS (
        SELECT id, t, status, lag(status) OVER (ORDER BY t, id) AS previous
        FROM observations
    ), intervals AS (
        SELECT status, t, lead(t, 1, p_to) OVER (ORDER BY t, id) AS finish
        FROM transitions WHERE status IS DISTINCT FROM previous
    )
    SELECT COALESCE(sum(trunc(extract(epoch FROM finish - t) * 1000)), 0)::bigint
    INTO downtime_ms FROM intervals WHERE status = 'DOWN';
    uptime_percent := (total_ms - downtime_ms) * 100.0::double precision / total_ms;
    RETURN NEXT;
END;
$$;
