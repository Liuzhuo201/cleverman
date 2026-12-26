# RP-01 · Model-selected checkpoints

**Question.** Can the model repair late failures faster when it can choose an earlier point to retry? Measure whether those repairs still work from spawn.

## First experiment

Use a development ridge where the policy reaches the last turn. Offer checkpoints before the turn and after first sighting. Let the model inspect the available checkpoints, choose one or restart, revise its code and request a practice run. Compare against restarting every attempt from spawn.

## TODO

- [ ] Define a checkpoint at tick `t` as the state after action `t-1`, before the policy chooses action `t`. Include tick zero. Capture only states actually reached in this trial's development or practice episodes.
- [ ] Prototype a model-facing list and selection interface. Show the opaque ID, source attempt, elapsed ticks, remaining budget, public event label and short observation summary. Reject IDs from other trials and holdouts.
- [ ] First implement a correctness reference by restoring the initial world and replaying the recorded applied actions to tick `t`. Check the resulting player and world state against the trace. Record replay cost. This still simulates the prefix.
- [ ] Investigate fast state restoration. Include inventory, pose, velocity, health, input state, world edits, entities, scheduled updates, clocks and relevant randomness. The existing block snapshot and [playback cube](../docs/playback.md) alone cannot restore a running server.
- [ ] Specify policy memory. For unchanged code, compare reconstructed decisions against an uninterrupted run. For revised code, test a fresh policy warmed up on recorded observations with its outputs ignored. Label these branches as practice because the revised policy may have taken a different route.
- [ ] Preserve the original elapsed ticks and log parentage. Keep branch traces separate. Require a clean full run for official selection and scoring.

## Acceptance checks

1. A deterministic policy resumed immediately before a jump, in midair and before mining reproduces the uninterrupted outcome. Divergence invalidates the restore and produces diagnostics.
2. A second branch starts from the same clean checkpoint after the first changes the world. Retries cannot reset the official timer or combine scores from different policies.
3. A model can choose an earlier checkpoint after several retries, inspect the result and still submit a full policy from spawn.

**Decision to make.** Is the time saved by native snapshots worth the additional state and compatibility checks? Compare restore latency, total simulated ticks, memory, disk use and failures against prefix replay.

[Back to the research backlog](README.md)
