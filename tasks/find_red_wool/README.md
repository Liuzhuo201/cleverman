# Task 001 - Find the Red Wool (v2)

Write a policy that finds and breaks the red wool on a forested summit. Follow visible footing, climb and turn on narrow ledges, and avoid falling. Use only the [player interface](../../docs/pilot.md#interface).

## Course

The server builds a switchback trail in a Minecraft Java 26.3 Overworld on Peaceful. The Survival player starts with an empty inventory and full health and hunger. Only the designated wool may be broken. The server filters attack inputs and rejects other player block breaks. No block placement control is exposed.

- The summit is 34 blocks away horizontally and 16 or 19 blocks higher. A cliff hides the target from spawn. In `ridge` v1, Scout can locate the coarse dirt tread through ordinary block rays. In `unmarked` v1, grass covers the tread and both shoulders. The course shape is identical for the same seed. Both scenarios allow shortcuts within bounds.
- The [course builder](scenarios/Ridge.java) mirrors the route and varies its bends and spruce placement by seed. The four route shapes span 78 to 90 horizontal steps. Each rise is one block, with space between jumps. Seeds can share a route shape.
- Before play, the server checks that the restored route has solid footing, cardinal steps, sufficient headroom for a jump, reachable endpoints inside the bounds and a blocked sightline from spawn. Setup errors invalidate a run.
- Bounds use block coordinates relative to spawn. Forward is the first leg of the constructed route, along +X or -X depending on the layout. Stay between -6 and 40 blocks forward, within 20 blocks laterally and between -6 and 26 blocks vertically, inclusive. Falling below the lower bound ends the run.
- Restore the versioned snapshot before each episode. Keep the route and target coordinates out of live observations until the player sees the corresponding blocks. The default seeds 42 and 7 are public checks, unsuitable for leaderboard claims.

## Scoring

The score is `round(100 * (1200 - t) / 1200, 4)` when the server confirms that the player broke the designated red wool at elapsed tick `t < 1200`. For example, a break at tick 300 earns 75 points. A break at tick 900 earns 25. Time is measured in game ticks, independent of host speed.

Tick 1200 ends the episode with zero points, even if a break completes then. Death, target loss, leaving bounds, policy failure and early stop also earn zero. See the [termination rules](../../docs/benchmark.md). The highest development score selects the policy and its separate holdout score is the trial result.
