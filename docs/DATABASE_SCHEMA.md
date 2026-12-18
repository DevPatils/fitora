# Fitora — Local Data Model (Proposed)

Choose one authoritative persistence implementation after a small technical spike. The following is a logical schema, not a mandate to duplicate tables in multiple databases.

## Run
- id: UUID
- startedAtUtc
- endedAtUtc nullable while active
- status: active | paused | completed | interrupted
- distanceMeters
- movingDurationMs
- elapsedDurationMs
- averagePaceSecondsPerKm nullable
- unitsPreferenceSnapshot
- schemaVersion
- createdAt / updatedAt

## LocationSample
- id
- runId
- timestampUtc
- elapsedRealtimeNanos where available
- latitude
- longitude
- horizontalAccuracyMeters
- altitudeMeters nullable
- speedMetersPerSecond nullable
- provider/source metadata nullable
- acceptedForMetrics boolean
- rejectionReason nullable

## Split
- id
- runId
- splitIndex
- distanceMeters
- durationMs
- paceSecondsPerKm nullable
- quality: valid | partial | low_confidence

## CoachingEvent
- id
- runId
- timestamp
- eventType
- reasonCode
- confidence
- messageKey
- delivered boolean
- suppressionReason nullable

## RunnerProfile (local V1)
- id (single local profile initially)
- units
- voiceEnabled
- milestoneAnnouncementsEnabled
- adaptiveCoachingEnabled
- preferredCoachingFrequency
- baselineVersion / baseline data as justified

## Data rules
- Use foreign keys and indexes deliberately.
- Persist active-session recovery state transactionally.
- Migrations must be versioned and tested.
- Deleting a run deletes its associated samples, splits, and coaching events.
- Do not store derived values without documenting their calculation and version.
- Avoid storing sensitive data that does not support a defined feature.
