# Cleverman

**Can an AI model write a Minecraft player policy, diagnose its mistakes from playback, and improve it in five submissions?**

Cleverman is a research benchmark for iterative policy development. The model receives a task, an observation and action interface, and a coding workspace. It writes a program that controls a Survival player. During each episode the program makes decisions autonomously. The model returns between submissions to inspect evidence and revise the code.

**Local pilot available.** Run the JavaScript scout or let a model write and revise a policy through an OpenAI or Anthropic compatible API. The [pilot guide](docs/pilot.md) describes setup, controls, replay, isolation and current limits. The design documents describe the broader research plan. The [archived Minecraft mod](archive/version_261225/README.md) remains a separate historical project.

## Quick start

Use Python 3.13 and JDK 25. Run from the repository root with a fresh output directory.

```powershell
python -m pip install -r requirements.txt
python -m harness tasks
python -m harness describe find_red_wool
python -m harness run --task find_red_wool --scenario ridge
# Copy the printed directory into $run
$run = "runs/<run-id>"
python -m harness replay "$run/1/dev" "$run/1/dev/replay.html"
```

Open the exported HTML to inspect the trajectory offline. Each invocation creates a [timestamped run folder](docs/pilot.md#run-directories). The default Scout policy needs no credentials.

For a model trial, copy [env.example](env.example) to `.env` in the repository root and [configure one or both APIs](docs/pilot.md#model-apis). Run `python -m harness run --openai` or `python -m harness run --anthropic`. The selected endpoint receives the task and development feedback. The default uses five potentially billable calls including revisions after success. The default seeds are public test cases.

The original 12-block task used binary scoring. Its [red wool pilot report](report/001-red-wool-pilot/README.md) compares Scout with two DeepSeek submissions and examines where the revised policy spent its extra time.

## Choosing a task

A task defines the objective and scoring. A scenario defines the terrain and starting conditions. The default `python -m harness run` still runs Scout on the marked ridge. Use `--scenario unmarked` with a custom policy or a model to remove the dirt markings while preserving the climb. For example, with an OpenAI-compatible endpoint configured for DeepSeek, run one paid submission with optional assistance.

```powershell
python -m harness run --task find_red_wool --scenario unmarked --openai --model deepseek-flash --attempts 1 --skills atomic --advice enabled
```

See the [task authoring guide](tasks/README.md) to add another objective and the [pilot guide](docs/pilot.md#task-selection) for flags and defaults.

## Research reports

Browse the [report index](report/README.md). Each published experiment has one numbered folder under `report/` containing the analysis in `README.md`, structured results in `results.json` and optional charts in `figures/`. Raw traces, server logs, generated policies and replays stay in the local, Git-ignored `runs/` directory.

## First task · Find the Red Wool

Climb a forest ridge to a hidden summit on **Peaceful** difficulty. Avoid drops and break the red wool without modifying the terrain. A break at tick `t < 1200` earns **100 × (1200 − t) / 1200** points. All other outcomes earn zero. The evaluator checks the player's actual block break. Seeing the wool, reaching it, or breaking a different block earns no credit.

The [task definition](tasks/find_red_wool/README.md) describes seed selection, reproducible resets, scoring and termination. Development worlds supply detailed feedback. Separate hidden worlds measure whether the policy generalizes.

## One evaluation

1. **Write.** Inspect the task, API, examples and starter policy. Edit files, compile and run local checks in the sandbox.
2. **Submit.** Freeze the policy and evaluate it in fresh copies of the development worlds. Each accepted submission spends one of five chances.
3. **Inspect.** Read the score, termination reason and event timeline. Open any tick to inspect player position, yaw, pitch, inputs, motion and every nearby block or air cell.
4. **Revise.** Compare trajectories, test a hypothesis and edit or restore a previous version. The pilot uses the configured submission budget and selects the highest development score.
5. **Evaluate.** Freeze the selected policy before running hidden worlds. Report mean score, success rate, attempts used, costs and improvement across attempts.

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
| [Reports](report/README.md) | What did each experiment test, and what did the results show? |

The initial research questions are how feedback detail affects debugging, how much improvement comes from the coding harness, and whether behavioral change predicts performance on unfamiliar worlds. The first version should establish a reproducible loop for one task before adding more environments.
