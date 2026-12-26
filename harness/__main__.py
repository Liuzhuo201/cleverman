"""Run from the repository root with python -m harness."""

import argparse
from dataclasses import replace
from .registry import DEFAULT_TASK, catalog, load_task
from datetime import datetime, timezone
import json
from pathlib import Path
import secrets
from .episode import inspect
from .model import PolicyModel
from .runtime import prepare, ROOT
from .trial import trial, distance


def run_path(output, label):
    base = ROOT / "runs"
    if output is not None:
        output = output.resolve()
        if output.parent == base:
            label = output.name
        elif output != base:
            return output
    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    return base / f"{stamp}-{secrets.token_hex(4)}-{label}"


def main():
    parser = argparse.ArgumentParser(description="Cleverman policy benchmark")
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("tasks")
    describe = commands.add_parser("describe")
    describe.add_argument("task")
    describe.add_argument("--scenario")
    setup = commands.add_parser("setup")
    setup.add_argument("--task", default=DEFAULT_TASK)
    run = commands.add_parser("run")
    run.add_argument(
        "output",
        type=Path,
        nargs="?",
        help="runs/NAME labels a timestamped run. External paths are used directly.",
    )
    run.add_argument("--task", default=DEFAULT_TASK)
    run.add_argument("--scenario")
    run.add_argument(
        "--model", help="Override the model name for --openai or --anthropic"
    )
    run.add_argument("--skills", choices=["none", "atomic"], default="none")
    run.add_argument("--advice", choices=["enabled", "disabled"], default="disabled")
    choice = run.add_mutually_exclusive_group()
    choice.add_argument(
        "--policy", type=Path, help="local policy file (default from scenario)"
    )
    for provider, api in (
        ("openai", "OpenAI Chat Completions"),
        ("anthropic", "Anthropic Messages"),
    ):
        choice.add_argument(
            f"--{provider}",
            dest="provider",
            action="store_const",
            const=provider,
            help=f"send public instructions and development feedback via {api}",
        )
    run.add_argument(
        "--attempts",
        type=int,
        choices=range(1, 6),
        help="billable model calls (default: task maximum)",
    )
    run.add_argument("--dev", type=int, default=42)
    run.add_argument("--holdout", type=int, default=7)
    show = commands.add_parser("frame")
    show.add_argument("episode", type=Path)
    show.add_argument("tick", type=int)
    show.add_argument("--radius", type=int, default=8)
    view = commands.add_parser("replay")
    view.add_argument("episode", type=Path)
    view.add_argument("output", type=Path)
    diff = commands.add_parser("compare")
    diff.add_argument("left", type=Path)
    diff.add_argument("right", type=Path)
    args = parser.parse_args()
    if args.command == "tasks":
        for name in catalog():
            task = load_task(name)
            print(
                f"{name} v{task.version}  {task.name}  scenarios: {', '.join(task.scenarios)} (default: {task.scenario})"
            )
        return
    if args.command in ("run", "describe", "setup"):
        try:
            task = load_task(args.task, getattr(args, "scenario", None))
        except ValueError as exc:
            parser.error(str(exc))
    if args.command == "describe":
        print(
            json.dumps(
                {
                    **task.metadata(),
                    "name": task.name,
                    "scenarios": task.scenarios,
                    "max_attempts": task.max_attempts,
                    "baseline": task.baseline.name if task.baseline else None,
                    "instructions": task.instructions,
                },
                indent=2,
            )
        )
    elif args.command == "frame":
        print(json.dumps(inspect(args.episode, args.tick, args.radius)))
    elif args.command == "replay":
        from .replay import export

        export(args.episode, args.output)
    elif args.command == "compare":
        print(json.dumps(distance(args.left, args.right)))
    elif args.command == "setup":
        prepare(task)
    elif args.command == "run":
        if args.dev == args.holdout or any(
            not -(2**63) <= v < 2**63 for v in (args.dev, args.holdout)
        ):
            run.error("Choose distinct signed 64-bit seeds")
        args.attempts = args.attempts or task.max_attempts
        if args.attempts > task.max_attempts:
            run.error(f"This task allows {task.max_attempts} attempts")
        model = None
        if args.provider:
            try:
                model = PolicyModel.from_env(args.provider)
                if args.model:
                    model = replace(model, model=args.model)
            except ValueError as exc:
                run.error(str(exc))
        else:
            if args.model or args.advice == "enabled":
                run.error("--model and enabled advice require --openai or --anthropic")
            args.policy = args.policy or task.baseline
            if not args.policy:
                run.error("This scenario needs --policy, --openai or --anthropic")
        prepare(task)
        root = run_path(args.output, args.provider or args.policy.stem)
        print(f"Run directory: {root}", flush=True)
        trial(
            root,
            args.dev,
            args.holdout,
            args.attempts,
            args.policy,
            model=model,
            task=task,
            skills=args.skills,
            advice=args.advice,
        )


if __name__ == "__main__":
    main()
