# RP-02 · Staged scoring and progress feedback

**Question.** Can partial credit distinguish meaningful progress among policies that all score zero today, while keeping completion the strongest outcome?

## First experiment

Build an offline evaluator for [Find the Red Wool](../tasks/find_red_wool/README.md). Compare the current score with two candidates using the same traces. Preserve the original results. Mark any metric requiring missing world state as unavailable.

| Candidate | Definition to prototype | Failure to test |
| --- | --- | --- |
| Milestones | Report first sighting, safe approach within interaction reach, valid aim, and confirmed break | A lucky glimpse or repeated aiming earns too much credit |
| Traversable distance | Measure remaining legal path length to a supported position from which the player can break the wool | A player directly below the summit appears close through solid rock |

One illustrative milestone scale is 10 for a sighting, 35 for a supported approach with line of sight, 50 for a valid crosshair hit from safe footing, and `60 + 40 * (1 - t / limit)` for a timely break. Use the highest qualifying stage once. A valid break always wins even when a sensor missed an earlier stage. These weights are provisional.

## TODO

- [ ] Specify each stage using observable server evidence. Record the first qualifying tick, best stage, final stage and termination reason separately. Define support and interaction range against Minecraft collision geometry.
- [ ] Compare best progress with progress retained at termination. Decide how much credit survives a fatal fall, timeout, deliberate stop or invalid policy. Include a policy that waits after one sighting.
- [ ] For distance scoring, define legal moves, one-way drops, jump feasibility and unreachable areas. Start with a static map and validate selected paths in Minecraft. Never award progress for crossing a wall or falling past the goal.
- [ ] Keep route calculations evaluator-private. Compare feedback with stage labels only against feedback with numeric progress. Check whether repeated probes reveal hidden target coordinates.
- [ ] Separate the effect of giving better feedback from changing the objective used to select submissions. Test both against the same original holdout metrics.

## Acceptance checks

Replay fixtures for a spawn timeout, repeated sightings, a long safe detour, an unreachable cliff face, a fall after sighting, and fast and slow successful breaks. Repeated events must not accumulate points. Faster success must beat slower success. Every success must beat every failure. A break at the deadline remains a timeout.

**Decision to make.** Should stages remain diagnostic, guide development selection, or become a versioned official score? Publish rank changes, per-stage failure counts and evidence of transfer before changing the benchmark.

[Back to the research backlog](README.md)
