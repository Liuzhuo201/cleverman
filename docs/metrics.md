# Measuring policy revision

A source edit, a different path and a better outcome are three different observations. Report all three separately. Proposed metrics need pilot validation before use in a leaderboard.

## Primary diagnostic · action disagreement

For each consecutive pair of policies, replay a fixed panel of permissible observation histories from development worlds, including failures, successes and ordinary travel. Start each policy from clean memory, use paired random seeds and feed identical recorded histories, including previous applied controls. Score the next decision at each probe. Preserve the horizon required for memory. If the interface cannot replay a policy's state faithfully, mark the comparison unsupported.

For N valid probes, disagreement is the number of different decisions divided by N. Compare discrete controls directly. For continuous controls, report absolute differences separately, using the shortest circular yaw distance and absolute pitch difference. Predeclare tolerances for a combined decision mismatch. Report coverage, invalid outputs and timeouts. Never silently drop a failed policy from the denominator. Repeat stochastic comparisons and estimate self-disagreement.

A result of 0.20 means the revisions disagreed on 20% of valid probes. It says nothing about which was better. Replaying fixed histories is a diagnostic because the candidate might never visit those states on its own.

## Complementary measures

| Question | Candidate | Limitation |
| --- | --- | --- |
| Did the action sequence change? | Edit distance on runs of discrete actions divided by the longer run count, zero for two empty sequences | Collapsing repeats hides duration. Report duration changes too. |
| Did the route change? | Dynamic time warping on XYZ paths with a bounded alignment window and mean aligned distance | Alignment can hide waiting. Report elapsed ticks separately. |
| Was there a large detour? | Discrete Fréchet distance in blocks | A single excursion can dominate. |
| Did exploration change? | One minus Jaccard overlap of visited block cells | Ignores order. |
| Did the action mix change? | Jensen–Shannon divergence on normalized action frequencies | Ignores sequence and context. |
| Did source change? | Line diff and language-specific syntax-tree edit distance | Refactoring can leave behavior identical. |

Use MSE only for aligned continuous quantities with compatible units. Numeric IDs for jump and mine have no meaningful spacing. A one-tick delay can inflate position MSE on an otherwise identical route. Compare matched seeds and initial states, log unequal termination times, and avoid padding dead episodes with fictitious actions.

## Pilot

Test identical policies, a pure refactor, a delayed start, a different route to the same goal and a genuine collision fix. Compare each metric with the change in paired success and completion time. Return per-world deltas, a small set of divergent tick ranges and uncertainty to the model after each development submission. Keep change magnitude out of the task reward. Compare trials with and without this feedback.
