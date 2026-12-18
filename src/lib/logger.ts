/**
 * Minimal structured logger. Privacy rule (SECURITY_AND_PRIVACY.md): never log coordinates,
 * tokens, or emails. `redact` strips known sensitive keys before anything is printed.
 */
type Level = 'debug' | 'info' | 'warn' | 'error';
type Fields = Record<string, unknown>;

const SENSITIVE_KEYS = /^(lat|lng|lon|latitude|longitude|route|points|token|access_token|refresh_token|password|email|apikey|key)$/i;

export function redact(fields: Fields | undefined, depth = 0): Fields | undefined {
  if (!fields || depth > 3) return fields;
  const out: Fields = {};
  for (const [k, v] of Object.entries(fields)) {
    if (SENSITIVE_KEYS.test(k)) out[k] = '[redacted]';
    else if (v && typeof v === 'object' && !Array.isArray(v)) out[k] = redact(v as Fields, depth + 1);
    else if (Array.isArray(v)) out[k] = `[array:${v.length}]`;
    else out[k] = v;
  }
  return out;
}

export type LogSink = (level: Level, scope: string, message: string, fields?: Fields) => void;

const consoleSink: LogSink = (level, scope, message, fields) => {
  if (!__DEV__ && level === 'debug') return;
  const line = `[${scope}] ${message}`;
  const fn = level === 'error' ? console.error : level === 'warn' ? console.warn : console.log;
  if (fields) fn(line, fields);
  else fn(line);
};

let sink: LogSink = consoleSink;
export function setLogSink(next: LogSink): void {
  sink = next;
}

export function createLogger(scope: string) {
  const emit = (level: Level) => (message: string, fields?: Fields) => sink(level, scope, message, redact(fields));
  return { debug: emit('debug'), info: emit('info'), warn: emit('warn'), error: emit('error') };
}
