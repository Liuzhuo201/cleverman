# Task 001 · Find the Red Wool

See the [runnable pilot](../../docs/pilot.md) for the implemented subset of this target specification.

**Instruction to the model** — Write a policy that explores the terrain, finds red wool, approaches within normal interaction range and breaks the target block. Use only the documented player interface.

## World contract

- Start with Minecraft Java 26.3, vanilla Overworld generation, Peaceful difficulty and a Survival player with an empty inventory, full health and hunger. Pin the exact game build, dependencies, generator settings, gamerules, starting time and weather in each manifest.
- Select seeds containing uneven terrain, occlusion and alternative routes. Stratify by elevation change, starting distance, vegetation and initial visibility. Reject immediate spawn hazards and inaccessible targets. Validate a route independently before accepting a world.
- Place a single designated red wool block at a recorded, exposed, reachable site. Keep the generated terrain intact except for the target. Record its dimension and integer coordinates privately. Reject ambiguous layouts with other red wool in the search region. Never return a target marker to the policy.
- Save a pristine snapshot after generation and placement. Restore it for every run, including spawn position, orientation, inventory and clock. Record the seed, snapshot digest and any controllable randomness. Check repeated runs for drift. A seed alone cannot reproduce every simulation detail.
- Keep development and hidden seed sets disjoint. Commit the split and manifests before evaluating a model. Give the model public task parameters, bounds and budget, withholding seeds, coordinates and privileged state.

## Verdict

Award **1** only when the server confirms that the evaluated player directly broke the original designated red wool block within budget. Verify identity, original state, position, actor and completed break. A hit, item pickup, replacement block, explosion or another entity's break cannot succeed. Loss of the original target otherwise ends the episode with **0**.

Use the [shared termination rules](../../docs/benchmark.md). Peaceful difficulty removes hostile combat from the intended challenge. Falls, drowning and getting lost still matter. Log first sighting, first approach, attempted breaks, distance traveled and elapsed ticks as diagnostics. Keep hidden target distances out of development feedback.

**Pilot decisions still open** — Calibrate region size, world count, tick and computation limits against baseline runs. Publish and freeze those values before comparing models.
