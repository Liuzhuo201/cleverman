# Cleverman research backlog

Can a coding agent learn from a failure, test a repair cheaply and transfer that repair to a new Minecraft world? These are proposed experiments. The [current evaluation protocol](../docs/benchmark.md) remains in force.

## Workstreams

Each row is independently assignable. Add an owner and link an issue or PR when work starts.

| ID | Direction | First deliverable | Owner | Status |
| --- | --- | --- | --- | --- |
| RP-01 | [Model-selected checkpoints](01-checkpoints.md) | Resume a development run at a verified decision boundary | Open | Proposed |
| RP-02 | [Staged scoring](02-staged-scoring.md) | Re-score existing traces offline and inspect how policy rankings change | Open | Proposed |
| RP-03 | [Model-built practice scenes](03-practice-scenes.md) | Let a model build and run a small, validated navigation exercise | Open | Proposed |
| RP-04 | [Escaping strategy fixation](04-strategy-fixation.md) | Test when agents adjust a jump or choose another route | Open | Proposed |

## A shared first experiment

In the [forest ridge evaluation](../report/002-ridge-deepseek/README.md), Flash spotted the wool at tick 630, steered toward it across a gap and fell out of bounds at tick 666. What would help the model learn to keep checking its footing after it sees a goal?

1. RP-02 can start immediately with archived traces. Separate finding the target from safely reaching it.
2. RP-01 can build a fresh development fixture with a sharp bend and a checkpoint before the first sighting. Use a fixed tick initially so this work can proceed before the stage detector exists.
3. RP-03 can independently build a family of practice bends. Once the other modules are ready, reuse their checkpoint and scoring interfaces.

Use the published incident for analysis. Reserve fresh, unseen layouts for the transfer test. The two current public seeds are suitable for regression checks.

## Shared experiment design

- Keep the coding model between episodes. The JavaScript policy handles every game tick. Keep the existing optional [skills](../harness/skills/atomic.js) and [advice](../harness/skills/ADVICE.md) fixed across comparison groups.
- Start with the current full-run baseline. Enable one feature at a time. Test combinations after measuring their individual effects.
- Proposed budget rule: keep five scored development submissions. Meter checkpoint and scene practice separately. Give controls an equal practice budget usable for full development runs. Set caps on simulation ticks, model tokens, wall time and scene builds before collecting results.
- Freeze one policy before holdout. Start each holdout episode from its clean initial state. Never send holdout traces, privileged route data or test-time checkpoints back into the trial.
- Compare success rate, current time-based score, failed stage, total cost and development-to-holdout score gap across matched worlds and independent model trials. Keep the existing score available when evaluating a new metric.

## Handoffs

Agree on the following fields before integrating the workstreams. Keep private state in the evaluator.

| Producer | Shared record | Consumer |
| --- | --- | --- |
| Scene builder | Scene ID, version, split, digest and validation status | Runner and checkpoint store |
| Stage detector | Stage ID, detector version, first qualifying tick and evidence reference | Checkpoint selector, feedback and reports |
| Checkpoint store | Opaque checkpoint ID, source episode, tick, policy digest and restore mode | Practice runner |
| Practice runner | Parent run, policy digest, checkpoint or scene ID, outcome, elapsed ticks, cost and trace reference | Model feedback and analysis |

Keep raw artifacts in `runs/`. Publish completed studies in [report/](../report/README.md) with reproduction steps, policy versions, budgets and limitations. Update this backlog with decisions and links to findings.

## Reading

[RoboEden](https://arxiv.org/abs/2612.08837) and [Embodied First Exam](https://arxiv.org/abs/2611.12177) motivated the discussion of self-directed practice and stage-level evaluation. The designs and budgets here are proposals for Cleverman.
