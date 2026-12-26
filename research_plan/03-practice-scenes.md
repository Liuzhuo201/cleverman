# RP-03 · Model-built practice scenes

**Question.** Can a coding model design small experiments that expose its own policy's weaknesses and improve performance in unfamiliar worlds?

## First experiment

Give the model a small practice editor between episodes. Let it propose a scene, state what it expects the policy to do, run a saved or revised policy, inspect the trace and change one variable. A useful first case is a ledge where the wool becomes visible just before a sharp turn.

Compare three groups under matched budgets: no custom scenes, a fixed set of developer-authored exercises, and model-authored exercises. All groups receive the same official task description, skills, advice and submission budget.

## TODO

- [ ] Define a bounded scene format for solid blocks, air, spawn pose, goal, obstacles and tick limit. Start with flat ground, a single step, a gap and a corner. A model may set practice geometry but cannot change the evaluator, success rule or observation permissions.
- [ ] Validate dimensions, block types, safe spawn, headroom, target reachability and resource cost before launch. Return structured validation errors. Reject arbitrary commands, executable code in scene descriptions, filesystem paths and references to evaluator worlds.
- [ ] Run accepted scenes in disposable worlds through the same [player interface](../docs/pilot.md#interface). Save the exact scene description, resolved geometry digest, policy digest, hypothesis, result, cost and trace.
- [ ] Support controlled variations such as mirrored turns, different approach angles, ledge widths and delayed visibility. Track whether the model tests both success and failure cases.
- [ ] Let the model reuse its practice scenes within a trial. Isolate trials and freeze the selected policy before holdout. Keep generated practice worlds out of the official test panel.

## Acceptance checks

1. Rebuilding a saved scene reproduces its initial state. A rejected scene spends no official attempt and cannot access an evaluation world.
2. A policy that heads directly toward visible wool succeeds on the flat fixture and fails at the exposed corner. A safer policy can complete both.
3. Report practice success separately from clean-start transfer. Include generation failures and practice costs so a model cannot appear efficient by discarding difficult scenes.

**Decision to make.** Which practice budget produces useful transfer? Compare equal simulation ticks and equal wall time. Later, test whether retaining model-written skills across tasks helps, using a separate condition with explicit memory rules.

[Back to the research backlog](README.md)
