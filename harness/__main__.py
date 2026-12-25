"""Run from the repository root with python -m harness."""

import argparse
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
    parser = argparse.ArgumentParser(description="Cleverman red wool pilot")
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("setup")
    run = commands.add_parser("run")
    run.add_argument(
        "output",
        type=Path,
        nargs="?",
        help="runs/NAME labels a timestamped run. External paths are used directly.",
    )
    choice = run.add_mutually_exclusive_group()
    choice.add_argument(
        "--policy", type=Path, help="local policy file (default: Scout)"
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
    run.add_argument("--attempts", type=int, choices=range(1, 6), default=5)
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
    if args.command == "frame":
        print(json.dumps(inspect(args.episode, args.tick, args.radius)))
    elif args.command == "replay":
        from .replay import export

        export(args.episode, args.output)
    elif args.command == "compare":
        print(json.dumps(distance(args.left, args.right)))
    elif args.command == "setup":
        prepare()
    elif args.command == "run":
        model = None
        if args.provider:
            try:
                model = PolicyModel.from_env(args.provider)
            except ValueError as exc:
                run.error(str(exc))
        else:
            args.policy = args.policy or ROOT / "policies/baselines/scout.js"
        prepare()
        root = run_path(args.output, args.provider or args.policy.stem)
        print(f"Run directory: {root}", flush=True)
        trial(root, args.dev, args.holdout, args.attempts, args.policy, model=model)


if __name__ == "__main__":
    main()
