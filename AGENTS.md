# Cleverman project conventions

## Research reports

- Keep each published experiment in one `report/NNN-short-title/` folder. Use the next available three-digit ID and preserve existing IDs. Multiple trials of the same experiment belong together.
- Add the experiment to [the report index](report/README.md). Follow its guidance for the analysis in `README.md`, structured data in `results.json` and optional charts in `figures/`.
- Link findings to recorded evidence. Document the command, seeds, policy versions and any missing artifacts that limit reproduction. Keep measured results separate from proposed experiments.
- Check relative links and parse the JSON before publishing. Review exported data for credentials and private evaluation details.

## Local runs

- Let the harness create a fresh `runs/YYYYMMDDTHHMMSSZ-xxxxxxxx-label/` directory per trial. Follow the [run layout](docs/pilot.md#run-directories) and save replays beside their source traces.
- Keep raw run artifacts, world snapshots, logs, build output and `.env` files out of Git. Publish only the data needed to support the report.

## Benchmark modules

- Follow the [task authoring guide](tasks/README.md). Keep objectives, public instructions, evaluator logic and Java scene construction inside the task module.
- Preserve the default local run when adding tasks. Test task selection and scenario isolation before changing CI. Keep public model prompts separate from private snapshots and holdout data.
