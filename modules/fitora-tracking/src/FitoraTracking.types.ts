/**
 * FitoraTracking native contract — version 1.
 * Mirrored in Kotlin by com.fitora.tracking.contract.*. Field names and enum values are
 * asserted on both sides by contract tests. Any breaking change increments CONTRACT_VERSION.
 * See docs/API_CONTRACTS.md.
 */
export const CONTRACT_VERSION = 1;

export const SESSION_STATES = [
  'idle',
  'starting',
  'running',
  'paused',
  'tracking_degraded',
  'finishing',
  'completed',
  'recovering',
] as const;
export type SessionState = (typeof SESSION_STATES)[number];

export const GPS_QUALITIES = ['unknown', 'searching', 'good', 'fair', 'poor', 'unavailable'] as const;
export type GpsQuality = (typeof GPS_QUALITIES)[number];

export type Units = 'metric' | 'imperial';
export type RecoveryNotice = 'recovered' | 'reboot_gap' | 'permission_lost';

export const ERROR_CODES = [
  'PERMISSION_DENIED',
  'LOCATION_DISABLED',
  'PROVIDER_UNAVAILABLE',
  'FGS_START_FAILED',
  'PERSISTENCE_FAILED',
  'INVALID_TRANSITION',
  'NOT_FOUND',
  'RECOVERABLE_INTERRUPTION',
] as const;
export type TrackingErrorCode = (typeof ERROR_CODES)[number];

export interface SplitSnapshot {
  index: number;
  durationMs: number;
  paceSecPerKm: number | null;
}

export interface SessionSnapshot {
  contractVersion: number;
  state: SessionState;
  runId: string | null;
  startedAtMs: number | null;
  movingMs: number;
  elapsedMs: number;
  distanceM: number;
  currentPaceSecPerKm: number | null;
  averagePaceSecPerKm: number | null;
  gpsQuality: GpsQuality;
  lastAccuracyM: number | null;
  lastFixAgeMs: number | null;
  splitsCompleted: number;
  lastSplit: SplitSnapshot | null;
  splitUnitM: number;
  recoveryNotice: RecoveryNotice | null;
  updatedAtMs: number;
}

export type PermissionState = 'granted' | 'denied' | 'undetermined';

export interface TrackingEnvironment {
  locationPermission: PermissionState;
  notificationPermission: PermissionState;
  locationServicesEnabled: boolean;
  playServicesAvailable: boolean;
}

export interface Preferences {
  units: Units;
  voiceEnabled: boolean;
  milestonesEnabled: boolean;
  adaptiveCoachingEnabled: boolean;
  keepScreenOn: boolean;
  cloudBackupEnabled: boolean;
  cloudRouteSyncEnabled: boolean;
  updatedAtMs: number;
}

export type RunStatus = 'active' | 'paused' | 'completed' | 'interrupted';
export type SplitQuality = 'valid' | 'partial' | 'low_confidence';
export type SyncState = 'local_only' | 'queued' | 'synced' | 'needs_attention';

export interface RunSummary {
  id: string;
  status: RunStatus;
  startedAtMs: number;
  endedAtMs: number | null;
  distanceM: number;
  movingMs: number;
  elapsedMs: number;
  averagePaceSecPerKm: number | null;
  units: Units;
  splitUnitM: number;
  /** Tracking algorithm (filter/pace rules) the run was recorded with; see EngineConfig.ALGORITHM_VERSION. */
  algorithmVersion: number;
  lowQuality: boolean;
  syncState: SyncState;
}

export interface Split {
  index: number;
  distanceM: number;
  durationMs: number;
  paceSecPerKm: number | null;
  quality: SplitQuality;
}

/** Downsampled route point: [latitude, longitude, offset ms from start]. */
export type RoutePoint = [number, number, number];

export type CoachingEventType = 'milestone' | 'pace_drift' | 'gps_degraded' | 'gps_recovered';

export interface CoachingEvent {
  id: string;
  atMs: number;
  type: CoachingEventType;
  reasonCode: string;
  confidence: number;
  messageKey: string;
  delivered: boolean;
  suppressionReason: string | null;
}

export interface RunDetail {
  run: RunSummary;
  splits: Split[];
  route: RoutePoint[];
  coachingEvents: CoachingEvent[];
}

export interface StartOptions {
  units: Units;
  voiceEnabled: boolean;
  milestonesEnabled: boolean;
  adaptiveCoachingEnabled: boolean;
}

export type OutboxOp = 'upsert' | 'delete';

export interface OutboxItem {
  id: number;
  entity: 'run';
  entityId: string;
  op: OutboxOp;
  attempts: number;
  nextAttemptAtMs: number;
  lastError: string | null;
  state: 'pending' | 'parked';
  /** Present for `upsert`; null for `delete`. */
  detail: RunDetail | null;
}

export interface SplitEvent {
  runId: string;
  atMs: number;
  index: number;
  durationMs: number;
  paceSecPerKm: number | null;
}

export interface CoachingEventPayload {
  runId: string;
  atMs: number;
  type: CoachingEventType;
  reasonCode: string;
  messageKey: string;
  delivered: boolean;
  suppressionReason: string | null;
}

export interface TrackingErrorEvent {
  runId: string | null;
  atMs: number;
  code: TrackingErrorCode;
  message: string;
}

export type FitoraTrackingEvents = {
  onSnapshot: (snapshot: SessionSnapshot) => void;
  onSplit: (event: SplitEvent) => void;
  onCoaching: (event: CoachingEventPayload) => void;
  onTrackingError: (event: TrackingErrorEvent) => void;
};
