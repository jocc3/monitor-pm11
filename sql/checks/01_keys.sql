\set ON_ERROR_STOP on
BEGIN;
DO $$
DECLARE
    app bigint;
BEGIN
    INSERT INTO public.application__config(name,health_url)
    VALUES ('FK test','http://localhost:19101/actuator/health') RETURNING id INTO app;
    BEGIN
        INSERT INTO public.monitor__check(application_id,checked_at,status,reason,duration_ms)
        VALUES (-1,now(),'UP','OK',5);
        RAISE EXCEPTION 'Missing parent accepted';
    EXCEPTION WHEN foreign_key_violation THEN
        RAISE NOTICE 'Orphan check rejected, SQLSTATE %', SQLSTATE;
    END;
    INSERT INTO public.monitor__check(application_id,checked_at,status,reason,duration_ms)
    VALUES (app,now(),'UP','OK',5);
    BEGIN
        DELETE FROM public.application__config WHERE id=app;
        RAISE EXCEPTION 'Parent deleted';
    EXCEPTION WHEN restrict_violation OR foreign_key_violation THEN
        RAISE NOTICE 'Application deletion rejected, SQLSTATE %', SQLSTATE;
    END;
    BEGIN
        INSERT INTO public.access__role VALUES ('fk_test_user','ROLE_READER');
        RAISE EXCEPTION 'Orphan role accepted';
    EXCEPTION WHEN foreign_key_violation THEN
        RAISE NOTICE 'Orphan role rejected, SQLSTATE %', SQLSTATE;
    END;
    INSERT INTO public.access__user(username,password,enabled) VALUES ('fk_test_user','!',false);
    INSERT INTO public.access__role VALUES ('fk_test_user','ROLE_READER');
    UPDATE public.access__user SET username='fk_new' WHERE username='fk_test_user';
    IF NOT EXISTS (SELECT 1 FROM public.access__role WHERE username='fk_new') THEN
        RAISE EXCEPTION 'Rename failed';
    END IF;
    DELETE FROM public.access__user WHERE username='fk_new';
    IF EXISTS (SELECT 1 FROM public.access__role WHERE username='fk_new') THEN
        RAISE EXCEPTION 'Dependent role retained';
    END IF;
    RAISE NOTICE 'Role assignment follows user rename and deletion';
END;
$$;
ROLLBACK;
