-- Additive TV2 migration. No legacy conversion; apply only after review/backup.
BEGIN;
SET LOCAL search_path = public, pg_catalog;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '60s';
CREATE TABLE IF NOT EXISTS e2ee_leave_requests (
 group_id UUID NOT NULL REFERENCES e2ee_groups(group_id) ON DELETE CASCADE,
 leaving_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 approver_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 epoch BIGINT NOT NULL CHECK(epoch>0),
 PRIMARY KEY(group_id,leaving_id), CHECK(leaving_id<>approver_id)
);
-- Server-only tables: revoke inherited default grants before exposing the CREATE commit.
REVOKE ALL ON TABLE public.e2ee_leave_requests FROM PUBLIC;
ALTER TABLE public.e2ee_leave_requests ENABLE ROW LEVEL SECURITY;
DO $hardening$ DECLARE api_role text; BEGIN
 FOR api_role IN SELECT rolname FROM pg_catalog.pg_roles WHERE rolname IN ('anon','authenticated','service_role') LOOP
  EXECUTE format('REVOKE ALL ON TABLE public.e2ee_leave_requests FROM %I',api_role);
 END LOOP;
END $hardening$;
COMMIT;
