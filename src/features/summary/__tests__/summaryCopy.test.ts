import { deleteRunMessage } from '../summaryCopy';

describe('deleteRunMessage', () => {
  it('only mentions the backup when the run was ever queued or backed up', () => {
    expect(deleteRunMessage('local_only')).not.toMatch(/backup/);
    for (const s of ['queued', 'synced', 'needs_attention'] as const) {
      expect(deleteRunMessage(s)).toMatch(/from your backup/);
    }
  });
});
