# Finding red wool with Scout and DeepSeek Flash

Both Scout and the revised DeepSeek Flash policy broke the wool on both worlds. Scout finished sooner. On the development world, about 60% of the 306-tick gap elapsed before the policies first detected the wool.

## Experiment

Could a revised DeepSeek Flash policy complete the [red wool task](../../tasks/find_red_wool/README.md) on both worlds? We replayed two policies from a live DeepSeek Flash trial after fixing world resets. We compared them with the [Scout baseline](../../policies/baselines/scout.js) in Minecraft 26.3 on Peaceful. The task allowed 600 ticks to break the designated red wool block. Snapshot and initial frame hashes matched across policies within each world.

## Results

| World | Policy | First sighting (tick) | Ticks from sighting to break | Outcome |
| --- | --- | ---: | ---: | --- |
| Development | Scout | 9 | 66 | Success at 75 |
| Development | Flash 1 | None | — | Timeout at 600 |
| Development | Flash 2 | 193 | 188 | Success at 381 |
| Holdout | Scout | 0 | 67 | Success at 67 |
| Holdout | Flash 2 | 0 | 140 | Success at 140 |

## Analysis

Flash 1 never detected the target. Flash 2 registered eight consecutive ticks of wall contact by tick 77, then spotted the wool at tick 193. Compared with Scout, it took 184 extra ticks to detect the wool and another 122 extra ticks between detection and breaking it. On the holdout, both policies saw the wool immediately, yet Flash 2 still took 73 extra ticks. That makes the approach, aiming and mining sequence worth examining separately from search.

The two Flash submissions differed substantially. Their normalized action edit distance was 0.98, and their positions differed by 23.79 blocks RMS over the first 381 ticks. These measurements describe how much behavior changed. They cannot establish which code change caused the successful break.

## Limits and next experiment

The [pilot setup](../../docs/pilot.md#reproducibility-and-comparison) selects sites where turning in place can reveal the target. These two public worlds give little evidence about searching behind obstacles or how reliably the model revises a policy. A follow-up should repeat independent trials on matched worlds with visible and occluded targets, recording first sighting, first successful hit and block break separately.

## Reproduction

This historical pilot uses the original terrain and binary scoring. Use commit `f46c581` and its setup guide, then run `python -m harness run --dev 42 --holdout 7` for Scout. Compare snapshot and initial frame hashes with the [recorded results](results.json) before comparing tick counts.

To replay a saved Flash policy, add `--policy path/to/policy.js` to the Scout command. The published results include policy hashes. Exact replay requires the matching local policy files and world snapshots. A fresh [model trial](../../docs/pilot.md#model-apis) generates new policies and may incur API charges.
