# Backend Rules (Supabase — ADR-008)
- Supabase (PostgreSQL, Auth, RLS) is the approved cloud backend. Do not add FastAPI or another server without a new ADR.
- Schema changes only through versioned SQL migrations in `supabase/migrations/` (`supabase migration new <name>`). Never change a remote database by hand.
- Enable RLS on every table in an exposed schema. Name the role (`to authenticated`), write one policy per operation, use `(select auth.uid()) = user_id`, and index every policy column. Never add `or auth.uid() is null` branches.
- Revoke default grants from `anon` for user-data tables; grant only what the app needs to `authenticated`.
- Every RLS policy ships with pgTAP tests (`supabase/tests/*_rls_test.sql`) proving both allowed and denied access across two users. Never prove an allowed write with `lives_ok` alone.
- Mobile code uses only the publishable key. The secret/service-role key never appears in the app bundle, repo, logs, or `EXPO_PUBLIC_*` vars.
- Writes from the app are idempotent: client-generated UUID primary keys, upsert/`on conflict do nothing`, and server-side validation constraints.
- Never log secrets, tokens, or precise route coordinates. Route geometry is uploaded only for signed-in users who enabled cloud sync.
- Do not create projects, credentials, or push migrations to a remote project without explicit owner approval.
