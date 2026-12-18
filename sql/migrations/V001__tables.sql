ALTER TABLE public.access__role
    DROP CONSTRAINT IF EXISTS access__role_username_fkey,
    ADD CONSTRAINT access__role_username_fkey FOREIGN KEY (username)
        REFERENCES public.access__user(username) ON DELETE CASCADE ON UPDATE CASCADE;

ALTER TABLE public.monitor__check
    DROP CONSTRAINT IF EXISTS monitor__check_application_id_fkey,
    ADD CONSTRAINT monitor__check_application_id_fkey FOREIGN KEY (application_id)
        REFERENCES public.application__config(id) ON DELETE RESTRICT ON UPDATE RESTRICT;

ALTER TABLE public.application__config
    ADD COLUMN IF NOT EXISTS last_status varchar(4),
    ADD COLUMN IF NOT EXISTS last_checked_at timestamptz,
    DROP CONSTRAINT IF EXISTS application__state,
    DROP CONSTRAINT IF EXISTS application__name,
    DROP CONSTRAINT IF EXISTS application__address;

ALTER TABLE public.application__config
    ADD CONSTRAINT application__state CHECK (
        (last_status IS NULL) = (last_checked_at IS NULL)
        AND last_status IN ('UP', 'DOWN')
    ),
    ADD CONSTRAINT application__name CHECK (name ~ '[^[:space:]]'),
    ADD CONSTRAINT application__address CHECK (
        health_url ~ '^https?://([a-zA-Z0-9.-]+|\[[0-9a-fA-F:]+\])(:[0-9]{1,5})?/actuator/health$'
        AND COALESCE(substring(health_url FROM ':([0-9]{1,5})/actuator/health$')::integer, 80)
            BETWEEN 1 AND 65535
    );

CREATE TABLE IF NOT EXISTS public.audit_log (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    changed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    changed_by text NOT NULL,
    action text NOT NULL CHECK (action IN ('INSERT', 'UPDATE', 'DELETE')),
    application_id bigint NOT NULL,
    old_name varchar(100),
    new_name varchar(100),
    old_health_url varchar(2048),
    new_health_url varchar(2048)
);

CREATE TABLE IF NOT EXISTS public.backup_log (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    started_at timestamptz NOT NULL,
    status text NOT NULL,
    size_bytes bigint NOT NULL CHECK (size_bytes >= 0),
    duration_ms bigint NOT NULL CHECK (duration_ms >= 0),
    file_name text NOT NULL,
    detail text
);

UPDATE public.application__config AS app
SET (last_status, last_checked_at) = (
    SELECT c.status, c.checked_at FROM public.monitor__check AS c
    WHERE c.application_id = app.id
    ORDER BY c.checked_at DESC, c.id DESC LIMIT 1
)
WHERE app.last_checked_at IS NULL AND EXISTS (
    SELECT 1 FROM public.monitor__check AS c WHERE c.application_id = app.id
);
