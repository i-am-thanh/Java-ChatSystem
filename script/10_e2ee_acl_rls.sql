-- TV2: repair server-only privileges on a database where 08/09 already exist.
-- Review/backup first. No data changes, no policies granting API access, no seed.
-- Run as table owner/approved migration role. Server currently connects as owner/BYPASSRLS.
-- A different server role needs explicitly reviewed grants/policies; do not grant API roles.
BEGIN;
SET LOCAL search_path = public, pg_catalog;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '60s';
REVOKE ALL ON TABLE public.e2ee_devices, public.e2ee_groups, public.e2ee_epochs,
 public.e2ee_messages, public.e2ee_leave_requests FROM PUBLIC;
ALTER TABLE public.e2ee_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.e2ee_groups ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.e2ee_epochs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.e2ee_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.e2ee_leave_requests ENABLE ROW LEVEL SECURITY;
DO $hardening$ DECLARE api_role text; BEGIN
 FOR api_role IN SELECT rolname FROM pg_catalog.pg_roles
   WHERE rolname IN ('anon','authenticated','service_role') LOOP
  EXECUTE format('REVOKE ALL ON TABLE public.e2ee_devices, public.e2ee_groups, public.e2ee_epochs, public.e2ee_messages, public.e2ee_leave_requests FROM %I',api_role);
 END LOOP;
END $hardening$;
COMMIT;
