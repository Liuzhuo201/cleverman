# DeepSeek Flash on the forest ridge

Could a policy revised on one [ridge](../../tasks/find_red_wool/README.md) navigate a mirrored route with a longer switchback? The fifth submission completed development but fell on the holdout. The trial score was **0/100**. The scripted Scout scored **61.6667/100** on that same holdout.

## Five development submissions

We ran one live trial using the DeepSeek Flash adapter at commit `de7e721`. Each submission used the previous development feedback. The adapter reported 45,922 total tokens across five calls. The highest development score selected the policy for a single holdout run. We checked each world's snapshot and initial frame hashes against the previous Scout trial. Both matched on each split.

| Submission | Ticks | Score | Observation on seed 42 |
| --- | ---: | ---: | --- |
| 1 | 59 | 0 | Moved away from the trail and crossed the rear boundary. |
| 2 | 0 | 0 | Referenced an undefined variable, `peaky`, on the first decision. |
| 3 | 1,200 | 0 | Used absolute coordinates for relative bounds. Circled within the spawn column for 150.96 blocks of horizontal travel. |
| 4 | 1,200 | 0 | Visited 55 columns and registered wall contact on 352 ticks. Never sighted the wool. |
| 5 | 717 | 40.25 | Sighted the wool at tick 589 and broke it 128 ticks later. |

Scout finished development at tick 438. Of the 279 extra ticks Flash needed, 222 came before the first sighting. The two policies traveled similar horizontal distances, 80.70 blocks for Flash and 81.29 for Scout. Flash registered 69 wall-contact ticks and Scout registered none.

## What went wrong on seed 7

At tick 630, Flash saw the wool and switched from trail navigation to steering directly toward the target. Its approach continued from memory when the wool disappeared from view. At tick 640 the player was at (224.33, 240.00, 268.53), moving toward decreasing Z. The block at (224, 239, 268) was air. The coarse dirt trail turned at X=222, two columns farther west. Flash cut the corner, fell, and crossed the lower bound at tick 666. Scout followed the bend and finished at tick 460.

The next experiment should test whether requiring visible support for the next step before leaving the trail prevents this failure. One model trial on two public layouts cannot estimate how often the failure recurs.

## Reproduction

Follow the [setup guide](../../docs/pilot.md#run) at `de7e721`. Run `python -m harness run --dev 42 --holdout 7` for Scout. A fresh `python -m harness run --deepseek --attempts 5 --dev 42 --holdout 7` makes five billable requests and can generate different policies.

The [results](results.json) include run IDs, policy hashes, world hashes and per-submission token counts in `usage`. Exact replay requires the corresponding local snapshots and saved policies. To inspect the fall, run `python -m harness frame runs/20261225T135211Z-8c8e3785-deepseek-flash/holdout 640 --radius 4`. Horizontal distance sums consecutive XZ displacements. Unique columns count distinct floored XZ pairs. Peak rise includes jumps. Wall ticks count recorded horizontal collisions.
