# Fitora — Security and Privacy

## Device and permissions
- Request location permissions only when the runner taps Start, with a rationale first. Request `POST_NOTIFICATIONS` (Android 13+) so the tracking notification is visible; tracking still works if it is denied, and the app says so.
- No `ACCESS_BACKGROUND_LOCATION`: the `location` foreground service is started from a visible activity (ADR-003).
- Foreground-service notification text states that location is being recorded for the current run and offers Pause/Finish.

## Data minimization and storage
- Run history and raw samples stay on the device by default. Nothing leaves the device unless the runner signs in **and** enables sync.
- Route geometry is uploaded only with a separate, default-off `cloud_route_sync_enabled` preference; summaries/splits can sync without routes.
- Local deletion removes samples/splits/events and enqueues a cloud delete; "Delete all" does the same for every run.
- Do not log precise coordinates, auth tokens, emails, or personal identifiers. Logs use run ids and coarse error codes.

## Supabase (ADR-008)
- The app ships only `EXPO_PUBLIC_SUPABASE_URL` and the **publishable** key (`sb_publishable_…`). Supabase documents it as safe to expose; all protection comes from RLS.
- The secret / service-role key is never placed in the app, repo, `EXPO_PUBLIC_*` variables, CI logs, or docs. Supabase states it bypasses RLS.
- Legacy `anon`/`service_role` JWT keys are being deprecated by Supabase in early 2027 — use the new key types only.
- RLS on every exposed table, `to authenticated`, `(select auth.uid()) = user_id`, `anon` grants revoked, pgTAP tests for cross-user isolation.
- Auth sessions are persisted on device by the storage adapter chosen in ADR-008 (open item: AsyncStorage vs expo-sqlite localStorage vs secure storage); sign-out clears the session and stops sync, but keeps local runs.
- Account deletion (when accounts ship) must delete cloud rows and offer to keep or delete local data.
- No LLM receives live GPS. Any future summary uses structured, minimized metrics.

## Secrets
- `.env` and `.env.*` are git-ignored; `.env.example` holds placeholders only.
- Never commit keystores (`*.jks`, `*.keystore`).

## Before release
Review current Android permission, foreground-service (Play FGS declaration + video), Play data-safety form (cloud route storage), privacy policy, and third-party processors (Supabase, any map/crash provider).
