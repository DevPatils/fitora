# Fitora — Coaching and AI Engineering

## Product principle
Coaching is a product behavior, not a chatbot loop. The live run loop must be deterministic, local, low-latency, and safe.

## Signal boundaries
Phone GPS can support route, distance, movement, and pace estimates. It cannot directly measure heart rate, hydration, oxygen saturation, perceived exertion, or physiological fatigue. Only use those signals when a supported sensor or user input supplies them, and label their source.

## V1 coaching policy
Hybrid model:
- Milestone announcements: kilometer split and relevant elapsed/distance milestones.
- Adaptive interventions: only when a sustained and meaningful pace trend or data-quality event warrants it.
- Silence: default when evidence is weak, stale, noisy, or repetitive.

A candidate pace comparison may use a smoothed recent 30–45 second window against a preceding baseline, but thresholds must be calibrated through field tests. Do not present a heuristic as a universal physiological standard.

## Event contract
Each coaching decision should include:
- event id and run id
- timestamp
- event type and reason code
- input window / feature summary (not necessarily raw GPS)
- confidence
- priority
- message key
- suppression/delivery decision
- cooldown metadata

## Guardrails
- Require sufficient valid samples and acceptable GPS quality.
- Suppress during pause, stale updates, poor accuracy, or low confidence.
- Apply cooldowns and avoid overlapping speech.
- Do not tell a runner to push through pain, dizziness, faintness, chest discomfort, or unusual breathlessness.
- Avoid diagnosis and claims about internal bodily state.
- Make voice coaching configurable and easy to disable.

## Personalization
Begin with transparent per-runner rolling baselines and historical trends. Explain how baselines update and prevent one anomalous run from distorting them. Add ML only after collecting consented, useful data and defining a measurable target.

## Generative AI
LLM use is optional and post-run only in later phases. Supply a compact structured summary, not unrestricted raw GPS. Require schema-constrained output. Validate numbers, units, and comparisons against source metrics. If the model cannot support a claim, omit it.

## Evaluation
Build a replay harness that feeds recorded/synthetic location sessions through the same coaching policy. Measure:
- False intervention rate.
- Missed useful interventions.
- Milestone correctness and exactly-once behavior.
- GPS degradation suppression.
- Decision latency.
- Audio interruption/cooldown behavior.
- Battery cost.
- Runner-rated usefulness and annoyance.

Keep representative scenarios: steady run, gradual slowdown, stop at traffic light, GPS multipath, tunnel/urban canyon, paused run, process restart, sparse samples, and inaccurate location jumps.
