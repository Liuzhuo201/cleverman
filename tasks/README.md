# Adding a benchmark task

Each direct child directory containing `task.yaml` registers one trusted task. The shared runner handles the Minecraft process, policy isolation, replay, provider calls, submission budget and holdout. A task owns the objective, scoring and world rules. Add a scenario to an existing task when only the setting changes.

## Module contract

Use [Find the Red Wool](find_red_wool/README.md) as a working example.

1. Create `tasks/<id>/` with an empty `__init__.py`. Use lowercase letters, digits and underscores, starting with a letter. Copy the [YAML manifest](find_red_wool/task.yaml) and match its ID to the directory. Choose a default scenario, difficulty, mob setting and scoring ID. Task and scenario versions are positive integers. The runner supports up to five attempts and 2,900 ticks per episode. Each optional baseline is a filename in `policies/baselines/`.
2. Write [public instructions](find_red_wool/INSTRUCTIONS.md). The runner substitutes `{ticks}` and the selected scenario description at `{scenario}`. Escape literal braces by doubling them. Keep seeds, privileged state and solution paths private.
3. Implement the [evaluator](find_red_wool/evaluator.py). Define `score(reason, tick, limit)`, `milestones(obs)` returning event names recorded once each, `sample(obs)` returning a JSON-compatible development diagnostic and `SAMPLE_LABEL`. Higher scores win. On a tie the newest submission wins.
4. In package `bench`, implement [BenchmarkTask](../environment/BenchmarkTask.java) with a public constructor accepting `ServerLevel` and the scenario ID string. Use the fully qualified class name in YAML. Only the shared Java sources and the selected module's Java files compile. Use [WoolTask](find_red_wool/WoolTask.java) as a reference.
5. During `reset()`, create or restore the snapshot at the path in Java system property `bench.snapshot`, validate the playable world and return the spawn point. This runs before spawning and again before tick zero. Implement `outcome` to return a terminal reason or null. The common runner enforces deadline, death, stop and policy errors. Block breaks are denied by default. The current interface supports Survival movement and mining. New controls require a shared interface change.
6. Add discoverable tests and run `python -m harness tasks`, `python -m harness describe <id>`, `python -m harness setup --task <id>` and a local trial. Verify both splits before running paid trials. See [test commands](../docs/pilot.md#build-check).

## Version changes

Bump the task version for incompatible rules, score or observation changes. Bump the scenario version for terrain or generation changes. Snapshots are keyed by Minecraft version, task and scenario IDs and versions, and seed. Keep old run records and snapshots for comparison and use the recorded commit to reproduce historical code.
