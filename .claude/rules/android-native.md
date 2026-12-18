# Android Native Rules
- Read current official Android documentation before changing foreground service or location permissions.
- Use the correct foreground-service type and notification disclosures for the target Android version.
- Handle permission denial/revocation, provider disabled, process death, service restart, battery restrictions, and location quality degradation.
- Use monotonic elapsed time for intervals where available.
- Keep service operations idempotent and session transitions explicit.
- Do not assume emulator behavior equals physical-device behavior.
- Never claim background tracking works until tested on a physical device with screen locked.
