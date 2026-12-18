-- pgTAP: RLS isolation and integrity for the Fitora cloud schema.
-- Run with `supabase test db` (needs the Supabase CLI and Docker). NOT YET EXECUTED.
begin;
select plan(18);

-- two users (the auth trigger creates their profiles/preferences)
insert into auth.users (id, email) values
  ('00000000-0000-4000-8000-00000000000a', 'a@example.test'),
  ('00000000-0000-4000-8000-00000000000b', 'b@example.test');

select ok((select relrowsecurity from pg_class where oid = 'public.activities'::regclass), 'RLS on activities');
select ok((select relrowsecurity from pg_class where oid = 'public.activity_splits'::regclass), 'RLS on activity_splits');
select ok((select relrowsecurity from pg_class where oid = 'public.activity_routes'::regclass), 'RLS on activity_routes');
select ok((select relrowsecurity from pg_class where oid = 'public.profiles'::regclass), 'RLS on profiles');
select ok((select relrowsecurity from pg_class where oid = 'public.user_preferences'::regclass), 'RLS on user_preferences');
select ok((select relrowsecurity from pg_class where oid = 'public.deleted_activities'::regclass), 'RLS on deleted_activities');

-- act as user A
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-4000-8000-00000000000a","role":"authenticated"}', true);

select lives_ok($$
  insert into public.activities (id, started_at, ended_at, distance_m, moving_ms, elapsed_ms, avg_pace_s_per_km,
    units, split_unit_m, algorithm_version, low_quality, client_schema_version)
  values ('10000000-0000-4000-8000-000000000001', now() - interval '30 minutes', now(), 5012.5, 1700000, 1800000, 339.2,
    'metric', 1000, 1, false, 1)
$$, 'A can insert own activity');

select lives_ok($$
  insert into public.activity_splits (activity_id, split_index, distance_m, duration_ms, pace_s_per_km, quality)
  values ('10000000-0000-4000-8000-000000000001', 1, 1000, 339000, 339, 'valid')
$$, 'A can insert own split');

select is((select count(*) from public.profiles)::int, 1, 'A sees only own profile');

select throws_ok($$
  update public.activities set distance_m = 1 where id = '10000000-0000-4000-8000-000000000001'
$$, '42501', null, 'activities are immutable (no update privilege)');

-- act as user B
select set_config('request.jwt.claims', '{"sub":"00000000-0000-4000-8000-00000000000b","role":"authenticated"}', true);

select is((select count(*) from public.activities)::int, 0, 'B cannot read A''s activities');
select is((select count(*) from public.activity_splits)::int, 0, 'B cannot read A''s splits');

select throws_ok($$
  insert into public.activities (id, user_id, started_at, ended_at, distance_m, moving_ms, elapsed_ms,
    units, split_unit_m, algorithm_version, client_schema_version)
  values ('10000000-0000-4000-8000-000000000002', '00000000-0000-4000-8000-00000000000a', now(), now(), 1, 1, 1,
    'metric', 1000, 1, 1)
$$, '42501', null, 'B cannot insert rows owned by A');

select lives_ok($$ select public.delete_activity('10000000-0000-4000-8000-000000000001') $$,
  'B deleting A''s activity is a no-op, not an error');

-- back to A: delete creates a tombstone and blocks re-upload
select set_config('request.jwt.claims', '{"sub":"00000000-0000-4000-8000-00000000000a","role":"authenticated"}', true);
select is((select count(*) from public.activities)::int, 1, 'A''s activity survived B''s delete attempt');

select public.delete_activity('10000000-0000-4000-8000-000000000001');
select is((select count(*) from public.activity_splits)::int, 0, 'delete cascades to splits');

select throws_ok($$
  insert into public.activities (id, started_at, ended_at, distance_m, moving_ms, elapsed_ms,
    units, split_unit_m, algorithm_version, client_schema_version)
  values ('10000000-0000-4000-8000-000000000001', now(), now(), 1, 1, 1, 'metric', 1000, 1, 1)
$$, 'P0001', 'activity_deleted', 'a deleted activity cannot be re-uploaded');

-- B's earlier no-op delete left a tombstone only in B's namespace
select set_config('request.jwt.claims', '{"sub":"00000000-0000-4000-8000-00000000000b","role":"authenticated"}', true);
select is((select count(*) from public.deleted_activities)::int, 1, 'tombstones are per user');

select * from finish();
rollback;
