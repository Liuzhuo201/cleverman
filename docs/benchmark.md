# Evaluation protocol

A task is a distribution of worlds. A submission is one frozen policy evaluated on the same development panel. An episode is one run in one restored world. The five-submission limit applies to the whole task per model trial.

## Submission ledger

- Give each trial a clean workspace, a fixed tool and token budget, a task description, an API version and local fixtures. Local compilation, mocks and unit tests consume workspace resources but no submission. Only the evaluator runs scored worlds.
- On acceptance, assign a monotonically increasing number and save source, dependencies, entry point, parent submission and content digest. Charge the attempt before official compilation. A build failure returns diagnostics and zero for that submission. No gameplay trace exists if the player never started.
- Execute each episode with a fresh policy process and restored world. Return a per-world verdict and trace, aggregate score, resource use and a comparison with the previous attempt. Keep the complete history available.
- Allow the agent to cancel an active evaluation. Keep completed results, score interrupted and unstarted worlds zero, and retain the partial trace and attempt charge. Infrastructure faults invalidate the affected run. Retry the identical artifact and snapshot without extra feedback or a new charge.
- Permit restoration of any earlier source tree. Resubmitting it spends a chance. Finishing early or choosing an already evaluated artifact for final scoring is free. Never erase failed attempts.
- After at most five submissions, freeze the selection. Default to the last accepted submission if none was selected. With no submission, report zero and the reason. Evaluate once on hidden worlds with no further edits or feedback during the trial.

## Episode boundary

Record initial state at tick 0. For each tick validate inputs, advance the simulation, and record the transition. End at the first terminal event and latch exactly one reason. Reject invalid or over-budget decisions before applying them. The deadline is exclusive. At the cutoff, timeout takes precedence even if a break completes on that tick.

| Event | Result |
| --- | --- |
| Confirmed break before the deadline | 100 × (1 − elapsed ticks / tick limit), rounded to four decimals |
| Death, target loss, leaving published bounds | 0 |
| Tick limit, per-decision timeout, run time or memory limit | 0 |
| Policy crash, invalid interface use, explicit stop or cancellation | 0 |
| Evaluator fault or corrupt snapshot | Invalid, retry and log |

A suspected stall generates a playback bookmark. Avoid automatic failure for standing still, since observing, mining and planning can require waiting. A watchdog handles a non-returning decision independently of simulation time.

## Reporting

The headline score is mean time-based score on the hidden panel for the selected policy. Report development success for every attempt, best and last development results, selection index, attempts used, cost, terminal reasons and time to success. Record early stopping separately. Compare attempts over identical worlds. Never choose a policy by looking at hidden performance. See [change metrics](metrics.md).
