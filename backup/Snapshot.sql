BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
SET LOCAL TIME ZONE 'UTC';
SET LOCAL DateStyle TO 'ISO, YMD';
\if :archive
SELECT pg_export_snapshot() AS snap \gset
\setenv PM11_SNAPSHOT :snap
\! "%PM11_PG_BIN%\pg_dump.exe" --no-password --format=custom --lock-wait-timeout=3000 --snapshot=%PM11_SNAPSHOT% --file=%PM11_PART%
\if :SHELL_ERROR
\warn pg_dump exited with status :SHELL_EXIT_CODE
\quit
\endif
\endif
SELECT format(
    $sql$SELECT %L, count(*),
        encode(sha256(convert_to(coalesce(string_agg(to_jsonb(t)::text, E'\n'
        ORDER BY to_jsonb(t)::text COLLATE "C"), ''), 'UTF8')), 'hex')
        FROM public.%I AS t$sql$, tablename, tablename)
FROM pg_catalog.pg_tables
WHERE schemaname = 'public'
ORDER BY tablename COLLATE "C" \gexec
COMMIT;
