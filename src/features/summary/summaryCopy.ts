import type { SyncState } from '@fitora/tracking';

export const SYNC_COPY: Record<SyncState, string> = {
  local_only: 'Saved on this phone',
  queued: 'Saved on this phone · backup queued',
  synced: 'Saved on this phone · backed up',
  needs_attention: 'Saved on this phone · backup needs attention (see Settings)',
};

/**
 * Delete confirmation. Mentions the backup only when native will queue a cloud delete, i.e. the
 * run was ever queued or synced (RunRepository.deleteRun); a local-only run never left the phone.
 */
export function deleteRunMessage(syncState: SyncState): string {
  return syncState === 'local_only'
    ? 'It will be removed from this phone. This cannot be undone.'
    : 'It will be removed from this phone and from your backup. This cannot be undone.';
}
