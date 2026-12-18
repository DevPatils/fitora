-- Fitora cloud schema v1 (ADR-008, docs/DATABASE_SCHEMA.md "Cloud schema").
-- The cloud is a replica of completed runs; the device's SQLite is authoritative.
-- Every table: RLS on, policies `to authenticated` with `(select auth.uid())`, anon revoked.
-- STATUS: written 2026-12-18, NOT YET EXECUTED (Supabase CLI + Docker unavailable on the dev
-- machine). Run `supabase db reset` and `supabase test db` before relying on it.

-- ---------------------------------------------------------------------------------------
-- helpers
-- ---------------------------------------------------------------------------------------
create or replace function public.set_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.updated_at := now();
  return new;
end;
$$;

-- ---------------------------------------------------------------------------------------
-- profiles
-- ---------------------------------------------------------------------------------------
create table public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  display_name text check (display_name is null or char_length(display_name) <= 80),
  units text not null default 'metric' check (units in ('metric', 'imperial')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
alter table public.profiles enable row level security;

create policy "profiles: owner can read" on public.profiles
  for select to authenticated using ((select auth.uid()) = id);
create policy "profiles: owner can insert" on public.profiles
  for insert to authenticated with check ((select auth.uid()) = id);
create policy "profiles: owner can update" on public.profiles
  for update to authenticated using ((select auth.uid()) = id) with check ((select auth.uid()) = id);

create trigger profiles_updated_at before update on public.profiles
  for each row execute function public.set_updated_at();

-- ---------------------------------------------------------------------------------------
-- user_preferences (last writer wins on client-supplied updated_at)
-- ---------------------------------------------------------------------------------------
create table public.user_preferences (
  user_id uuid primary key references auth.users (id) on delete cascade,
  voice_enabled boolean not null default true,
  milestones_enabled boolean not null default true,
  adaptive_coaching_enabled boolean not null default true,
  cloud_route_sync_enabled boolean not null default false,
  updated_at timestamptz not null default now()
);
alter table public.user_preferences enable row level security;

create policy "preferences: owner can read" on public.user_preferences
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "preferences: owner can insert" on public.user_preferences
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "preferences: owner can update" on public.user_preferences
  for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);

create or replace function public.preferences_last_writer_wins()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if new.updated_at < old.updated_at then
    return null; -- stale write from another device: keep the newer row
  end if;
  return new;
end;
$$;

create trigger user_preferences_lww before update on public.user_preferences
  for each row execute function public.preferences_last_writer_wins();

-- ---------------------------------------------------------------------------------------
-- activities (insert-once; id is the device-generated run UUID = idempotency key)
-- ---------------------------------------------------------------------------------------
create table public.activities (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  started_at timestamptz not null,
  ended_at timestamptz not null,
  distance_m double precision not null check (distance_m >= 0 and distance_m < 1000000),
  moving_ms bigint not null check (moving_ms >= 0),
  elapsed_ms bigint not null check (elapsed_ms >= 0),
  avg_pace_s_per_km double precision check (avg_pace_s_per_km is null or avg_pace_s_per_km > 0),
  units text not null check (units in ('metric', 'imperial')),
  split_unit_m double precision not null check (split_unit_m in (1000, 1609.344)),
  algorithm_version integer not null check (algorithm_version >= 1),
  low_quality boolean not null default false,
  client_schema_version integer not null check (client_schema_version >= 1),
  created_at timestamptz not null default now(),
  constraint activities_time_order check (ended_at >= started_at),
  constraint activities_id_user_unique unique (id, user_id)
);
create index activities_user_started_idx on public.activities (user_id, started_at desc);
alter table public.activities enable row level security;

create policy "activities: owner can read" on public.activities
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "activities: owner can insert" on public.activities
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "activities: owner can delete" on public.activities
  for delete to authenticated using ((select auth.uid()) = user_id);
-- no update policy: completed activities are immutable in V1

-- ---------------------------------------------------------------------------------------
-- activity_splits (composite FK keeps user_id consistent with the parent activity)
-- ---------------------------------------------------------------------------------------
create table public.activity_splits (
  activity_id uuid not null,
  split_index integer not null check (split_index >= 1),
  user_id uuid not null default auth.uid(),
  distance_m double precision not null check (distance_m > 0),
  duration_ms bigint not null check (duration_ms >= 0),
  pace_s_per_km double precision check (pace_s_per_km is null or pace_s_per_km > 0),
  quality text not null check (quality in ('valid', 'partial', 'low_confidence')),
  primary key (activity_id, split_index),
  foreign key (activity_id, user_id) references public.activities (id, user_id) on delete cascade
);
create index activity_splits_user_idx on public.activity_splits (user_id);
alter table public.activity_splits enable row level security;

create policy "splits: owner can read" on public.activity_splits
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "splits: owner can insert" on public.activity_splits
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "splits: owner can delete" on public.activity_splits
  for delete to authenticated using ((select auth.uid()) = user_id);

-- ---------------------------------------------------------------------------------------
-- activity_routes (only written when the runner enables route sync)
-- ---------------------------------------------------------------------------------------
create table public.activity_routes (
  activity_id uuid primary key,
  user_id uuid not null default auth.uid(),
  points jsonb not null check (jsonb_typeof(points) = 'array' and jsonb_array_length(points) <= 2000),
  created_at timestamptz not null default now(),
  foreign key (activity_id, user_id) references public.activities (id, user_id) on delete cascade
);
create index activity_routes_user_idx on public.activity_routes (user_id);
alter table public.activity_routes enable row level security;

create policy "routes: owner can read" on public.activity_routes
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "routes: owner can insert" on public.activity_routes
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "routes: owner can delete" on public.activity_routes
  for delete to authenticated using ((select auth.uid()) = user_id);

-- ---------------------------------------------------------------------------------------
-- deleted_activities (tombstones: a deleted run can never be resurrected by a stale upload)
-- ---------------------------------------------------------------------------------------
-- Keyed per user so one account can never block another account's ids.
create table public.deleted_activities (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  activity_id uuid not null,
  deleted_at timestamptz not null default now(),
  primary key (user_id, activity_id)
);
alter table public.deleted_activities enable row level security;

create policy "tombstones: owner can read" on public.deleted_activities
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "tombstones: owner can insert" on public.deleted_activities
  for insert to authenticated with check ((select auth.uid()) = user_id);

create or replace function public.reject_deleted_activity()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if exists (
    select 1 from public.deleted_activities d where d.user_id = new.user_id and d.activity_id = new.id
  ) then
    raise exception 'activity_deleted' using errcode = 'P0001', hint = 'This run was deleted and cannot be uploaded again.';
  end if;
  return new;
end;
$$;

create trigger activities_reject_deleted before insert on public.activities
  for each row execute function public.reject_deleted_activity();

-- Atomic, idempotent delete used by the sync worker. Runs with the caller's privileges (RLS).
create or replace function public.delete_activity(p_activity_id uuid)
returns void
language plpgsql
security invoker
set search_path = ''
as $$
declare
  uid uuid := (select auth.uid());
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = '28000';
  end if;
  insert into public.deleted_activities (activity_id, user_id)
    values (p_activity_id, uid)
    on conflict (user_id, activity_id) do nothing;
  delete from public.activities where id = p_activity_id and user_id = uid;
end;
$$;

-- ---------------------------------------------------------------------------------------
-- new-user bootstrap (documented Supabase pattern; definer function, empty search_path)
-- ---------------------------------------------------------------------------------------
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.profiles (id) values (new.id) on conflict (id) do nothing;
  insert into public.user_preferences (user_id) values (new.id) on conflict (user_id) do nothing;
  return new;
end;
$$;

create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

-- ---------------------------------------------------------------------------------------
-- privileges: nothing for anon; least privilege for authenticated
-- ---------------------------------------------------------------------------------------
revoke all on table public.profiles, public.user_preferences, public.activities,
  public.activity_splits, public.activity_routes, public.deleted_activities from anon;
revoke all on table public.profiles, public.user_preferences, public.activities,
  public.activity_splits, public.activity_routes, public.deleted_activities from authenticated;

grant select, insert, update on table public.profiles to authenticated;
grant select, insert, update on table public.user_preferences to authenticated;
grant select, insert, delete on table public.activities to authenticated;
grant select, insert, delete on table public.activity_splits to authenticated;
grant select, insert, delete on table public.activity_routes to authenticated;
grant select, insert on table public.deleted_activities to authenticated;

revoke execute on function public.delete_activity(uuid) from public, anon;
grant execute on function public.delete_activity(uuid) to authenticated;
revoke execute on function public.handle_new_user() from public, anon, authenticated;
