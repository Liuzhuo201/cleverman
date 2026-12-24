# Playback for policy debugging

The trace must answer a specific question at any tick. If the policy tried to jump, exactly where was the player looking, which controls took effect, and which surfaces stopped the body?

## Three views of the same episode

1. A compact result includes attempt, opaque world ID, policy digest, score, reason, ticks, resource usage and links to the trace. Include partial results on cancellation or crash.
2. A timeline indexes collisions, repeated positions, failed interactions, first sightings, damage, policy errors and terminal events. Each bookmark includes a tick range and the detector version.
3. A queryable trace reconstructs every server tick from spawn through termination. Include ticks with no decisions, unchanged controls, no movement or no world changes. No summary or video substitutes for the trace.

## Required data

| Record | Fields |
| --- | --- |
| Header | Schema, task, game and interface versions, world ID, coordinate conventions, clock, limits, snapshot and policy digests |
| Before and after each tick | Exact feet and eye XYZ, yaw, pitch, movement vector, velocity, pose, bounding box, on-ground and collision flags, liquid state, health, hunger, air, inventory and selected slot |
| Decision | Tick and decision IDs, exact observation delivered, intended action, actual applied controls, held input durations, rejected inputs and reasons, elapsed compute and bounded policy logs |
| Interaction | Ray origin, direction, hit position, face, range, block state, break progress, changes and server confirmation |
| Surroundings | Dense local block states, fluids, resolved collision boxes, neighboring entities and their poses, visibility and world changes |
| End | Last completed tick, terminal event with ordering, score and trace integrity status |

Preserve native numeric precision with round-trip serialization. Use absolute world coordinates, feet as the player origin, degrees for angles and blocks per tick for velocity. Document axis directions, yaw wrap, pitch sign and the action application phase. Keep pre-action and post-physics states separate.

## Complete neighborhood

Start with a configurable radius of eight blocks on each axis. Center on the floored feet coordinates, including at negative positions. The inclusive cube contains **17 × 17 × 17 = 4,913 cells** per frame. Record every coordinate, including every air, cave air and void air cell. Store the full namespaced block state and properties, fluid state and actual collision geometry for partial shapes such as stairs, fences and slabs. Mark cells outside world height explicitly. Never infer air from missing data.

Record the whole local cube in the trusted evaluator, including occluded cells. Preserve a separate visibility mask and the exact live observation. During development, allow the model to inspect the full cube after termination, with occluded information clearly labeled. This feedback can reveal nearby wool. It is an intentional debugging advantage confined to development worlds. Do not include seed, evaluator target labels, global maps or hidden-world traces. An unavailable in-bounds cell is a capture fault. Avoid loading new terrain solely for logging.

## Storage and queries

Use a versioned manifest, a tick-indexed event stream and compressed terrain chunks. Start with a full snapshot, periodically checkpoint, and encode intervening changes by absolute position using a block-state palette. Include newly entering boundary slices as the player moves and preserve changes to air. Keep an index to the closest preceding checkpoint and checksums for reconstructed frames. Capture initial and terminal frames even for very short runs.

Proposed read-only queries include `events(kind="stall")`, `frame(tick=1840, phase="before")`, `cube(tick=1840, radius=8)`, `slice(tick=1840, axis="y", offset=1)` and `diff(start=1820, end=1860)`. Page large responses without silently dropping cells. A top-down or side view should distinguish air, solids, liquids, occlusion and the player's bounding box. Optional video can aid human review.

## Stuck-player acceptance test

Flag sustained movement input with little horizontal displacement, and separately flag repeated returns to the same area. Exclude deliberate mining and idle ticks from the movement detector. Keep thresholds configurable. For a low-ceiling jump, inspect the lead-in, jump and landing. Verify input timing, yaw and pitch, head clearance, ground contact, collision boxes and velocity. Compare reconstructed frames with direct server snapshots at random ticks, across chunk boundaries and after a block breaks. Confirm the live policy received only its permitted observation.
