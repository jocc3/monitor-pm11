\set ON_ERROR_STOP on
BEGIN;
CREATE TEMP TABLE config_copy ON COMMIT DROP AS
SELECT id, name, health_url FROM public.application__config;
CREATE TEMP TABLE history_copy ON COMMIT DROP AS
SELECT id, application_id, checked_at, status FROM public.monitor__check;

ALTER TABLE config_copy
    ADD COLUMN reference_no integer,
    ADD COLUMN last_result varchar(4);
ALTER TABLE config_copy ALTER COLUMN reference_no TYPE bigint;
UPDATE config_copy SET reference_no=id;
ALTER TABLE config_copy
    ALTER COLUMN reference_no SET NOT NULL,
    ADD CONSTRAINT config_reference_unique UNIQUE (reference_no),
    ADD CONSTRAINT config_reference_positive CHECK (reference_no > 0);

SELECT column_name, data_type, is_nullable
FROM information_schema.columns
WHERE table_schema = pg_my_temp_schema()::regnamespace::text
  AND table_name='config_copy' AND column_name='reference_no';
SELECT conname, pg_get_constraintdef(oid) AS definition
FROM pg_constraint WHERE conrelid='pg_temp.config_copy'::regclass
  AND contype IN ('u','c') ORDER BY conname;

UPDATE config_copy AS app SET last_result=recent.status
FROM (
    SELECT DISTINCT ON (application_id) application_id, status
    FROM history_copy
    ORDER BY application_id, checked_at DESC, id DESC
) AS recent
WHERE app.id=recent.application_id
RETURNING app.id, app.name, app.last_result;
DELETE FROM history_copy AS h USING config_copy AS app
WHERE h.application_id=app.id AND h.checked_at < (
    SELECT max(c.checked_at) FROM history_copy AS c WHERE c.application_id=app.id
);
SELECT count(*) AS retained_checks FROM history_copy;
ALTER TABLE config_copy DROP COLUMN reference_no;
ROLLBACK;
