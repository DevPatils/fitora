import { ERROR_CODES, type TrackingErrorCode } from '@fitora/tracking';

export type AppErrorCode = TrackingErrorCode | 'NATIVE_UNAVAILABLE' | 'NETWORK' | 'AUTH' | 'UNKNOWN';

export class AppError extends Error {
  constructor(
    readonly code: AppErrorCode,
    message: string,
    override readonly cause?: unknown,
  ) {
    super(message);
    this.name = 'AppError';
  }
}

const KNOWN = new Set<string>(ERROR_CODES);

/** Maps a rejection from the native module (Expo CodedError has `.code`) to an AppError. */
export function toAppError(err: unknown): AppError {
  if (err instanceof AppError) return err;
  const code = typeof err === 'object' && err && 'code' in err ? String((err as { code: unknown }).code) : '';
  const message = err instanceof Error ? err.message : String(err);
  if (KNOWN.has(code)) return new AppError(code as TrackingErrorCode, message, err);
  return new AppError('UNKNOWN', message, err);
}

/** Calm, runner-facing copy for each error. Never blames the runner. */
export function errorCopy(code: AppErrorCode): { title: string; body: string } {
  switch (code) {
    case 'PERMISSION_DENIED':
      return { title: 'Location is off for Fitora', body: 'Allow location so Fitora can measure your run. You can change this in Android settings.' };
    case 'LOCATION_DISABLED':
      return { title: 'Location services are off', body: 'Turn on location in your quick settings, then start again.' };
    case 'PROVIDER_UNAVAILABLE':
      return { title: 'Location provider unavailable', body: 'This device could not provide GPS updates. Try again in an open area.' };
    case 'FGS_START_FAILED':
      return { title: 'Tracking could not start', body: 'Android blocked the tracking service. Open Fitora and tap Start again.' };
    case 'PERSISTENCE_FAILED':
      return { title: 'Could not save run data', body: 'Your phone may be low on storage. Free some space and try again.' };
    case 'INVALID_TRANSITION':
      return { title: 'That action is not available right now', body: 'The run state changed. The screen has been refreshed.' };
    case 'NOT_FOUND':
      return { title: 'Run not found', body: 'This run may have been deleted.' };
    case 'RECOVERABLE_INTERRUPTION':
      return { title: 'Tracking was interrupted', body: 'Fitora recovered your run. Review it before continuing.' };
    case 'NATIVE_UNAVAILABLE':
      return { title: 'Tracking needs the Fitora build', body: 'GPS tracking only works in the Fitora development or release build, not Expo Go.' };
    case 'NETWORK':
      return { title: 'Offline', body: 'Your runs are safe on this phone and will back up when you are online.' };
    case 'AUTH':
      return { title: 'Signed out', body: 'Sign in again to resume backups. Your runs stay on this phone.' };
    default:
      return { title: 'Something went wrong', body: 'Please try again.' };
  }
}
