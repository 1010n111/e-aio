DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'eaio_app') THEN
        CREATE ROLE eaio_app;
    END IF;
END $$;
