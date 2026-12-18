# Fitora — Security and Privacy

- Request location permissions only when needed and explain why.
- Use foreground-service disclosure and notification text that accurately describes active tracking.
- Collect the minimum location and profile data needed.
- Keep run history local by default in V1.
- Do not send live GPS coordinates to an LLM.
- Do not log precise coordinates, auth tokens, or personal identifiers in normal diagnostics.
- Provide deletion controls and ensure related samples/splits/events are deleted.
- Use secure platform storage for credentials if accounts are later introduced.
- Keep secrets in local environment files excluded from Git.
- Provide `.env.example` with non-secret placeholders only.
- Review current Android permission, foreground-service, background-location, and Play policy requirements before release.
- Treat any third-party map, analytics, crash reporting, and AI provider as a data processor requiring privacy review.
