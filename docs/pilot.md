# Red wool pilot · local runner

This is a small, executable subset of the [benchmark design](benchmark.md). Use it to check the model → policy → game → feedback loop. One local trial has one development world and one held-out world. The included seeds are public smoke tests, unsuitable for leaderboard claims.

## Run

Use Python 3.13, a JDK 25 with java, javac and jar on PATH, and an internet connection for initial dependencies. Run from the repository root. Keep the Java process and Python on the same host. Each episode starts a fresh headless Minecraft Java 26.3 Fabric GameTest server. No launcher or Docker daemon is required.

```powershell
python -m pip install -r requirements.txt
python -m harness setup
python -m unittest harness.test_harness
python -m harness run
# Substitute the directory printed by the chosen run
$run = "runs/<run-id>"
python -m harness replay "$run/1/dev" "$run/1/dev/replay.html"
python -m harness frame "$run/1/dev" 0 --radius 2
```

Open the HTML file locally. Scrub the timeline, choose any height layer and hover over a cell. The arrow shows the player's location and yaw. The right panel shows exact pose, pitch, collision flags and controls. For full precision including all rays and all 4,913 cells, omit the radius argument in the frame command. Tick t shows the state before the displayed command. Tick t+1 shows its effect. The terminal frame has no next action.

## Task selection

`python -m harness tasks` lists installed tasks and scenarios. Use `python -m harness describe find_red_wool --scenario unmarked` to inspect the public instructions, versions, limits and baseline. Neither command starts Java or contacts a model. Setup compiles the chosen task and its scenarios. A run performs setup automatically.

| Option | Behavior |
| --- | --- |
| `--task find_red_wool` | Default objective. See [task modules](../tasks/README.md). |
| `--scenario ridge` | Default marked course with Scout. Use `unmarked` with an explicit policy or provider. |
| `--model ID` | Overrides the configured model name for the selected provider. Leaves endpoint and credentials unchanged. |
| `--skills none` | Default. Use `atomic` to load [geometry and ray helpers](../harness/skills/atomic.js) in QuickJS before the policy. The model also receives their source. |
| `--advice disabled` | Default. Use `enabled` to append [navigation advice](../harness/skills/ADVICE.md) to model instructions. |

The helpers expose `skills.lookAt(eye, point)`, `skills.offset(position, origin)` and `skills.ray(obs, yawOffset, pitch)`. The last returns a sampled first hit or null. Missing data gives no guarantee of safe ground. Skills have the same observation and memory constraints as policies. Help settings stay fixed for all attempts and the holdout.

The run manifest includes the task and scenario versions, current Git HEAD when available, scoring ID, provider, model, assistance settings and hashes of enabled assistance files. Use a clean checkout for reproducible trials.

## Build check

Run `python -m unittest discover -v` for local tests. Set `$env:CLEVERMAN_INTEGRATION='1'` in PowerShell before running the same command to include the CI smoke test. It compiles the active adapter, runs Scout on public seed 7 and checks the score, termination and tick sequence. It also replays Scout's recorded actions on the unmarked variant as a geometry check. Seed 42 exercises falls and blocked attacks. It requires no model credentials. Add tests in discoverable `test_*.py` files.

## Run directories

Keep one trial per `runs/YYYYMMDDTHHMMSSZ-xxxxxxxx-label/` directory. The timestamp uses UTC and the eight random hexadecimal digits distinguish simultaneous starts. The label defaults to the policy filename stem, `openai` or `anthropic`. The CLI prints the path and records the directory name as `run_id` in `manifest.json`. Keep the report and manifest at the root, submissions in numbered folders, development artifacts under `N/dev/`, and the final evaluation under `holdout/`. Save replays alongside their source trace.

The default local policy is [scout.js](../policies/baselines/scout.js). Run your own with `python -m harness run --policy my.js`. The older syntax `python -m harness run runs/custom` now uses `custom` as a label and creates a fresh directory each time. An explicit output outside `runs/` still selects that exact directory. To compare two attempts use `python -m harness compare "$run/1/dev" "$run/2/dev"`.

## Model APIs

Copy [env.example](../env.example) to `.env` in the repository root. Non-empty shell variables take precedence over the same names in `.env`. Configure either or both APIs and choose one per trial. `--openai`, `--anthropic` and `--policy` are mutually exclusive. Only the two model flags make potentially billable requests.

| Command | Required settings | Optional model override |
| --- | --- | --- |
| `python -m harness run --openai` | `OPENAI_BASE_URL` and `OPENAI_API_KEY` (Bearer) | `OPENAI_MODEL` (default `gpt-4.1-mini`) |
| `python -m harness run --anthropic` | `ANTHROPIC_BASE_URL` and exactly one of `ANTHROPIC_AUTH_TOKEN` (Bearer) or `ANTHROPIC_API_KEY` (`x-api-key`) | `ANTHROPIC_MODEL` (default `claude-sonnet-4-6`) |

For compatible providers, set the base URL and model ID to values supported by your endpoint. OpenAI Chat Completions appends `/chat/completions` to the base URL, which typically includes `/v1`. Choose a model that supports JSON mode. Anthropic Messages appends `/v1/messages`, accepting a base URL with or without the trailing `/v1`. Use trusted endpoints and keep `.env` private.

The first request supplies the task and JS contract. Subsequent requests include the previous source, development result, events, sampled trajectory, and a complete local cube at the first sustained wall contact or the final tick. The model sees a compact selection automatically. Full tick traces are available locally to the operator. No holdout feedback is sent. The model returns a complete replacement policy each time. This adapter has no shell, interactive editor or arbitrary tool access.

A model trial uses all requested submissions (1-5, default 5), including after success. Each submission makes a billable API call. The highest development score wins, with the latest submission breaking ties. Only that policy runs on the holdout. A local policy runs once per world. No cross-run attempt enforcement or automated rollback yet. Restore an old policy file manually for a new trial. Each folder contains policy.js, model.json and dev/. The trial report records scores, reasons, ticks, events and source hashes. Model metadata includes API usage. Raw traces, local logs and manifests are private operator artifacts. Keep runs/ and build/ out of Git.

## Interface

Define a synchronous JavaScript function `act(o)`. Global variables persist during an episode. A fresh QuickJS worker starts for each world. Observations include tick, feet position, eye, velocity, box, pose, yaw, pitch, ground, wall, vertical collision, water, air, health, food and sparse rays. Rays are tuples of yaw offset, absolute pitch, integer hit location and block state. A red wool first hit within 20 blocks supplies the optional wool field. The sensor sweeps ±60 degrees horizontally and absolute pitch −30 to +63 in three-degree steps. It can miss small or partially hidden objects. The optional aim, hit and face fields describe the crosshair block within 4.5 blocks. No privileged target identity or global map goes to the policy.

Return an object such as `{yaw: -90, pitch: 0, forward: 1, jump: o.wall, attack: false}`. Angles are absolute degrees. Yaw zero looks along +Z and −90 along +X. Pitch is positive downward. Allowed ranges are ±360 yaw, ±90 pitch and ±1 forward. Jump, attack and stop are booleans. Omitted angles persist. Other controls default to zero or false. Hold attack over multiple ticks. The Carpet Survival player must break the designated block through ordinary controls. The server checks the actor, position and block type in the completed break event.

A confirmed break at tick t before 1200 earns `100 * (1200 - t) / 1200` points rounded to four decimals. Tick 1200 is a timeout. Stop, invalid policy, death, loss of target and leaving the [course bounds](../tasks/find_red_wool/README.md) also score zero. Compare requested and applied controls in the replay to see suppressed attacks. Server or API failures interrupt the trial for operator inspection. Check server.log when world setup fails. Policy source is limited to 64 KiB, QuickJS heap to 16 MiB and JS execution to 100 ms per invocation. The JS context has no host callbacks. This local worker is not a hardened OS sandbox for adversarial public submissions.

## Reproducibility and comparison

Default seeds are 42 and 7. Override both with distinct signed 64-bit integers via --dev and --holdout. The server builds a forest ridge in the generated Overworld. Seeds vary the mirrored turns, trail length and trees. The adapter validates the restored route and occlusion before scoring.

The first run caches start, target and a course snapshot in build/benchmark/26.3-find_red_wool-v2-ridge-v1-SEED.blocks.gz. Retain those files to reproduce the same terrain. Generation order can affect vegetation on independent machines. The adapter restores the snapshot before tick zero, disables random ticks and mob spawning, then places the target. Snapshots do not capture scheduled updates, entities or block-entity inventories. Compare snapshot and initial frame hashes before interpreting differences. The result contains no comparison if compilation failed and marks mismatched worlds explicitly.

Action edit distance divides Levenshtein distance by the longer trace length. Tokens use yaw and pitch rounded to 15 degrees, forward rounded to half steps and exact button values. Position RMSE is the square root of mean squared Euclidean displacement over the shared tick prefix, in blocks. A different path or a timing shift can increase either diagnostic without reducing the score. Neither is a reward.
