# Backlog

## Garmin scale (Index) import — requested 24 Dec — DONE in v1.61 (28 Dec)
- Garmin Connect writes the Index scale's weight, body fat %, muscle mass and bone mass to Health Connect (WeightRecord, BodyFatRecord, LeanBodyMassRecord, BoneMassRecord).
- Today: `readHealth()` already reads the latest WeightRecord (7 days) into `healthWeight`; the Sunday check-in offers it.
- To do: read the full weight history (daily, with body fat) and use it as the bodyweight series on Progress (replacing manual Sunday entries when present); show the 7-day trend and ETA to target on Today; use body fat for the lean-mass line; permissions READ_BODY_FAT, READ_LEAN_BODY_MASS; harness seed with a weight series; web app: CSV import of the Garmin weight export as the fallback.
