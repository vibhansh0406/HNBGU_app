-- Test-only fixture: historical schema.sql lacks the hosted legacy table.
-- The production table uses UUID keys referencing notices and students;
-- the snapshot's notices.id is text and students is absent, so this fixture
-- deliberately omits those FKs. A hosted staging replay remains mandatory.
CREATE TABLE IF NOT EXISTS public.notice_reads (
  notice_id uuid NOT NULL,
  user_id uuid NOT NULL,
  read_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (notice_id, user_id)
);
ALTER TABLE public.notice_reads ENABLE ROW LEVEL SECURITY;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.notice_reads TO authenticated;
CREATE POLICY notice_reads_fixture_own ON public.notice_reads TO authenticated
  USING (user_id = (SELECT auth.uid())) WITH CHECK (user_id = (SELECT auth.uid()));
