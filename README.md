# Cleverman

**Can an AI model write a Minecraft player policy, diagnose its mistakes from playback, and improve it in five submissions?**

Cleverman is a proposed benchmark for iterative policy development. The model receives a task, an observation and action interface, and a coding workspace. It writes a program that controls a Survival player. During each episode the program makes decisions autonomously. The model returns between submissions to inspect evidence and revise the code.

**Project status** — Design phase. The [archived Minecraft 26.3 mod](archive/version_261225/README.md) contains a working player controller and earlier experiments. CI still compiles that snapshot. The new harness, tasks, playback tools and baselines are planned.

## First task · Find the Red Wool

Spawn in complex, vanilla-generated terrain on **Peaceful** difficulty. Find and break one designated red wool block before the deadline. The evaluator checks the player's actual block break. Seeing the wool, reaching it, or breaking a different block earns no credit.

The [task definition](tasks/find_red_wool/README.md) describes seed selection, reproducible resets, scoring and termination. Development worlds supply detailed feedback. Separate hidden worlds measure whether the policy generalizes.

## One evaluation

1. **Write.** Inspect the task, API, examples and starter policy. Edit files, compile and run local checks in the sandbox.
2. **Submit.** Freeze the policy and evaluate it in fresh copies of the development worlds. Each accepted submission spends one of five chances.
3. **Inspect.** Read the score, termination reason and event timeline. Open any tick to inspect player position, yaw, pitch, inputs, motion and every nearby block or air cell.
4. **Revise.** Compare trajectories, test a hypothesis and edit or restore a previous version. The agent can finish early.
5. **Evaluate.** Freeze the selected policy before running hidden worlds. Report success rate, attempts used, costs and improvement across attempts.

For example, a player might keep jumping into an overhang. A useful report shows the requested jump, exact pose and velocity, collision shapes overhead, air above the intended landing, and how all of these changed over successive ticks. The model should be able to distinguish a blocked jump from an ignored input.

## Design map

| Area | Question |
| --- | --- |
| [Benchmark protocol](docs/benchmark.md) | What does a submission cost, and when does an episode end? |
| [Harness](harness/README.md) | How can coding agents work safely under comparable budgets? |
| [Environment](environment/README.md) | What can the policy observe and do? |
| [Playback](docs/playback.md) | How can the model reconstruct a failure at full resolution? |
| [Metrics](docs/metrics.md) | Did the policy change, and did the change help? |
| [Baselines](policies/baselines/README.md) | How do scripted, mapping and learned policies compare? |
| [Experiments](experiments/README.md) | Which factors vary, and what must be recorded? |

The initial research questions are how feedback detail affects debugging, how much improvement comes from the coding harness, and whether behavioral change predicts performance on unfamiliar worlds. The first version should establish a reproducible loop for one task before adding more environments.
