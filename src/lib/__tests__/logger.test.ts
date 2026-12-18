import { createLogger, redact, setLogSink } from '../logger';

describe('logger privacy', () => {
  it('redacts coordinates, routes and tokens, including nested', () => {
    expect(
      redact({ runId: 'r1', lat: 51.5, lng: -0.1, route: [[1, 2]], session: { access_token: 'abc', userId: 'u' }, samples: [1, 2, 3] }),
    ).toEqual({ runId: 'r1', lat: '[redacted]', lng: '[redacted]', route: '[redacted]', session: { access_token: '[redacted]', userId: 'u' }, samples: '[array:3]' });
  });

  it('applies redaction before reaching the sink', () => {
    const sink = jest.fn();
    setLogSink(sink);
    createLogger('t').info('hello', { latitude: 1, code: 'X' });
    expect(sink).toHaveBeenCalledWith('info', 't', 'hello', { latitude: '[redacted]', code: 'X' });
  });
});
