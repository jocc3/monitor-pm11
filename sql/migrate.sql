\set ON_ERROR_STOP on
BEGIN;
SET LOCAL search_path = public, pg_catalog;
SELECT pg_advisory_xact_lock(110026);
SELECT to_regclass('public.application__config') IS NULL AS initial_install \gset
\if :initial_install
\ir ../src/main/resources/sql/schema.sql
\endif
\ir migrations/V001__tables.sql
\ir migrations/V002__monitoring.sql
\ir migrations/V003__permissions.sql
COMMIT;
