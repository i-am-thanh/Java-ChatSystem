-- TV2 additive migration. Apply ONLY to a backed-up approved database; tests use a separate local DB.
-- Does not inspect/relabel/modify legacy conversations or plaintext messages.
BEGIN;
SET LOCAL search_path = public, pg_catalog;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '60s';
CREATE TABLE IF NOT EXISTS e2ee_devices (
 user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
 device_id UUID NOT NULL UNIQUE, device JSONB NOT NULL
);
CREATE TABLE IF NOT EXISTS e2ee_groups (
 conversation_id BIGINT PRIMARY KEY REFERENCES conversations(id) ON DELETE CASCADE,
 group_id UUID NOT NULL UNIQUE, epoch BIGINT NOT NULL CHECK(epoch>0)
);
CREATE TABLE IF NOT EXISTS e2ee_epochs (
 group_id UUID NOT NULL REFERENCES e2ee_groups(group_id) ON DELETE CASCADE,
 epoch BIGINT NOT NULL CHECK(epoch>0), manifest JSONB NOT NULL,
 PRIMARY KEY(group_id,epoch)
);
CREATE TABLE IF NOT EXISTS e2ee_messages (
 message_id UUID PRIMARY KEY,
 group_id UUID NOT NULL REFERENCES e2ee_groups(group_id) ON DELETE CASCADE,
 epoch BIGINT NOT NULL, message_db_id BIGINT NOT NULL UNIQUE REFERENCES messages(id) ON DELETE CASCADE,
 cipher JSONB NOT NULL,
 FOREIGN KEY(group_id,epoch) REFERENCES e2ee_epochs(group_id,epoch)
);
-- Server-only tables: revoke inherited default grants before exposing the CREATE commit.
REVOKE ALL ON TABLE public.e2ee_devices, public.e2ee_groups, public.e2ee_epochs, public.e2ee_messages FROM PUBLIC;
ALTER TABLE public.e2ee_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.e2ee_groups ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.e2ee_epochs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.e2ee_messages ENABLE ROW LEVEL SECURITY;
DO $hardening$ DECLARE api_role text; BEGIN
 FOR api_role IN SELECT rolname FROM pg_catalog.pg_roles WHERE rolname IN ('anon','authenticated','service_role') LOOP
  EXECUTE format('REVOKE ALL ON TABLE public.e2ee_devices, public.e2ee_groups, public.e2ee_epochs, public.e2ee_messages FROM %I',api_role);
 END LOOP;
END $hardening$;
COMMIT;
