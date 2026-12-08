\getenv audit_password GRAFANA_AUDIT_DB_PASSWORD

BEGIN;

CREATE OR REPLACE VIEW public.grafana_audit_events AS
SELECT id, occurred_at, table_name, record_id, operation, actor_id, is_system,
       old_values, new_values
FROM public.audit_log;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'bethel_grafana_audit') THEN
        CREATE ROLE bethel_grafana_audit;
    END IF;
END;
$$;

ALTER ROLE bethel_grafana_audit WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE
    NOINHERIT NOREPLICATION NOBYPASSRLS PASSWORD :'audit_password';
ALTER ROLE bethel_grafana_audit SET default_transaction_read_only = on;
ALTER ROLE bethel_grafana_audit SET statement_timeout = '5s';

GRANT USAGE ON SCHEMA public TO bethel_grafana_audit;
REVOKE ALL ON public.grafana_audit_events FROM PUBLIC, bethel_grafana_audit;
GRANT SELECT ON public.grafana_audit_events TO bethel_grafana_audit;

COMMIT;
